package com.example.MarketS.service;

import com.example.MarketS.exception.NoAutorizadoException;
import com.example.MarketS.exception.RecursoNoEncontradoException;
import com.example.MarketS.exception.SolicitudInvalidaException;
import com.example.MarketS.model.Conversacion;
import com.example.MarketS.model.MensajeConversacion;
import com.example.MarketS.model.Producto;
import com.example.MarketS.model.ResenaComprador;
import com.example.MarketS.model.User;
import com.example.MarketS.model.Venta;
import com.example.MarketS.repository.ConversacionRepository;
import com.example.MarketS.repository.MensajeConversacionRepository;
import com.example.MarketS.repository.ProductoRepository;
import com.example.MarketS.repository.ResenaCompradorRepository;
import com.example.MarketS.repository.VentaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// Conversaciones por producto entre comprador y vendedor (modelo tipo Marketplace, ver
// MS2version.md): el comprador escribe desde el detalle del producto y ambos siguen la charla
// desde la bandeja "Mensajes". Reemplaza al chat atado a un pedido.
//
// Todo se arma dentro de la transacción (open-in-view=false): producto, comprador y vendedor
// son LAZY y se leen acá antes de devolver mapas planos al controller.
@Service
@RequiredArgsConstructor
public class ConversacionService {

    private static final int TAMANO_PAGINA_MENSAJES = 30;
    private static final int MAX_CONTENIDO = 1000;

    private final ConversacionRepository conversacionRepository;
    private final MensajeConversacionRepository mensajeRepository;
    private final ProductoRepository productoRepository;
    private final NotificacionService notificacionService;
    private final EmailService emailService;
    private final FrontendLinkBuilder frontendLinkBuilder;
    private final VentaRepository ventaRepository;
    private final ResenaCompradorRepository resenaCompradorRepository;
    private final ProductoService productoService;

    // Conversación del usuario (como comprador) sobre un producto. Si todavía no escribió,
    // devuelve conversacionId null y la lista vacía: la conversación se crea con el primer mensaje.
    // esMiProducto le indica al frontend que el usuario es el vendedor (no puede escribirse a sí
    // mismo: sus conversaciones están en la bandeja de mensajes).
    @Transactional
    public Map<String, Object> mensajesDeProducto(Long productoId, User usuario, int page) {
        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado"));
        boolean esMiProducto = producto.getVendedor() != null && producto.getVendedor().getId().equals(usuario.getId());

        Optional<Conversacion> conversacion = esMiProducto
                ? Optional.empty()
                : conversacionRepository.findByProductoAndComprador(productoId, usuario.getId());
        Map<String, Object> respuesta;
        if (conversacion.isEmpty()) {
            respuesta = new LinkedHashMap<>();
            respuesta.put("conversacionId", null);
            respuesta.put("mensajes", List.of());
            respuesta.put("page", page);
            respuesta.put("hayMasAntiguos", false);
        } else {
            respuesta = paginaMensajes(conversacion.get(), usuario, page);
        }
        respuesta.put("esMiProducto", esMiProducto);
        return respuesta;
    }

    @Transactional
    public Map<String, Object> enviarDesdeProducto(Long productoId, User comprador, String contenido) {
        String texto = validarContenido(contenido);
        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado"));

        Conversacion conversacion = conversacionRepository.findByProductoAndComprador(productoId, comprador.getId())
                .orElseGet(() -> crearConversacion(producto, comprador));

        return guardarMensaje(conversacion, comprador, texto);
    }

    @Transactional
    public Map<String, Object> mensajes(Long conversacionId, User usuario, int page) {
        return paginaMensajes(cargarParticipando(conversacionId, usuario), usuario, page);
    }

    @Transactional
    public Map<String, Object> enviar(Long conversacionId, User usuario, String contenido) {
        String texto = validarContenido(contenido);
        Conversacion conversacion = cargarParticipando(conversacionId, usuario);
        return guardarMensaje(conversacion, usuario, texto);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> bandeja(User usuario, int page, int size) {
        Page<Conversacion> pagina = conversacionRepository.findDelUsuario(usuario.getId(), PageRequest.of(page, size));
        List<Long> ids = pagina.getContent().stream().map(Conversacion::getId).toList();

        Map<Long, Long> noLeidos = new HashMap<>();
        if (!ids.isEmpty()) {
            mensajeRepository.contarNoLeidosPorConversacion(ids, usuario.getId())
                    .forEach(row -> noLeidos.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue()));
        }

        List<Map<String, Object>> contenido = pagina.getContent().stream()
                .map(c -> resumen(c, usuario, noLeidos.getOrDefault(c.getId(), 0L)))
                .toList();

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("contenido", contenido);
        respuesta.put("paginaActual", pagina.getNumber());
        respuesta.put("totalPaginas", pagina.getTotalPages());
        respuesta.put("totalElementos", pagina.getTotalElements());
        return respuesta;
    }

    // Resumen + ventas registradas en la conversación (para el encabezado de la bandeja).
    @Transactional(readOnly = true)
    public Map<String, Object> resumenConversacion(Long conversacionId, User usuario) {
        Conversacion conversacion = cargarParticipando(conversacionId, usuario);
        Map<String, Object> map = resumen(conversacion, usuario, 0L);
        map.put("ventas", ventasDe(conversacion));
        return map;
    }

