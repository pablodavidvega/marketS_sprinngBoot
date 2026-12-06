package com.example.MarketS.controller.api;

import com.example.MarketS.dto.CrearPedidoRequestDTO;
import com.example.MarketS.dto.PedidoResponseDTO;
import com.example.MarketS.exception.NoAutorizadoException;
import com.example.MarketS.exception.RecursoNoEncontradoException;
import com.example.MarketS.exception.SolicitudInvalidaException;
import com.example.MarketS.model.DetallePedido;
import com.example.MarketS.model.Pedido;
import com.example.MarketS.model.ResenaComprador;
import com.example.MarketS.model.ResolucionVentaExterna;
import com.example.MarketS.model.User;
import com.example.MarketS.repository.PedidoRepository;
import com.example.MarketS.repository.ResenaCompradorRepository;
import com.example.MarketS.repository.ResenaRepository;
import com.example.MarketS.repository.ResolucionVentaExternaRepository;
import com.example.MarketS.repository.UserRepository;
import com.example.MarketS.service.EmailService;
import com.example.MarketS.service.FrontendLinkBuilder;
import com.example.MarketS.service.NotificacionService;
import com.example.MarketS.service.PedidoService;
import com.example.MarketS.service.ProductoService;
import com.example.MarketS.security.UsuarioPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/pedidos")
public class PedidoApiController {



    private final PedidoService pedidoService;
    private final PedidoRepository pedidoRepository;
    private final ProductoService productoService;
    private final NotificacionService notificacionService;
    private final EmailService emailService;
    private final UserRepository userRepository;
    private final ResenaRepository resenaRepository;
    private final ResenaCompradorRepository resenaCompradorRepository;
    private final ResolucionVentaExternaRepository resolucionVentaExternaRepository;
    private final FrontendLinkBuilder frontendLinkBuilder;

    public PedidoApiController(PedidoService pedidoService,
                                PedidoRepository pedidoRepository,
                                ProductoService productoService,
                                NotificacionService notificacionService,
                                EmailService emailService,
                                UserRepository userRepository,
                                ResenaRepository resenaRepository,
                                ResenaCompradorRepository resenaCompradorRepository,
                                ResolucionVentaExternaRepository resolucionVentaExternaRepository,
                                FrontendLinkBuilder frontendLinkBuilder) {
        this.pedidoService = pedidoService;
        this.pedidoRepository = pedidoRepository;
        this.productoService = productoService;
        this.notificacionService = notificacionService;
        this.emailService = emailService;
        this.userRepository = userRepository;
        this.resenaRepository = resenaRepository;
        this.resenaCompradorRepository = resenaCompradorRepository;
        this.resolucionVentaExternaRepository = resolucionVentaExternaRepository;
        this.frontendLinkBuilder = frontendLinkBuilder;
    }

    // Resuelve en 1 sola query los usernames de todos los vendedores distintos presentes en
    // los pedidos, evitando cargar el User completo de cada vendedor (ver Producto.vendedor).
    private Map<Long, String> resolverVendedorUsernames(List<Pedido> pedidos) {
        List<Long> vendedorIds = pedidos.stream()
                .flatMap(p -> p.getDetalles().stream())
                .map(d -> d.getProducto().getVendedor() != null ? d.getProducto().getVendedor().getId() : null)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (vendedorIds.isEmpty()) return Map.of();
        Map<Long, String> resultado = new HashMap<>();
        userRepository.findIdAndUsernameByIdIn(vendedorIds).forEach(row ->
                resultado.put(((Number) row[0]).longValue(), (String) row[1]));
        return resultado;
    }

    // POST /api/pedidos — registra una solicitud de compra al vendedor. MarketS ya no procesa
    // pagos: el pago y la entrega se acuerdan directamente entre comprador y vendedor (chat y
    // encuentros), y el vendedor marca después si la venta se concretó o no.
    @PostMapping
    public ResponseEntity<?> crearPedido(@Valid @RequestBody CrearPedidoRequestDTO request,
                                          Authentication auth) {
        User usuario = resolverUsuario(auth);

        // Los administradores y moderadores no compran con su propia cuenta — evita el
        // conflicto de interés de que quien modera/administra el marketplace también sea
        // comprador en él. Validación en el backend además del bloqueo en el frontend
        // (CarritoPage), por si se llama a este endpoint directamente.
        String rol = usuario.getRol() != null ? usuario.getRol().getRolname() : "";
        if ("ROLE_ADMIN".equals(rol) || "ROLE_MODERADOR".equals(rol)) {
            throw new SolicitudInvalidaException("Los administradores y moderadores no pueden realizar compras con su cuenta.");
        }

        // Convertir DTO a Map<Integer, Integer> que espera PedidoService
        Map<Integer, Integer> carrito = request.getItems().stream()
                .collect(Collectors.toMap(
                        i -> i.getProductoId().intValue(),
                        CrearPedidoRequestDTO.ItemCarritoDTO::getCantidad
                ));

        Pedido pedido = pedidoService.crearPedido(usuario, carrito);

        return registrarAcuerdoConVendedor(pedido);
    }

