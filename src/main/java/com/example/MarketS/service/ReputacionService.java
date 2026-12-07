package com.example.MarketS.service;

import com.example.MarketS.dto.ReputacionDTO;
import com.example.MarketS.repository.ResenaCompradorRepository;
import com.example.MarketS.repository.ResenaRepository;
import com.example.MarketS.repository.VentaRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Calcula la reputación de un usuario (como vendedor o como comprador) combinando el promedio
// de calificaciones (estrellas) con la tasa de éxito de sus transacciones, estilo el
// "termómetro" de Mercado Libre. Ver MARKETS-VISION-Y-FUNCIONALIDADES.md tarea #2.
@Service
public class ReputacionService {

    // Con menos de este número de ventas registradas se considera que no hay historial
    // suficiente para un score confiable — se muestra "Nuevo".
    private static final int MIN_TRANSACCIONES = 3;

    // MarketS 2.0 (ver MS2version.md): las transacciones son las ventas que el vendedor registra
    // en sus conversaciones (ver Venta). Ya no existen ventas "fallidas" (el antiguo pedido
    // rechazado), así que el score sale de las estrellas y, sin calificaciones, del historial.
    private static final long FALLIDOS = 0L;

    private final ResenaRepository resenaRepository;
    private final ResenaCompradorRepository resenaCompradorRepository;
    private final VentaRepository ventaRepository;

    public ReputacionService(ResenaRepository resenaRepository,
                              ResenaCompradorRepository resenaCompradorRepository,
                              VentaRepository ventaRepository) {
        this.resenaRepository = resenaRepository;
        this.resenaCompradorRepository = resenaCompradorRepository;
        this.ventaRepository = ventaRepository;
    }

    public ReputacionDTO calcularVendedor(Long vendedorId) {
        double avgEstrellas = resenaRepository.avgCalificacionByVendedorId(vendedorId);
        long totalCalificaciones = resenaRepository.countByProductoVendedorId(vendedorId);
        long exitosos = ventaRepository.countByVendedorId(vendedorId);
        return calcular(avgEstrellas, totalCalificaciones, exitosos, FALLIDOS);
    }

    public ReputacionDTO calcularComprador(Long compradorId) {
        double avgEstrellas = resenaCompradorRepository.avgCalificacionByCompradorId(compradorId);
        long totalCalificaciones = resenaCompradorRepository.countByCompradorId(compradorId);
        long exitosos = ventaRepository.countByCompradorId(compradorId);
        return calcular(avgEstrellas, totalCalificaciones, exitosos, FALLIDOS);
    }

    // Batch: reputación de vendedores para una lista de ids en un número fijo de queries (3),
    // en vez de 4 por vendedor — evita el N+1 que hacía lento el panel de admin con muchos
    // usuarios (ver AdminApiController.distribucionReputacion).
    public Map<Long, ReputacionDTO> calcularVendedoresBatch(List<Long> vendedorIds) {
        if (vendedorIds.isEmpty()) return Map.of();

        Map<Long, double[]> resenas = new HashMap<>();
        resenaRepository.findEstadisticasAgrupadasPorVendedor().forEach(row -> {
            Long id = ((Number) row[0]).longValue();
            double avg = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
            long count = ((Number) row[2]).longValue();
            resenas.put(id, new double[]{ avg, count });
        });
        Map<Long, Long> exitosos = aMapa(ventaRepository.countAgrupadoPorVendedor());

        Map<Long, ReputacionDTO> resultado = new HashMap<>();
        for (Long id : vendedorIds) {
            double[] stats = resenas.getOrDefault(id, new double[]{ 0.0, 0 });
            resultado.put(id, calcular(stats[0], (long) stats[1], exitosos.getOrDefault(id, 0L), FALLIDOS));
        }
        return resultado;
    }

    // Batch: mismo criterio que calcularVendedoresBatch pero para compradores.
    public Map<Long, ReputacionDTO> calcularCompradoresBatch(List<Long> compradorIds) {
        if (compradorIds.isEmpty()) return Map.of();

        Map<Long, double[]> resenas = new HashMap<>();
        resenaCompradorRepository.findEstadisticasAgrupadasPorComprador().forEach(row -> {
            Long id = ((Number) row[0]).longValue();
            double avg = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
            long count = ((Number) row[2]).longValue();
            resenas.put(id, new double[]{ avg, count });
        });
        Map<Long, Long> exitosos = aMapa(ventaRepository.countAgrupadoPorComprador());

        Map<Long, ReputacionDTO> resultado = new HashMap<>();
        for (Long id : compradorIds) {
            double[] stats = resenas.getOrDefault(id, new double[]{ 0.0, 0 });
            resultado.put(id, calcular(stats[0], (long) stats[1], exitosos.getOrDefault(id, 0L), FALLIDOS));
        }
        return resultado;
    }

    private Map<Long, Long> aMapa(List<Object[]> filas) {
        Map<Long, Long> mapa = new HashMap<>();
        filas.forEach(fila -> mapa.put(((Number) fila[0]).longValue(), ((Number) fila[1]).longValue()));
        return mapa;
    }

    private ReputacionDTO calcular(double avgEstrellas, long totalCalificaciones, long exitosos, long fallidos) {
        long resueltos = exitosos + fallidos;
        if (resueltos < MIN_TRANSACCIONES) {
            return ReputacionDTO.nuevo(totalCalificaciones > 0 ? avgEstrellas : null, totalCalificaciones);
        }

        Double normEstrellas = totalCalificaciones > 0 ? avgEstrellas / 5.0 : null;
        double tasaExito = (double) exitosos / resueltos;
        // Sin ventas fallidas la tasa de éxito siempre es 1: si hay calificaciones, mandan ellas.
        double fraccion = normEstrellas != null ? normEstrellas : tasaExito;

        int score = (int) Math.round(fraccion * 100);
        String nivel = nivelDe(score);

        return new ReputacionDTO(
                "CALCULADA",
                score,
                nivel,
                totalCalificaciones > 0 ? avgEstrellas : null,
                totalCalificaciones,
                tasaExito,
                resueltos
        );
    }

    private String nivelDe(int score) {
        if (score < 20) return "BAJA";
        if (score < 40) return "REGULAR";
        if (score < 60) return "BUENA";
        if (score < 80) return "MUY_BUENA";
        return "EXCELENTE";
    }
}