    // El vendedor registra que le vendió el producto al comprador de esta conversación. Descuenta
    // el stock y habilita las reseñas (producto por parte del comprador, comprador por parte del
    // vendedor). MarketS no procesa el pago: esto es solo el registro de lo acordado.
    @Transactional
    public Map<String, Object> registrarVenta(Long conversacionId, User usuario, Integer cantidad) {
        Conversacion c = cargarParticipando(conversacionId, usuario);
        if (!c.getVendedor().getId().equals(usuario.getId())) {
            throw new NoAutorizadoException("Solo el vendedor puede registrar la venta");
        }
        int unidades = cantidad != null ? cantidad : 1;
        if (unidades < 1) throw new SolicitudInvalidaException("La cantidad debe ser al menos 1");

        Producto producto = c.getProducto();
        Long productoId = producto.getId();
        String nombreProducto = producto.getNombre();
        User comprador = c.getComprador();
        String vendedorUsername = usuario.getUsername();

        Venta venta = new Venta();
        venta.setConversacion(c);
        venta.setProducto(producto);
        venta.setComprador(comprador);
        venta.setVendedor(c.getVendedor());
        venta.setCantidad(unidades);
        venta.setPrecioUnitario(producto.getPrecio() != null ? producto.getPrecio() : 0.0);
        venta.setFecha(LocalDateTime.now());
        ventaRepository.save(venta);

        // Último paso de escritura a propósito: reducirStock limpia el contexto de persistencia
        // (UPDATE atómico con clearAutomatically) y, si no hay stock, su excepción revierte
        // también la venta recién guardada.
        if (producto.getStock() != null) {
            productoService.reducirStock(productoId, unidades);
        }

        String mensaje = vendedorUsername + " registró la venta de \"" + nombreProducto + "\" a tu nombre. "
                + "Ya puedes calificar el producto.";
        notificacionService.crearDeConversacion(comprador, mensaje, "VENTA_REGISTRADA", productoId, conversacionId);
        if (comprador.getEmail() != null && !comprador.getEmail().isBlank()) {
            emailService.enviarCorreo(comprador.getEmail(), "Compra registrada: \"" + nombreProducto + "\" - MarketS",
                    mensaje + "\n\nCalifica el producto: " + frontendLinkBuilder.producto(productoId));
        }

        return Map.of("ventaId", venta.getId(), "cantidad", unidades);
    }

