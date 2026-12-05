package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.SampleSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.SampleEntity;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

/** Mapeo de muestras a su DTO con cliente y producto (listado y ficha 360). */
@Component
public class SampleSummaryAssembler {

    private final CustomerRepository customers;
    private final MasterProductRepository products;

    public SampleSummaryAssembler(
            CustomerRepository customers, MasterProductRepository products) {
        this.customers = customers;
        this.products = products;
    }

    public Page<SampleSummary> toSummaries(Page<SampleEntity> found) {
        List<SampleEntity> content = found.getContent();
        Map<Long, CustomerEntity> customersById = customersById(content);
        Map<Long, MasterProductEntity> productsById = productsById(content);
        return found.map(sample -> toSummary(
                sample,
                customersById.get(sample.getCustomerId()),
                productsById.get(sample.getProductId())));
    }

    public List<SampleSummary> toSummaries(List<SampleEntity> found) {
        Map<Long, CustomerEntity> customersById = customersById(found);
        Map<Long, MasterProductEntity> productsById = productsById(found);
        return found.stream()
                .map(sample -> toSummary(
                        sample,
                        customersById.get(sample.getCustomerId()),
                        productsById.get(sample.getProductId())))
                .toList();
    }

    public static SampleSummary toSummary(
            SampleEntity sample,
            CustomerEntity customer,
            MasterProductEntity product) {
        return new SampleSummary(
                sample.getId(),
                sample.getCustomerId(),
                customer == null ? null : customer.getOwnerName(),
                sample.getProductId(),
                product == null ? null : product.getInternalCode(),
                product == null ? null : product.getDescription(),
                sample.getQuantity(),
                sample.getStatus(),
                sample.getDeliveredAt(),
                sample.getReturnedAt(),
                sample.getCreatedAt());
    }

    private Map<Long, CustomerEntity> customersById(List<SampleEntity> found) {
        List<Long> ids = found.stream().map(SampleEntity::getCustomerId).distinct().toList();
        return ids.isEmpty()
                ? Map.of()
                : customers.findAllById(ids).stream()
                        .collect(Collectors.toMap(CustomerEntity::getId, Function.identity()));
    }

    private Map<Long, MasterProductEntity> productsById(List<SampleEntity> found) {
        List<Long> ids = found.stream().map(SampleEntity::getProductId).distinct().toList();
        return ids.isEmpty()
                ? Map.of()
                : products.findAllById(ids).stream()
                        .collect(Collectors.toMap(
                                MasterProductEntity::getId, Function.identity()));
    }
}
