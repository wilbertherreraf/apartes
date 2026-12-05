package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.ReservationSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.ReservationEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import com.importadora.repuestos.service.ReservationService;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Listado de reservas con expiracion lazy (spec 4.4): `EXPIRED` no se persiste,
 * se calcula como `PENDING` con `expires_at` vencido.
 */
@Service
public class ReservationServiceImpl implements ReservationService {

    private static final Set<String> STATUSES =
            Set.of("PENDING", "CONFIRMED", "EXPIRED", "CANCELLED", "FULFILLED");
    private static final String PENDING = "PENDING";
    private static final String EXPIRED = "EXPIRED";

    private final ReservationRepository reservations;
    private final CustomerRepository customers;
    private final MasterProductRepository products;

    public ReservationServiceImpl(
            ReservationRepository reservations,
            CustomerRepository customers,
            MasterProductRepository products) {
        this.reservations = reservations;
        this.customers = customers;
        this.products = products;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReservationSummary> list(String status, Long customerId, int page, int size) {
        String filter = normalizeStatus(status);
        Instant now = Instant.now();
        Page<ReservationEntity> found =
                reservations.search(filter, customerId, PageSupport.pageable(page, size));

        Map<Long, String> customerNames = customerNames(found.getContent().stream()
                .map(ReservationEntity::getCustomerId)
                .distinct()
                .toList());
        Map<Long, MasterProductEntity> productsById = productsById(found.getContent().stream()
                .map(ReservationEntity::getProductId)
                .distinct()
                .toList());

        return found.map(reservation -> {
            MasterProductEntity product = productsById.get(reservation.getProductId());
            return new ReservationSummary(
                    reservation.getId(),
                    reservation.getCustomerId(),
                    customerNames.get(reservation.getCustomerId()),
                    reservation.getProductId(),
                    product == null ? null : product.getInternalCode(),
                    product == null ? null : product.getDescription(),
                    reservation.getQuantity(),
                    reservation.getStatus(),
                    effectiveStatus(reservation, now),
                    reservation.getExpiresAt(),
                    reservation.getCreatedAt());
        });
    }

    /** Una reserva `PENDING` vencida se reporta como `EXPIRED` sin persistirlo. */
    private static String effectiveStatus(ReservationEntity reservation, Instant now) {
        if (PENDING.equals(reservation.getStatus())
                && !reservation.getExpiresAt().isAfter(now)) {
            return EXPIRED;
        }
        return reservation.getStatus();
    }

    /** `null`/blanco no filtra; cualquier otro valor debe ser un estado valido. */
    private static String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw new BusinessRuleException("status invalido: " + status);
        }
        return normalized;
    }

    private Map<Long, String> customerNames(Collection<Long> customerIds) {
        if (customerIds.isEmpty()) {
            return Map.of();
        }
        return customers.findAllById(customerIds).stream()
                .collect(Collectors.toMap(CustomerEntity::getId, CustomerEntity::getOwnerName));
    }

    private Map<Long, MasterProductEntity> productsById(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        return products.findAllById(productIds).stream()
                .collect(Collectors.toMap(MasterProductEntity::getId, Function.identity()));
    }
}
