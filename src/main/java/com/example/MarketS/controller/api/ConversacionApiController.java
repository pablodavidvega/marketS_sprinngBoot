package com.example.MarketS.controller.api;

import com.example.MarketS.exception.RecursoNoEncontradoException;
import com.example.MarketS.model.User;
import com.example.MarketS.security.UsuarioPrincipal;
import com.example.MarketS.service.ConversacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

// Conversaciones por producto entre comprador y vendedor (ver ConversacionService).
// Todas las rutas requieren sesión (SecurityConfig: anyRequest().authenticated()).
@RestController
@RequestMapping("/api/conversaciones")
@RequiredArgsConstructor
public class ConversacionApiController {

    private final ConversacionService conversacionService;

    // GET /api/conversaciones?page=0&size=30 — bandeja de mensajes del usuario
    @GetMapping
    public ResponseEntity<Map<String, Object>> bandeja(Authentication auth,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "30") int size) {
        return ResponseEntity.ok(conversacionService.bandeja(usuario(auth), page, Math.min(size, 50)));
    }

    // GET /api/conversaciones/no-leidos — total de mensajes sin leer (badge del navbar)
    @GetMapping("/no-leidos")
    public ResponseEntity<Map<String, Object>> noLeidos(Authentication auth) {
        return ResponseEntity.ok(Map.of("total", conversacionService.noLeidos(usuario(auth))));
    }

    // GET /api/conversaciones/producto/{productoId}?page=0 — la conversación del comprador sobre
    // ese producto (vacía si todavía no escribió)
    @GetMapping("/producto/{productoId}")
    public ResponseEntity<Map<String, Object>> deProducto(@PathVariable Long productoId,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          Authentication auth) {
        return ResponseEntity.ok(conversacionService.mensajesDeProducto(productoId, usuario(auth), page));
    }

    // POST /api/conversaciones/producto/{productoId}/mensajes — el comprador escribe desde el
    // detalle del producto; crea la conversación si es el primer mensaje
    @PostMapping("/producto/{productoId}/mensajes")
    public ResponseEntity<Map<String, Object>> enviarDesdeProducto(@PathVariable Long productoId,
                                                                   @RequestBody Map<String, Object> body,
                                                                   Authentication auth) {
        return ResponseEntity.ok(conversacionService.enviarDesdeProducto(productoId, usuario(auth), contenido(body)));
    }

    // GET /api/conversaciones/{id} — datos de una conversación (producto y la otra parte)
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> resumen(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(conversacionService.resumenConversacion(id, usuario(auth)));
    }

    // GET /api/conversaciones/{id}/mensajes?page=0
    @GetMapping("/{id}/mensajes")
    public ResponseEntity<Map<String, Object>> mensajes(@PathVariable Long id,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        Authentication auth) {
        return ResponseEntity.ok(conversacionService.mensajes(id, usuario(auth), page));
    }

    // POST /api/conversaciones/{id}/mensajes
    @PostMapping("/{id}/mensajes")
    public ResponseEntity<Map<String, Object>> enviar(@PathVariable Long id,
                                                      @RequestBody Map<String, Object> body,
                                                      Authentication auth) {
        return ResponseEntity.ok(conversacionService.enviar(id, usuario(auth), contenido(body)));
    }

    // POST /api/conversaciones/{id}/ventas {cantidad} — el vendedor registra la venta al comprador
    @PostMapping("/{id}/ventas")
    public ResponseEntity<Map<String, Object>> registrarVenta(@PathVariable Long id,
                                                              @RequestBody(required = false) Map<String, Object> body,
                                                              Authentication auth) {
        Integer cantidad = body != null && body.get("cantidad") != null
                ? Integer.valueOf(body.get("cantidad").toString())
                : 1;
        return ResponseEntity.ok(conversacionService.registrarVenta(id, usuario(auth), cantidad));
    }

    // POST /api/conversaciones/ventas/{ventaId}/calificar-comprador {calificacion, comentario}
    @PostMapping("/ventas/{ventaId}/calificar-comprador")
    public ResponseEntity<Map<String, Object>> calificarComprador(@PathVariable Long ventaId,
                                                                  @RequestBody Map<String, Object> body,
                                                                  Authentication auth) {
        Integer calificacion = body.get("calificacion") != null ? Integer.valueOf(body.get("calificacion").toString()) : null;
        String comentario = body.get("comentario") instanceof String s ? s : null;
        conversacionService.calificarComprador(ventaId, usuario(auth), calificacion, comentario);
        return ResponseEntity.ok(Map.of("mensaje", "Calificación registrada"));
    }

    private static String contenido(Map<String, Object> body) {
        return body.get("contenido") instanceof String s ? s : null;
    }

    private static User usuario(Authentication auth) {
        User usuario = UsuarioPrincipal.from(auth);
        if (usuario == null) throw new RecursoNoEncontradoException("Usuario no encontrado");
        return usuario;
    }
}
