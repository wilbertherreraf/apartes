package com.importadora.repuestos.service;

import java.math.BigDecimal;

/**
 * @param porcentajeAdicion en porcentaje: 20 significa 20 %.
 * @param fleteTotal        informativo: NO afecta el precio de venta.
 * @param aduanaTotal       informativo: NO afecta el precio de venta.
 * @param polizaTotal       informativo: NO afecta el precio de venta.
 */
public record ImportCreateCommand(
        String fileName,
        byte[] content,
        long profileId,
        BigDecimal porcentajeAdicion,
        BigDecimal tasaCambioUsdBs,
        BigDecimal fleteTotal,
        BigDecimal aduanaTotal,
        BigDecimal polizaTotal) {
}
