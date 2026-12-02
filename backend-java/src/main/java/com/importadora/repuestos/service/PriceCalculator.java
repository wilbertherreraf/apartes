package com.importadora.repuestos.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Regla §4 (ajustada en V3 por moneda del perfil):
 *   USD: sale_price_bs = costo_usd * tasa_cambio_usd_bs * (1 + porcentaje/100)
 *   BOB: sale_price_bs = costo_bs  * (1 + porcentaje/100)
 * Gastos de importacion (flete, aduana, poliza) NO participan.
 */
@Component
public class PriceCalculator {

    public static final String USD = "USD";
    public static final String BOB = "BOB";

    public BigDecimal salePriceBs(
            BigDecimal costOriginal,
            BigDecimal tasaCambioUsdBs,
            BigDecimal porcentajeAdicion,
            String priceCurrency) {
        BigDecimal factor = BigDecimal.ONE.add(porcentajeAdicion.movePointLeft(2));
        BigDecimal base = BOB.equalsIgnoreCase(priceCurrency)
                ? costOriginal
                : costOriginal.multiply(tasaCambioUsdBs);
        return base.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }

    /** Compatibilidad: perfiles en USD. */
    public BigDecimal salePriceBs(
            BigDecimal costOriginalUsd,
            BigDecimal tasaCambioUsdBs,
            BigDecimal porcentajeAdicion) {
        return salePriceBs(costOriginalUsd, tasaCambioUsdBs, porcentajeAdicion, USD);
    }
}
