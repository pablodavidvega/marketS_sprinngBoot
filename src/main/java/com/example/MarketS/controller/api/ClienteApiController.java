package com.example.MarketS.controller.api;

import com.example.MarketS.dto.PerfilResponseDTO;
import com.example.MarketS.exception.RecursoNoEncontradoException;
import com.example.MarketS.model.Venta;
import com.example.MarketS.model.Rol;
import com.example.MarketS.model.User;
import com.example.MarketS.model.Vendedor;
import com.example.MarketS.repository.ResenaRepository;
import com.example.MarketS.repository.VentaRepository;
import com.example.MarketS.repository.RolRepository;
import com.example.MarketS.repository.UserRepository;
import com.example.MarketS.security.AuthCookieService;
import com.example.MarketS.security.JwtTokenProvider;
import com.example.MarketS.service.EmailService;
import com.example.MarketS.service.NotificacionService;
import com.example.MarketS.service.ReputacionService;
import com.example.MarketS.security.UsuarioPrincipal;
import com.example.MarketS.service.UserService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cliente")
@PreAuthorize("hasAnyAuthority('ROLE_CLIENTE', 'ROLE_VENDEDOR', 'ROLE_ADMIN')")
public class ClienteApiController {

    // Misma vida útil que el JWT (jwt.expiration) — así la cookie nunca vence antes que el token.
    @Value("${jwt.expiration}")
    private long jwtExpirationMs;

    private Duration cookieMaxAge() {
        return Duration.ofMillis(jwtExpirationMs);
    }

    private final VentaRepository ventaRepository;
    private final ResenaRepository resenaRepository;
    private final UserRepository userRepository;
    private final ReputacionService reputacionService;
    private final RolRepository rolRepository;
    private final UserService userService;
    private final JwtTokenProvider tokenProvider;
    private final AuthCookieService cookieService;
    private final EmailService emailService;
    private final NotificacionService notificacionService;

    public ClienteApiController(VentaRepository ventaRepository, ResenaRepository resenaRepository,
                                 UserRepository userRepository,
                                 ReputacionService reputacionService, RolRepository rolRepository,
                                 UserService userService, JwtTokenProvider tokenProvider,
                                 AuthCookieService cookieService, EmailService emailService,
                                 NotificacionService notificacionService) {
        this.ventaRepository = ventaRepository;
        this.resenaRepository = resenaRepository;
        this.userRepository = userRepository;
        this.reputacionService = reputacionService;
        this.rolRepository = rolRepository;
        this.userService = userService;
        this.tokenProvider = tokenProvider;
        this.cookieService = cookieService;
        this.emailService = emailService;
        this.notificacionService = notificacionService;
    }

    // GET /api/cliente/dashboard?page=0&size=10 — resumen del comprador y sus compras: las
    // ventas que los vendedores registraron a su nombre desde las conversaciones (ver Venta).
    @GetMapping("/dashboard")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> dashboard(Authentication auth,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "10") int size) {
        User usuario = UsuarioPrincipal.from(auth);
        if (usuario == null) throw new RecursoNoEncontradoException("Usuario no encontrado");

        Page<Venta> pagina = ventaRepository.findComprasDe(usuario.getId(), PageRequest.of(page, Math.min(size, 50)));
        List<Long> productoIds = pagina.getContent().stream().map(v -> v.getProducto().getId()).distinct().toList();
        java.util.Set<Long> resenados = productoIds.isEmpty()
                ? java.util.Set.of()
                : new java.util.HashSet<>(resenaRepository.findProductoIdsResenadosByComprador(usuario.getId(), productoIds));

        List<Map<String, Object>> compras = pagina.getContent().stream().map(v -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("ventaId", v.getId());
            m.put("conversacionId", v.getConversacion().getId());
            m.put("productoId", v.getProducto().getId());
            m.put("productoNombre", v.getProducto().getNombre());
            m.put("productoImagen", v.getProducto().getImagenThumb() != null ? v.getProducto().getImagenThumb() : v.getProducto().getImagen());
            m.put("vendedorId", v.getVendedor().getId());
            m.put("vendedorUsername", v.getVendedor().getUsername());
            m.put("cantidad", v.getCantidad());
            m.put("precioUnitario", v.getPrecioUnitario());
            m.put("total", v.getTotal());
            m.put("fecha", v.getFecha().toString());
            m.put("yaReseno", resenados.contains(v.getProducto().getId()));
            return m;
        }).toList();

        Map<String, Object> respuesta = new java.util.LinkedHashMap<>();
        respuesta.put("perfil", PerfilResponseDTO.from(usuario));
        respuesta.put("compras", compras);
        respuesta.put("paginaActual", pagina.getNumber());
        respuesta.put("totalPaginas", pagina.getTotalPages());
        respuesta.put("totalCompras", pagina.getTotalElements());
        respuesta.put("gastoTotal", ventaRepository.sumGastoByComprador(usuario.getId()));
        respuesta.put("reputacion", reputacionService.calcularComprador(usuario.getId()));
        return ResponseEntity.ok(respuesta);
    }

    // POST /api/cliente/convertir-vendedor — self-service "Vender" (al estilo MercadoLibre):
    // un CLIENTE se convierte en VENDEDOR sin pasar por el admin. Reemite el JWT con el rol
    // nuevo para que el frontend actualice la sesión sin forzar un logout/login.
    @PostMapping("/convertir-vendedor")
    @PreAuthorize("hasAuthority('ROLE_CLIENTE')")
    public ResponseEntity<?> convertirVendedor(@RequestBody Map<String, String> body,
                                                Authentication auth,
                                                HttpServletResponse response) {
        String city = body.get("city");
        if (city == null || city.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "La ciudad es obligatoria para vender"));
        }

        User usuario = UsuarioPrincipal.from(auth);
        if (usuario == null) throw new RecursoNoEncontradoException("Usuario no encontrado");

        Rol rolVendedor = rolRepository.findByRolname("ROLE_VENDEDOR")
                .orElseThrow(() -> new RecursoNoEncontradoException("Rol VENDEDOR no configurado"));

        Vendedor vendedor = new Vendedor();
        vendedor.setCity(city.trim());
        vendedor.setUser(usuario);
        usuario.setVendedor(vendedor);
        usuario.setRol(rolVendedor);
        userService.guardar(usuario);


        Authentication authStub = new UsernamePasswordAuthenticationToken(
                usuario.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR")));
        String token = tokenProvider.generateToken(authStub);
        response.addHeader(HttpHeaders.SET_COOKIE, cookieService.buildCookie(token, cookieMaxAge()).toString());

        return ResponseEntity.ok(Map.of("email", usuario.getEmail(), "role", "VENDEDOR", "token", token));
    }
}
