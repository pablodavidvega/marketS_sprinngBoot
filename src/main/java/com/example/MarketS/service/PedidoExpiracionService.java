package com.example.MarketS.service;

import com.example.MarketS.model.Pedido;
import com.example.MarketS.repository.PedidoRepository;
import com.example.MarketS.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

// PENDIENTE es un estado fantasma casi instantáneo: solo persiste si el servidor se cae a mitad
// de PedidoApiController.crearPedido, antes de registrar el acuerdo con el vendedor. Este job
// cancela esos pedidos huérfanos pasada una hora (ver Pedido.fecha) y devuelve su stock.
@Service
@RequiredArgsConstructor
public class PedidoExpiracionService {

    private static final Logger logger = LoggerFactory.getLogger(PedidoExpiracionService.class);

    private final PedidoRepository pedidoRepository;
    private final UserRepository userRepository;
    private final NotificacionService notificacionService;
    private final EmailService emailService;
    private final FrontendLinkBuilder frontendLinkBuilder;
    private final ProductoService productoService;

    @Scheduled(cron = "0 0 * * * *")
    public void expirarPedidosSinResolver() {
        ejecutarSeguro("PENDIENTE huérfano", () -> expirar("PENDIENTE", Duration.ofHours(1)));
    }

    private void ejecutarSeguro(String nombre, Runnable tarea) {
        try {
            tarea.run();
        } catch (Exception e) {
            logger.error("Error expirando pedidos en '{}': {}", nombre, e.getMessage(), e);
        }
    }

    @Transactional
    void expirar(String estado, Duration plazoDeGracia) {
        LocalDateTime limite = LocalDateTime.now().minus(plazoDeGracia);
        List<Pedido> vencidos = pedidoRepository.findByFechaBeforeAndEstadoIn(limite, List.of(estado));

        for (Pedido pedido : vencidos) {
            pedido.setEstado("RECHAZADO");
            pedidoRepository.save(pedido);
            // El stock del pedido se reservó (descontó) al crearlo — ver PedidoService.crearPedido —
            // así que al expirar sin resolverse hay que restaurarlo para que vuelva a estar
            // disponible.
            pedido.getDetalles().forEach(d -> productoService.restaurarStock(d.getProducto().getId(), d.getCantidad()));
            notificarExpiracion(pedido);
        }
    }

    private void notificarExpiracion(Pedido pedido) {
        Long id = pedido.getId();
        userRepository.findById(pedido.getUsuario().getId()).ifPresent(comprador -> {
            notificacionService.crear(comprador,
                    "Tu pedido #" + id + " no se pudo registrar, así que se canceló. ¿Todavía te interesa? Podés intentarlo de nuevo desde tu carrito.",
                    "PEDIDO_PAGO_EXPIRADO", id);
            if (comprador.getEmail() != null && !comprador.getEmail().isBlank()) {
                emailService.enviarCorreo(comprador.getEmail(), "Tu pedido #" + id + " se canceló - MarketS",
                        "Tu pedido #" + id + " no se pudo registrar, así que se canceló."
                                + " Si todavía te interesa, podés intentarlo de nuevo desde tu carrito."
                                + "\n\nVer en MarketS: " + frontendLinkBuilder.pedido(false, id));
            }
        });
    }
}