    // Avisa "pedido creado" al comprador (correo + notificación in-app) y "nuevo pedido" a cada
    // vendedor afectado (notificación in-app + correo) — se llama recién cuando ya se sabe que
    // el pedido quedó registrado como acuerdo directo con el vendedor.
    private void notificarPedidoConfirmado(Pedido pedido) {
        User comprador = pedido.getUsuario();
        if (comprador.getEmail() != null && !comprador.getEmail().isBlank()) {
            emailService.enviarConfirmacionPedido(comprador.getEmail(), pedido);
        }
        notificacionService.crear(
                comprador,
                "Tu pedido #" + pedido.getId() + " fue creado. Total: $" + pedido.getTotal(),
                "PEDIDO_CREADO",
                pedido.getId()
        );

        // producto.getVendedor() es LAZY y la transacción de PedidoService.crearPedido ya
        // cerró su sesión (open-in-view=false): agrupar por id (seguro de leer del proxy sin
        // sesión) y recargar el User completo aparte para poder leer su email — mismo patrón
        // que usa crearPedidoConAcuerdoExterno más abajo.
        String nombreComprador = comprador.getUsername();
        Map<Long, List<DetallePedido>> detallesPorVendedorId = pedido.getDetalles().stream()
                .filter(d -> d.getProducto().getVendedor() != null)
                .collect(Collectors.groupingBy(d -> d.getProducto().getVendedor().getId()));

        userRepository.findAllById(detallesPorVendedorId.keySet()).forEach(vendedor -> {
            String productos = detallesPorVendedorId.get(vendedor.getId()).stream()
                .map(d -> d.getProducto().getNombre() + " (" + d.getCantidad() + " ud.)")
                .collect(Collectors.joining(", "));
            notificacionService.crear(
                vendedor,
                nombreComprador + " ordenó: " + productos,
                "NUEVO_PEDIDO",
                pedido.getId()
            );
            if (vendedor.getEmail() != null && !vendedor.getEmail().isBlank()) {
                emailService.enviarCorreo(
                        vendedor.getEmail(),
                        "Nuevo pedido #" + pedido.getId() + " - MarketS",
                        nombreComprador + " ordenó: " + productos
                                + "\n\nVer en MarketS: " + frontendLinkBuilder.pedido(true, pedido.getId())
                );
            }
        });
    }

    // La venta se acuerda directamente entre comprador y vendedor: el pedido queda a la espera de
    // que el vendedor confirme si se concretó o no.
    private ResponseEntity<?> registrarAcuerdoConVendedor(Pedido pedido) {
        pedido.setEstado("ACORDADO_EXTERNO");
        pedidoRepository.save(pedido);
        // Aviso genérico de "pedido creado" (comprador) + "nuevo pedido" (vendedores) — recién
        // acá, ya con el acuerdo externo registrado, no al armar el pedido.
        notificarPedidoConfirmado(pedido);

        // producto.getVendedor() es LAZY: solo el id es seguro de leer aquí (la sesión que
        // cargó el producto ya se cerró). Se recargan los vendedores completos aparte para
        // poder leer su email.
        List<Long> vendedorIds = pedido.getDetalles().stream()
                .map(d -> d.getProducto().getVendedor())
                .filter(java.util.Objects::nonNull)
                .map(User::getId)
                .distinct()
                .toList();
        userRepository.findAllById(vendedorIds).forEach(vendedor -> {
            if (vendedor.getEmail() != null && !vendedor.getEmail().isBlank()) {
                emailService.enviarCorreo(
                        vendedor.getEmail(),
                        "Nueva solicitud de compra - MarketS",
                        "Tienes una nueva solicitud de compra (pedido #" + pedido.getId() + ").\n" +
                                "Coordiná el pago y la entrega con el comprador por chat. Cuando se concrete o no la venta, márcalo desde tu panel de pedidos recibidos." +
                                "\n\nVer en MarketS: " + frontendLinkBuilder.pedido(true, pedido.getId())
                );
            }
        });

        // El comprador ya recibió el correo genérico de "pedido creado" (notificarPedidoConfirmado,
        // arriba); este correo aparte le explica que falta coordinar pago y entrega con el vendedor.
        User comprador = pedido.getUsuario();
        if (comprador.getEmail() != null && !comprador.getEmail().isBlank()) {
            emailService.enviarCorreo(
                    comprador.getEmail(),
                    "Tu solicitud de compra #" + pedido.getId() + " fue enviada al vendedor - MarketS",
                    "Tu solicitud de compra #" + pedido.getId() + " fue enviada al vendedor.\n" +
                            "Coordiná el pago y la entrega con el vendedor por chat; una vez que se concrete, el vendedor lo marcará desde su panel." +
                            "\n\nVer en MarketS: " + frontendLinkBuilder.pedido(false, pedido.getId())
            );
        }

        Map<Long, String> vendedorUsernames = resolverVendedorUsernames(List.of(pedido));
        return ResponseEntity.ok(PedidoResponseDTO.from(pedido, vendedorUsernames));
    }

