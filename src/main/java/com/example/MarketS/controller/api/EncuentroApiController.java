package com.example.MarketS.controller.api;

import com.example.MarketS.exception.NoAutorizadoException;
import com.example.MarketS.exception.RecursoNoEncontradoException;
import com.example.MarketS.exception.SolicitudInvalidaException;
import com.example.MarketS.model.Conversacion;
import com.example.MarketS.model.Encuentro;
import com.example.MarketS.model.User;
import com.example.MarketS.repository.ConversacionRepository;
import com.example.MarketS.repository.EncuentroRepository;
import com.example.MarketS.security.UsuarioPrincipal;
import com.example.MarketS.service.EmailService;
import com.example.MarketS.service.FrontendLinkBuilder;
import com.example.MarketS.service.NotificacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

// Encuentro para la entrega dentro de una conversación por producto: uno "vivo" por
// conversación. Cualquiera de las dos partes lo propone o edita, y la otra lo confirma.
@RestController
@RequestMapping("/api/conversaciones/{conversacionId}/encuentro")
@RequiredArgsConstructor
public class EncuentroApiController {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final EncuentroRepository encuentroRepository;
    private final ConversacionRepository conversacionRepository;
    private final NotificacionService notificacionService;
    private final EmailService emailService;
    private final FrontendLinkBuilder frontendLinkBuilder;

    // GET — encuentro acordado (mapa vacío si no hay ninguno)
    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<?> obtener(@PathVariable Long conversacionId, Authentication auth) {
        User usuario = resolverUsuario(auth);
        cargarParticipando(conversacionId, usuario);
        return encuentroRepository.findByConversacionId(conversacionId)
                .<ResponseEntity<?>>map(e -> ResponseEntity.ok(toMap(e, usuario)))
                .orElse(ResponseEntity.ok(Map.of()));
    }

    // PUT — propone o edita el encuentro (upsert); vuelve a quedar PENDIENTE de confirmación
    @PutMapping
    @Transactional
    public ResponseEntity<?> guardar(@PathVariable Long conversacionId,
                                     @RequestBody Map<String, Object> body, Authentication auth) {
        User usuario = resolverUsuario(auth);
        Conversacion conversacion = cargarParticipando(conversacionId, usuario);

        String lugar = body.get("lugar") instanceof String s ? s.trim() : null;
        String fechaHoraStr = body.get("fechaHora") instanceof String s ? s.trim() : null;
        String nota = body.get("nota") instanceof String s ? s.trim() : null;

        if (lugar == null || lugar.isEmpty()) throw new SolicitudInvalidaException("El lugar es obligatorio");
        if (fechaHoraStr == null || fechaHoraStr.isEmpty()) throw new SolicitudInvalidaException("La fecha y hora son obligatorias");

        LocalDateTime fechaHora;
        try {
            fechaHora = LocalDateTime.parse(fechaHoraStr);
        } catch (Exception e) {
            throw new SolicitudInvalidaException("Fecha y hora inválidas");
        }
        if (fechaHora.isBefore(LocalDateTime.now())) {
            throw new SolicitudInvalidaException("La fecha del encuentro debe ser futura");
        }

        Optional<Encuentro> existente = encuentroRepository.findByConversacionId(conversacionId);
        boolean esNuevo = existente.isEmpty();
        Encuentro encuentro = existente.orElseGet(Encuentro::new);
        encuentro.setConversacion(conversacion);
        encuentro.setPropuestoPor(usuario);
        encuentro.setLugar(lugar);
        encuentro.setFechaHora(fechaHora);
        encuentro.setNota(nota != null && !nota.isEmpty() ? nota : null);
        encuentro.setEstado("PENDIENTE");
        if (esNuevo) encuentro.setFechaCreacion(LocalDateTime.now());
        encuentro.setFechaActualizacion(LocalDateTime.now());
        encuentroRepository.save(encuentro);

        String producto = conversacion.getProducto().getNombre();
        String mensaje = usuario.getUsername() + (esNuevo ? " propuso un encuentro" : " actualizó el encuentro")
                + " para \"" + producto + "\": " + lugar + " el " + fechaHora.format(FORMATO_FECHA);
        notificarOtraParte(conversacion, usuario, mensaje, esNuevo ? "ENCUENTRO_PROPUESTO" : "ENCUENTRO_ACTUALIZADO");

        return ResponseEntity.ok(toMap(encuentro, usuario));
    }

