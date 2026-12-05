package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.PaymentEntity;
import com.importadora.repuestos.repository.CustomerRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

/** Mapeo de cobros a su DTO con el nombre del cliente (listados y ficha 360). */
@Component
public class PaymentSummaryAssembler {

    private final CustomerRepository customers;

    public PaymentSummaryAssembler(CustomerRepository customers) {
        this.customers = customers;
    }

    public Page<PaymentSummary> toSummaries(Page<PaymentEntity> found) {
        Map<Long, CustomerEntity> byId = customersById(found.getContent());
        return found.map(payment -> toSummary(payment, byId.get(payment.getCustomerId())));
    }

    public List<PaymentSummary> toSummaries(List<PaymentEntity> found) {
        Map<Long, CustomerEntity> byId = customersById(found);
        return found.stream()
                .map(payment -> toSummary(payment, byId.get(payment.getCustomerId())))
                .toList();
    }

    public static PaymentSummary toSummary(PaymentEntity payment, CustomerEntity customer) {
        return new PaymentSummary(
                payment.getId(),
                payment.getCustomerId(),
                customer == null ? null : customer.getOwnerName(),
                payment.getOrderId(),
                payment.getAmountBs(),
                payment.getMethod(),
                payment.getReference(),
                payment.getPaymentDate(),
                payment.isVoided());
    }

    private Map<Long, CustomerEntity> customersById(List<PaymentEntity> found) {
        List<Long> ids = found.stream().map(PaymentEntity::getCustomerId).distinct().toList();
        return ids.isEmpty()
                ? Map.of()
                : customers.findAllById(ids).stream()
                        .collect(Collectors.toMap(CustomerEntity::getId, Function.identity()));
    }
}
