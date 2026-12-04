package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.MovementSummary;
import com.importadora.repuestos.dto.StockAdjustmentRequest;
import com.importadora.repuestos.dto.StockSummary;
import org.springframework.data.domain.Page;

public interface StockService {

    /** Listado del panel (ADMIN): filtra por texto, ubicacion, distribuidor y bajo stock. */
    Page<StockSummary> list(
            String q, String locationType, Long distributorId, Boolean lowStock, int page, int size);

    /** Stock de la ubicacion del DISTRIBUTOR, sin costos ni precios. */
    Page<StockSummary> listForDistributor(Long userId, int page, int size);

    /** Bitacora de movimientos, mas reciente primero; `productId` opcional. */
    Page<MovementSummary> movements(Long productId, int page, int size);

    /** Ajuste atomico con su movimiento ENTRY/EXIT en la misma transaccion. */
    StockSummary adjust(StockAdjustmentRequest request);
}