    // El vendedor califica al comprador de una venta (una sola vez por venta).
    @Transactional
    public void calificarComprador(Long ventaId, User vendedor, Integer calificacion, String comentario) {
        Venta venta = ventaRepository.findById(ventaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Venta no encontrada"));
        if (!venta.getVendedor().getId().equals(vendedor.getId())) {
            throw new NoAutorizadoException("No autorizado");
        }
        if (calificacion == null || calificacion < 1 || calificacion > 5) {
            throw new SolicitudInvalidaException("La calificación debe ser entre 1 y 5");
        }
        if (resenaCompradorRepository.existsByVentaId(ventaId)) {
            throw new SolicitudInvalidaException("Ya calificaste al comprador de esta venta");
        }
        String texto = comentario != null && !comentario.isBlank() ? comentario.trim() : null;
        if (texto != null && texto.length() > 500) texto = texto.substring(0, 500);

        ResenaComprador r = new ResenaComprador();
        r.setVenta(venta);
        r.setVendedor(venta.getVendedor());
        r.setComprador(venta.getComprador());
        r.setCalificacion(calificacion);
        r.setComentario(texto);
        r.setFecha(LocalDateTime.now());
        resenaCompradorRepository.save(r);
    }

    private List<Map<String, Object>> ventasDe(Conversacion c) {
        List<Venta> ventas = ventaRepository.findByConversacion(c.getId());
        if (ventas.isEmpty()) return List.of();
        Set<Long> calificadas = Set.copyOf(resenaCompradorRepository.findVentaIdsCalificadas(
                ventas.stream().map(Venta::getId).toList()));
        return ventas.stream().map(v -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.getId());
            m.put("cantidad", v.getCantidad());
            m.put("precioUnitario", v.getPrecioUnitario());
            m.put("total", v.getTotal());
            m.put("fecha", v.getFecha().toString());
            m.put("compradorCalificado", calificadas.contains(v.getId()));
            return m;
        }).toList();
    }

    @Transactional(readOnly = true)
    public long noLeidos(User usuario) {
        return mensajeRepository.contarNoLeidosDelUsuario(usuario.getId());
    }

    // ── Internos ────────────────────────────────────────────────────────────

    private Conversacion crearConversacion(Producto producto, User comprador) {
        String rol = comprador.getRol() != null ? comprador.getRol().getRolname() : "";
        if ("ROLE_ADMIN".equals(rol) || "ROLE_MODERADOR".equals(rol)) {
            throw new SolicitudInvalidaException("Los administradores y moderadores no pueden contactar vendedores con su cuenta.");
        }
        if (!producto.getActivo()) {
            throw new SolicitudInvalidaException("Este producto ya no está disponible.");
        }
        User vendedor = producto.getVendedor();
        if (vendedor == null) {
            throw new SolicitudInvalidaException("Este producto no tiene vendedor asignado.");
        }
        if (vendedor.getId().equals(comprador.getId())) {
            throw new SolicitudInvalidaException("No puedes escribirte a ti mismo sobre tu propio producto.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        Conversacion c = new Conversacion();
        c.setProducto(producto);
        c.setComprador(comprador);
        c.setVendedor(vendedor);
        c.setFechaCreacion(ahora);
        c.setFechaUltimoMensaje(ahora);
        return conversacionRepository.save(c);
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

    private String validarContenido(String contenido) {
        String texto = contenido != null ? contenido.trim() : "";
        if (texto.isEmpty()) throw new SolicitudInvalidaException("El mensaje no puede estar vacío");
        if (texto.length() > MAX_CONTENIDO) {
            throw new SolicitudInvalidaException("El mensaje no puede superar los " + MAX_CONTENIDO + " caracteres");
        }
        return texto;
    }

    private Map<String, Object> paginaMensajes(Conversacion conversacion, User lector, int page) {
        mensajeRepository.marcarLeidos(conversacion.getId(), lector.getId());
        Page<MensajeConversacion> pagina = mensajeRepository.findPagina(
                conversacion.getId(), PageRequest.of(page, TAMANO_PAGINA_MENSAJES));

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("conversacionId", conversacion.getId());
        respuesta.put("mensajes", pagina.getContent().stream().map(m -> mensajeToMap(m, lector.getId())).toList());
        respuesta.put("page", page);
        respuesta.put("hayMasAntiguos", pagina.hasNext());
        return respuesta;
    }

    private Map<String, Object> guardarMensaje(Conversacion conversacion, User autor, String texto) {
        LocalDateTime ahora = LocalDateTime.now();
        MensajeConversacion m = new MensajeConversacion();
        m.setConversacion(conversacion);
        m.setAutor(autor);
        m.setContenido(texto);
        m.setFechaEnvio(ahora);
        mensajeRepository.save(m);

        conversacion.setFechaUltimoMensaje(ahora);
        conversacion.setUltimoMensaje(texto.length() > 200 ? texto.substring(0, 197) + "..." : texto);
        conversacionRepository.save(conversacion);

        notificarDestinatario(conversacion, autor, texto);

        Map<String, Object> respuesta = mensajeToMap(m, autor.getId());
        respuesta.put("conversacionId", conversacion.getId());
        return respuesta;
    }

    private void notificarDestinatario(Conversacion c, User autor, String texto) {
        boolean escribeComprador = c.getComprador().getId().equals(autor.getId());
        User destinatario = escribeComprador ? c.getVendedor() : c.getComprador();
        String producto = c.getProducto().getNombre();
        String resumen = texto.length() > 80 ? texto.substring(0, 80) + "…" : texto;

        notificacionService.crearDeConversacion(
                destinatario,
                autor.getUsername() + " te escribió sobre \"" + producto + "\": " + resumen,
                "NUEVO_MENSAJE_CONVERSACION",
                c.getProducto().getId(),
                c.getId());

        if (destinatario.getEmail() != null && !destinatario.getEmail().isBlank()) {
            emailService.enviarCorreo(
                    destinatario.getEmail(),
                    "Nuevo mensaje sobre \"" + producto + "\" - MarketS",
                    autor.getUsername() + " te escribió:\n\n" + texto
                            + "\n\nResponder en MarketS: " + frontendLinkBuilder.conversacion(c.getId()));
        }
    }

    private Map<String, Object> resumen(Conversacion c, User lector, long noLeidos) {
        boolean soyVendedor = c.getVendedor().getId().equals(lector.getId());
        User otro = soyVendedor ? c.getComprador() : c.getVendedor();
        Producto p = c.getProducto();

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", c.getId());
        map.put("productoId", p.getId());
        map.put("productoNombre", p.getNombre());
        map.put("productoPrecio", p.getPrecio());
        map.put("productoImagen", p.getImagen());
        map.put("productoImagenThumb", p.getImagenThumb());
        map.put("productoStock", p.getStock());
        map.put("productoActivo", p.getActivo());
        map.put("soyVendedor", soyVendedor);
        map.put("otroUsuarioId", otro.getId());
        map.put("otroUsername", otro.getUsername());
        map.put("ultimoMensaje", c.getUltimoMensaje());
        map.put("fechaUltimoMensaje", c.getFechaUltimoMensaje().toString());
        map.put("noLeidos", noLeidos);
        return map;
    }

    private Map<String, Object> mensajeToMap(MensajeConversacion m, Long lectorId) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", m.getId());
        map.put("autorId", m.getAutor().getId());
        map.put("autorUsername", m.getAutor().getUsername());
        map.put("propio", m.getAutor().getId().equals(lectorId));
        map.put("contenido", m.getContenido());
        map.put("fechaEnvio", m.getFechaEnvio().toString());
        map.put("leido", m.isLeido());
        return map;
    }
}
