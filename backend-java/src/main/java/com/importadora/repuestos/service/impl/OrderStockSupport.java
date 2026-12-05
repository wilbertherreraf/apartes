package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.entity.InventoryMovementEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.OrderLineEntity;
import com.importadora.repuestos.entity.ReservationEntity;
import com.importadora.repuestos.entity.StockEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.InventoryMovementRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import com.importadora.repuestos.repository.StockRepository;
import com.importadora.repuestos.service.SettingService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Efectos de stock del ciclo del pedido (spec 6): la reserva retiene
 * `MAIN_STORE`, la entrega descuenta y deja un `EXIT`, la devolucion repone y
 * deja un `REENTRY`. Un SKU sin fila `MAIN_STORE` no se controla: se ignora.
 * Todo corre dentro de la transaccion del pedido, asi un 422 hace rollback.
 */
@Service
public class OrderStockSupport {

    static final String MAIN_STORE = "MAIN_STORE";
    private static final String PENDING = "PENDING";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String EXIT = "EXIT";
    private static final String REENTRY = "REENTRY";

    private final StockRepository stock;
    private final InventoryMovementRepository movements;
    private final ReservationRepository reservations;
    private final MasterProductRepository products;
    private final SettingService settings;

    public OrderStockSupport(
            StockRepository stock,
            InventoryMovementRepository movements,
            ReservationRepository reservations,
            MasterProductRepository products,
            SettingService settings) {
        this.stock = stock;
        this.movements = movements;
        this.reservations = reservations;
        this.products = products;
        this.settings = settings;
    }

    /** Reserva solo SKU controlados; nunca bloquea la creacion por falta de stock. */
    public void reserveForOrder(OrderEntity order, List<OrderLineEntity> lines) {
        if (order == null || order.getId() == null || lines == null || lines.isEmpty()) {
            return;
        }
        Instant expiresAt = Instant.now()
                .plus(Duration.ofHours(settings.reservationTtlHours()));
        for (OrderLineEntity line : lines) {
            if (!stock.existsByProductIdAndLocationType(line.getProductId(), MAIN_STORE)) {
                continue;
            }
            reservations.save(ReservationEntity.pending(
                    order.getId(),
                    order.getCustomerId(),
                    line.getProductId(),
                    line.getQuantity(),
                    expiresAt));
        }
    }

    public void confirmReservations(Long orderId) {
        for (ReservationEntity reservation
                : reservations.findByOrderIdAndStatus(orderId, PENDING)) {
            reservation.confirm();
        }
    }

    public void fulfillReservations(Long orderId) {
        for (ReservationEntity reservation
                : reservations.findByOrderIdAndStatus(orderId, CONFIRMED)) {
            reservation.fulfill();
        }
    }

    public void cancelReservations(Long orderId) {
        for (ReservationEntity reservation
                : reservations.findByOrderIdAndStatusIn(orderId, List.of(PENDING, CONFIRMED))) {
            reservation.cancel();
        }
    }

    /**
     * Descuenta el stock vendido y deja la bitacora. Si una linea controlada no
     * alcanza, responde 422 y la transaccion revierte todo. La reserva pasa a
     * `FULFILLED` (spec 6.3); una devolucion posterior ya no la toca.
     */
    public void deductForDelivery(OrderEntity order, List<OrderLineEntity> lines) {
        Instant now = Instant.now();
        for (OrderLineEntity line : lines) {
            Optional<StockEntity> row =
                    stock.findRow(line.getProductId(), MAIN_STORE, null);
            if (row.isEmpty()) {
                continue;
            }
            int updated = stock.addQuantity(row.get().getId(), -line.getQuantity(), now);
            if (updated == 0) {
                throw new BusinessRuleException(
                        "Stock insuficiente: " + internalCode(line.getProductId()));
            }
            movements.save(InventoryMovementEntity.of(
                    line.getProductId(),
                    MAIN_STORE,
                    null,
                    EXIT,
                    line.getQuantity(),
                    order.getId(),
                    null));
        }
        fulfillReservations(order.getId());
    }

    public void restoreForReturn(OrderEntity order, List<OrderLineEntity> lines) {
        Instant now = Instant.now();
        for (OrderLineEntity line : lines) {
            Optional<StockEntity> row =
                    stock.findRow(line.getProductId(), MAIN_STORE, null);
            if (row.isEmpty()) {
                continue;
            }
            stock.addQuantity(row.get().getId(), line.getQuantity(), now);
            movements.save(InventoryMovementEntity.of(
                    line.getProductId(),
                    MAIN_STORE,
                    null,
                    REENTRY,
                    line.getQuantity(),
                    order.getId(),
                    null));
        }
    }

    /** Solo en el camino de error: un `findById` extra, nunca una consulta masiva. */
    private String internalCode(Long productId) {
        return products.findById(productId)
                .map(MasterProductEntity::getInternalCode)
                .orElse(String.valueOf(productId));
    }
}
