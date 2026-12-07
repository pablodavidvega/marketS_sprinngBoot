package com.example.MarketS.dto;

import java.util.List;

// Embudo de adopción de la comunidad, para el panel de administrador. No es un único funnel
// lineal: "publicaron" y "compraron" son dos tramos independientes que parten de "registrados"
// (un cliente nunca publica, un vendedor también puede comprar). "Conversaciones sin venta"
// reemplaza al antiguo abandono de checkout: conversaciones con más de 24 h que no terminaron
// en una venta registrada.
public record EmbudoAdminDTO(
        long totalRegistrados,
        long totalVendedores,
        long totalPublicaron,
        long totalCompraron,
        long conversacionesElegibles,
        long conversacionesSinVenta,
        Double tasaConversacionesSinVenta,
        Double diasPromedioRegistroAPublicacion,
        List<PuntoSemana> registrosPorSemana
) {
    public record PuntoSemana(String semana, long total) {}
}