    // POST /confirmar — la contraparte acepta el encuentro propuesto
    @PostMapping("/confirmar")
    @Transactional
    public ResponseEntity<?> confirmar(@PathVariable Long conversacionId, Authentication auth) {
        User usuario = resolverUsuario(auth);
        Conversacion conversacion = cargarParticipando(conversacionId, usuario);

        Encuentro encuentro = encuentroRepository.findByConversacionId(conversacionId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Encuentro no encontrado"));
        if (usuario.getId().equals(encuentro.getPropuestoPor().getId())) {
            throw new SolicitudInvalidaException("No puedes confirmar tu propia propuesta");
        }
        if ("CONFIRMADO".equals(encuentro.getEstado())) {
            throw new SolicitudInvalidaException("El encuentro ya está confirmado");
        }

        encuentro.setEstado("CONFIRMADO");
        encuentro.setFechaActualizacion(LocalDateTime.now());
        encuentroRepository.save(encuentro);

        notificarOtraParte(conversacion, usuario,
                usuario.getUsername() + " confirmó el encuentro para \"" + conversacion.getProducto().getNombre() + "\"",
                "ENCUENTRO_CONFIRMADO");
        return ResponseEntity.ok(toMap(encuentro, usuario));
    }

    // DELETE — cancela el encuentro acordado
    @DeleteMapping
    @Transactional
    public ResponseEntity<?> cancelar(@PathVariable Long conversacionId, Authentication auth) {
        User usuario = resolverUsuario(auth);
        Conversacion conversacion = cargarParticipando(conversacionId, usuario);

        Encuentro encuentro = encuentroRepository.findByConversacionId(conversacionId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Encuentro no encontrado"));
        encuentroRepository.delete(encuentro);

        notificarOtraParte(conversacion, usuario,
                usuario.getUsername() + " canceló el encuentro para \"" + conversacion.getProducto().getNombre() + "\"",
                "ENCUENTRO_CANCELADO");
        return ResponseEntity.ok(Map.of("cancelado", true));
    }

    private void notificarOtraParte(Conversacion c, User autor, String mensaje, String tipo) {
        User destinatario = c.getComprador().getId().equals(autor.getId()) ? c.getVendedor() : c.getComprador();
        notificacionService.crearDeConversacion(destinatario, mensaje, tipo, c.getProducto().getId(), c.getId());
        if (destinatario.getEmail() != null && !destinatario.getEmail().isBlank()) {
            emailService.enviarCorreo(destinatario.getEmail(), "Encuentro para \"" + c.getProducto().getNombre() + "\" - MarketS",
                    mensaje + "\n\nVer en MarketS: " + frontendLinkBuilder.conversacion(c.getId()));
        }
    }

    private Conversacion cargarParticipando(Long conversacionId, User usuario) {
        Conversacion c = conversacionRepository.findByIdCompleta(conversacionId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Conversación no encontrada"));
        boolean participa = c.getComprador().getId().equals(usuario.getId())
                || c.getVendedor().getId().equals(usuario.getId());
        boolean esAdmin = usuario.getRol() != null && "ROLE_ADMIN".equals(usuario.getRol().getRolname());
        if (!participa && !esAdmin) throw new NoAutorizadoException("No autorizado");
        return c;
    }

    private User resolverUsuario(Authentication auth) {
        User usuario = UsuarioPrincipal.from(auth);
        if (usuario == null) throw new RecursoNoEncontradoException("Usuario no encontrado");
        return usuario;
    }

    // puedeConfirmar se calcula acá porque el frontend no conoce el id del usuario logueado.
    private Map<String, Object> toMap(Encuentro e, User usuarioActual) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", e.getId());
        map.put("lugar", e.getLugar());
        map.put("fechaHora", e.getFechaHora().toString());
        map.put("nota", e.getNota());
        map.put("estado", e.getEstado());
        map.put("propuestoPorId", e.getPropuestoPor().getId());
        map.put("propuestoPorUsername", e.getPropuestoPor().getUsername());
        map.put("puedeConfirmar", "PENDIENTE".equals(e.getEstado())
                && !usuarioActual.getId().equals(e.getPropuestoPor().getId()));
        return map;
    }
}
