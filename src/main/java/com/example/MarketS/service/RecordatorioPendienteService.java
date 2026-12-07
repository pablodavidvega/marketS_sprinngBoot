package com.example.MarketS.service;

import com.example.MarketS.model.Conversacion;
import com.example.MarketS.model.MensajeConversacion;
import com.example.MarketS.model.Pregunta;
import com.example.MarketS.model.User;
import com.example.MarketS.repository.MensajeConversacionRepository;
import com.example.MarketS.repository.NotificacionRepository;
import com.example.MarketS.repository.PreguntaRepository;
import com.example.MarketS.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// Recordatorios diarios de "asuntos pendientes": a diferencia de una Notificacion normal (se
// crea una vez, se marca leída y queda cerrada para siempre), estos vuelven a generarse cada
// día mientras el asunto de fondo (no la notificación) siga sin resolverse. La resolución se
// detecta consultando el estado real de Pregunta/MensajeConversacion, no la tabla notificacion.
@Service
@RequiredArgsConstructor
public class RecordatorioPendienteService {

    private static final Logger logger = LoggerFactory.getLogger(RecordatorioPendienteService.class);

    // Para chat y pregunta (que sí tienen timestamp del evento), exigimos esta antigüedad
    // mínima antes del primer recordatorio, para no avisar el mismo día que se generó el
    // pendiente si el job corre poco después.
    private static final int HORAS_GRACIA_CHAT_PREGUNTA = 6;

    // Solo se recuerdan mensajes de la última semana: pasado ese tiempo la conversación se da
    // por terminada y no se insiste más.
    private static final int DIAS_MAXIMOS_RECORDATORIO_CHAT = 7;

    private final MensajeConversacionRepository mensajeConversacionRepository;
    private final PreguntaRepository preguntaRepository;
    private final NotificacionRepository notificacionRepository;
    private final UserRepository userRepository;
    private final NotificacionService notificacionService;

    @Scheduled(cron = "0 0 9 * * *")
    public void ejecutarRecordatoriosDiarios() {
        LocalDateTime inicioDeHoy = LocalDate.now().atStartOfDay();
        ejecutarSeguro("mensaje sin responder", () -> recordarMensajesSinResponder(inicioDeHoy));
        ejecutarSeguro("pregunta sin responder", () -> recordarPreguntasSinResponder(inicioDeHoy));
    }

    private void ejecutarSeguro(String nombre, Runnable tarea) {
        try {
            tarea.run();
        } catch (Exception e) {
            logger.error("Error generando recordatorios de '{}': {}", nombre, e.getMessage(), e);
        }
    }

    // Mensajes de una conversación por producto que la otra parte ni siquiera leyó.
    @Transactional
    void recordarMensajesSinResponder(LocalDateTime inicioDeHoy) {
        LocalDateTime hasta = LocalDateTime.now().minusHours(HORAS_GRACIA_CHAT_PREGUNTA);
        LocalDateTime desde = LocalDateTime.now().minusDays(DIAS_MAXIMOS_RECORDATORIO_CHAT);

        for (MensajeConversacion ultimo : mensajeConversacionRepository.findUltimosSinLeer(desde, hasta)) {
            Conversacion c = ultimo.getConversacion();
            boolean autorEsVendedor = ultimo.getAutor().getId().equals(c.getVendedor().getId());
            User destinatario = autorEsVendedor ? c.getComprador() : c.getVendedor();

            if (notificacionRepository.existeRecordatorioConversacionDesde(
                    destinatario.getId(), "RECORDATORIO_MENSAJE_SIN_RESPONDER", c.getId(), inicioDeHoy)) {
                continue;
            }
            notificacionService.crearDeConversacion(destinatario,
                    "Tienes un mensaje sin leer sobre \"" + c.getProducto().getNombre() + "\"",
                    "RECORDATORIO_MENSAJE_SIN_RESPONDER", c.getProducto().getId(), c.getId());
        }
    }

    @Transactional
    void recordarPreguntasSinResponder(LocalDateTime inicioDeHoy) {
        List<Pregunta> pendientes = preguntaRepository.findPendientesDeRespuesta();

        Map<Long, List<Pregunta>> porProducto = pendientes.stream()
                .collect(Collectors.groupingBy(p -> p.getProducto().getId()));

        for (Map.Entry<Long, List<Pregunta>> entry : porProducto.entrySet()) {
            Long productoId = entry.getKey();
            List<Pregunta> preguntasDelProducto = entry.getValue();
            Long vendedorId = preguntasDelProducto.get(0).getProducto().getVendedor() != null
                    ? preguntasDelProducto.get(0).getProducto().getVendedor().getId()
                    : null;
            if (vendedorId == null) continue;

            User destinatario = userRepository.getReferenceById(vendedorId);
            String nombreProducto = preguntasDelProducto.get(0).getProducto().getNombre();
            int cantidad = preguntasDelProducto.size();

            if (notificacionRepository.existeRecordatorioDesde(
                    vendedorId, "RECORDATORIO_PREGUNTA_SIN_RESPONDER", null, productoId, null, inicioDeHoy)) {
                continue;
            }

            String mensaje = cantidad == 1
                    ? "Tenés una pregunta sin responder en tu producto \"" + nombreProducto + "\""
                    : "Tenés " + cantidad + " preguntas sin responder en tu producto \"" + nombreProducto + "\"";
            notificacionService.crear(destinatario, mensaje, "RECORDATORIO_PREGUNTA_SIN_RESPONDER", null, productoId);
        }
    }
}