    // GET /api/pedidos/{id} — detalle de un pedido (solo el dueño)
    @GetMapping("/{id}")
    public ResponseEntity<PedidoResponseDTO> obtener(@PathVariable Long id, Authentication auth) {
        User usuario = resolverUsuario(auth);
        Pedido pedido = pedidoRepository.findByIdWithDetalles(id)
                .filter(p -> p.getUsuario().getId().equals(usuario.getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado"));
        return ResponseEntity.ok(PedidoResponseDTO.from(pedido, resolverVendedorUsernames(List.of(pedido))));
    }

    // GET /api/pedidos/mis-pedidos?page=0&size=30 — historial paginado del usuario autenticado.
    // Antes traía TODO el historial del comprador en una sola llamada (mismo problema que
    // ModeradorApiController.pedidos, ver comentario en
    // PedidoRepository.findAllWithUsuarioFiltrado). Se pagina primero solo sobre IDs (sin tocar
    // pedido.detalles, FetchType.EAGER) y el detalle completo se resuelve aparte solo para los
    // pedidos de esta página — ver PedidoRepository.findIdsByUsuario/findByIdsWithDetalles.
    @GetMapping("/mis-pedidos")
    public ResponseEntity<Map<String, Object>> misPedidos(
            Authentication auth,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        User usuario = resolverUsuario(auth);

        Page<Long> pagina = pedidoRepository.findIdsByUsuario(usuario, PageRequest.of(page, size));
        List<Long> idsPagina = pagina.getContent();

        // findByIdsWithDetalles no garantiza el orden de la cláusula IN, así que se reordena
        // según idsPagina (ya ordenado por fecha DESC desde findIdsByUsuario).
        List<Pedido> pedidosConDetalles = idsPagina.isEmpty()
                ? List.of()
                : pedidoRepository.findByIdsWithDetalles(idsPagina);
        Map<Long, Pedido> pedidosPorId = pedidosConDetalles.stream()
                .collect(Collectors.toMap(Pedido::getId, p -> p));
        List<Pedido> pedidosEntidad = idsPagina.stream()
                .map(pedidosPorId::get)
                .filter(java.util.Objects::nonNull)
                .toList();

        Map<Long, String> vendedorUsernames = resolverVendedorUsernames(pedidosEntidad);

        List<Long> productoIds = pedidosEntidad.stream()
                .flatMap(p -> p.getDetalles().stream())
                .map(d -> d.getProducto().getId())
                .distinct()
                .toList();
        Set<Long> productosResenados = productoIds.isEmpty()
                ? Set.of()
                : new java.util.HashSet<>(resenaRepository.findProductoIdsResenadosByComprador(usuario.getId(), productoIds));

        List<PedidoResponseDTO> contenido = pedidosEntidad
                .stream()
                .map(p -> PedidoResponseDTO.from(p, vendedorUsernames, productosResenados))
                .toList();

        return ResponseEntity.ok(Map.of(
                "contenido", contenido,
                "paginaActual", pagina.getNumber(),
                "totalPaginas", pagina.getTotalPages(),
                "totalElementos", pagina.getTotalElements()
        ));
    }

    // -------------------------------------------------------------------------
    // Confirmación de ventas acordadas directamente entre comprador y vendedor
    // -------------------------------------------------------------------------

    // PATCH /api/pedidos/{id}/marcar-completado — el vendedor confirma que la venta externa se concretó
    @PatchMapping("/{id}/marcar-completado")
    public ResponseEntity<?> marcarCompletado(@PathVariable Long id, Authentication auth) {
        return resolverAcuerdoExterno(id, auth, true);
    }

    // PATCH /api/pedidos/{id}/marcar-rechazado — el vendedor indica que la venta externa no se concretó
    @PatchMapping("/{id}/marcar-rechazado")
    public ResponseEntity<?> marcarRechazado(@PathVariable Long id, Authentication auth) {
        return resolverAcuerdoExterno(id, auth, false);
    }

    // Un pedido puede tener productos de más de un vendedor (el carrito no se separa por
    // vendedor antes de pagar), así que cada vendedor confirma/rechaza SU parte de forma
    // independiente: la resolución se guarda por (pedido, vendedor) en ResolucionVentaExterna,
    // no en el único campo Pedido.estado — antes, el primer vendedor en actuar sobreescribía
    // ese campo compartido y dejaba a los demás bloqueados ("este pedido ya fue resuelto"),
    // sin poder resolver su parte ni descontar su propio stock.
    private ResponseEntity<?> resolverAcuerdoExterno(Long id, Authentication auth, boolean completado) {
        User usuarioActual = resolverUsuario(auth);
        Pedido pedido = pedidoRepository.findByIdWithDetalles(id).orElse(null);
        if (pedido == null) throw new RecursoNoEncontradoException("Pedido no encontrado");

        boolean esAdmin = "ROLE_ADMIN".equals(usuarioActual.getRol().getRolname());

        List<User> vendedoresDelPedido = pedido.getDetalles().stream()
                .map(d -> d.getProducto().getVendedor())
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        List<Long> vendedorIds = vendedoresDelPedido.stream().map(User::getId).toList();

        boolean esVendedorDelPedido = vendedorIds.contains(usuarioActual.getId());
        if (!esAdmin && !esVendedorDelPedido) {
            throw new NoAutorizadoException("No autorizado");
        }

        if (!"ACORDADO_EXTERNO".equals(pedido.getEstado())) {
            throw new SolicitudInvalidaException("Este pedido ya fue resuelto");
        }

        // El admin resuelve en nombre de TODOS los vendedores del pedido a la vez (no hay forma
        // de que elija "a nombre de cuál"); un vendedor normal solo resuelve su propia parte,
        // una sola vez.
        List<User> aResolver = esAdmin ? vendedoresDelPedido : List.of(usuarioActual);

        // Solo se resuelven (y descuentan stock de) los vendedores que TODAVÍA no habían
        // resuelto su parte — evita doble descuento si el admin vuelve a llamar el endpoint
        // sobre un pedido donde ya todos habían resuelto.
        List<User> nuevasResoluciones = aResolver.stream()
                .filter(v -> !resolucionVentaExternaRepository.existsByPedidoIdAndVendedorId(id, v.getId()))
                .toList();

        if (nuevasResoluciones.isEmpty()) {
            throw new SolicitudInvalidaException("Este pedido ya fue resuelto");
        }

        nuevasResoluciones.forEach(v ->
                resolucionVentaExternaRepository.save(new ResolucionVentaExterna(pedido, v, completado)));

        // El stock de estos ítems ya se reservó (descontó) al crear el pedido, sea cual sea su
        // método de pago (ver PedidoService.crearPedido) — acá ya no hay que volver a
        // descontarlo si se completó. Si el vendedor indica que su parte NO se concretó, hay
        // que restaurar ese stock reservado para que vuelva a estar disponible.
        if (!completado) {
            List<Long> idsResueltosAhora = nuevasResoluciones.stream().map(User::getId).toList();
            pedido.getDetalles().stream()
                    .filter(d -> d.getProducto().getVendedor() != null
                            && idsResueltosAhora.contains(d.getProducto().getVendedor().getId()))
                    .forEach(d -> productoService.restaurarStock(d.getProducto().getId(), d.getCantidad()));
        }

        // El estado global del pedido solo se fija como definitivo cuando TODOS los vendedores
        // involucrados ya resolvieron su parte; mientras falte alguno, queda en ACORDADO_EXTERNO
        // para no bloquearlo. Si al menos uno completó, se considera concretado (aunque otro haya
        // rechazado la suya) porque el comprador sí recibió parte del pedido.
        List<ResolucionVentaExterna> resoluciones = resolucionVentaExternaRepository.findByPedidoId(id);
        Set<Long> yaResueltos = resoluciones.stream().map(r -> r.getVendedor().getId()).collect(Collectors.toSet());
        String nuevoEstado = pedido.getEstado();
        if (yaResueltos.containsAll(vendedorIds)) {
            boolean algunoCompletado = resoluciones.stream().anyMatch(ResolucionVentaExterna::isCompletado);
            nuevoEstado = algunoCompletado ? "COMPLETADO_EXTERNO" : "RECHAZADO_EXTERNO";
            pedido.setEstado(nuevoEstado);
            pedidoRepository.save(pedido);
        }

        User compradorRef = pedido.getUsuario(); // proxy LAZY: solo el id es seguro de leer aquí
        String mensaje = completado
                ? "El vendedor confirmó que tu pedido #" + id + " se realizó."
                : "El vendedor indicó que tu pedido #" + id + " no se llegó a realizar.";
        notificacionService.crear(compradorRef, mensaje, completado ? "PEDIDO_COMPLETADO_EXTERNO" : "PEDIDO_RECHAZADO_EXTERNO", id);
        userRepository.findById(compradorRef.getId()).ifPresent(comprador -> {
            if (comprador.getEmail() != null && !comprador.getEmail().isBlank()) {
                emailService.enviarCorreo(comprador.getEmail(), "Actualización de tu pedido #" + id + " - MarketS",
                        mensaje + "\n\nVer en MarketS: " + frontendLinkBuilder.pedido(false, id));
            }
        });

        return ResponseEntity.ok(Map.of("mensaje", "Pedido actualizado", "estado", nuevoEstado));
    }

    // -------------------------------------------------------------------------
    // Reputación: el vendedor califica al comprador tras una transacción completada
    // -------------------------------------------------------------------------

    // PATCH /api/pedidos/{id}/calificar-comprador — solo cuando el pedido quedó RECIBIDO o
    // COMPLETADO_EXTERNO (ver ReputacionService). Una calificación por vendedor y por pedido.
    @PatchMapping("/{id}/calificar-comprador")
    public ResponseEntity<?> calificarComprador(@PathVariable Long id,
                                                 @RequestBody Map<String, Object> body,
                                                 Authentication auth) {
        User vendedor = resolverUsuario(auth);
        Pedido pedido = pedidoRepository.findByIdWithDetalles(id).orElse(null);
        if (pedido == null) throw new RecursoNoEncontradoException("Pedido no encontrado");

        boolean esVendedorDelPedido = pedido.getDetalles().stream()
                .anyMatch(d -> d.getProducto().getVendedor() != null
                        && d.getProducto().getVendedor().getId().equals(vendedor.getId()));
        if (!esVendedorDelPedido) {
            throw new NoAutorizadoException("No autorizado");
        }

        // Con varios vendedores, Pedido.estado puede seguir en ACORDADO_EXTERNO mientras otro
        // vendedor no resuelve la suya — lo que importa es si ESTE vendedor ya completó su propia
        // parte (ver ResolucionVentaExterna). RECIBIDO se mantiene por pedidos históricos.
        boolean completoSuParte = resolucionVentaExternaRepository.findByPedidoIdAndVendedorId(id, vendedor.getId())
                .map(ResolucionVentaExterna::isCompletado)
                .orElse(false);
        if (!"RECIBIDO".equals(pedido.getEstado()) && !completoSuParte) {
            throw new SolicitudInvalidaException("Solo puedes calificar al comprador de un pedido completado");
        }

        if (resenaCompradorRepository.existsByPedidoIdAndVendedorId(id, vendedor.getId())) {
            throw new SolicitudInvalidaException("Ya calificaste al comprador de este pedido");
        }

        Object calObj = body.get("calificacion");
        if (calObj == null) {
            throw new SolicitudInvalidaException("La calificación es requerida");
        }
        int calificacion = Integer.parseInt(calObj.toString());
        if (calificacion < 1 || calificacion > 5) {
            throw new SolicitudInvalidaException("La calificación debe ser entre 1 y 5");
        }

        String comentario = body.get("comentario") instanceof String s ? s.trim() : null;
        if (comentario != null && comentario.isEmpty()) comentario = null;

        ResenaComprador resena = new ResenaComprador();
        resena.setPedido(pedido);
        resena.setVendedor(vendedor);
        resena.setComprador(pedido.getUsuario());
        resena.setCalificacion(calificacion);
        resena.setComentario(comentario);
        resena.setFecha(LocalDateTime.now());
        resenaCompradorRepository.save(resena);

        // A pedido del usuario: calificar (comprador o vendedor) no genera notificación ni
        // correo, igual que las reseñas de producto.
        return ResponseEntity.ok(Map.of("mensaje", "Calificación registrada"));
    }

    private User resolverUsuario(Authentication auth) {
        User usuario = UsuarioPrincipal.from(auth);
        if (usuario == null) throw new RecursoNoEncontradoException("Usuario no encontrado: " + (auth != null ? auth.getName() : "anónimo"));
        return usuario;
    }
}
