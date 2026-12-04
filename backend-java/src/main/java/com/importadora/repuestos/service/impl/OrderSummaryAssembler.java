package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.OrderLineView;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.OrderLineEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.OrderLineRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Arma OrderSummary con sus lineas, precios, el nombre del cliente y el
 * distribuidor asignado. Lo usan pedidos y solicitudes de credito para no
 * duplicar el calculo del total.
 */
@Component
public class OrderSummaryAssembler {

    private final OrderLineRepository orderLines;
    private final MasterProductRepository products;
    private final CustomerRepository customers;
    private final RegionalDistributorRepository distributors;

    public OrderSummaryAssembler(
            OrderLineRepository orderLines,
            MasterProductRepository products,
            CustomerRepository customers,
            RegionalDistributorRepository distributors) {
        this.orderLines = orderLines;
        this.products = products;
        this.customers = customers;
        this.distributors = distributors;
    }

    public List<OrderSummary> toSummaries(List<OrderEntity> found) {
        if (found.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = found.stream().map(OrderEntity::getId).toList();
        List<OrderLineEntity> allLines = orderLines.findByOrderIdInOrderByIdAsc(orderIds);

        Set<Long> productIds = allLines.stream()
                .map(OrderLineEntity::getProductId)
                .collect(Collectors.toSet());
        Map<Long, MasterProductEntity> productMap = products.findAllById(productIds).stream()
                .collect(Collectors.toMap(MasterProductEntity::getId, product -> product));
        Map<Long, List<OrderLineEntity>> linesByOrder = allLines.stream()
                .collect(Collectors.groupingBy(OrderLineEntity::getOrderId));

        List<Long> customerIds = found.stream().map(OrderEntity::getCustomerId).distinct().toList();
        Map<Long, CustomerEntity> customerMap = customers.findAllById(customerIds).stream()
                .collect(Collectors.toMap(CustomerEntity::getId, Function.identity()));

        List<Long> distributorIds = found.stream()
                .map(OrderEntity::getDistributorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, RegionalDistributorEntity> distributorMap = distributorIds.isEmpty()
                ? Map.of()
                : distributors.findAllById(distributorIds).stream()
                        .collect(Collectors.toMap(
                                RegionalDistributorEntity::getId, Function.identity()));

        List<OrderSummary> summaries = new ArrayList<>();
        for (OrderEntity order : found) {
            List<OrderLineEntity> lines = linesByOrder.getOrDefault(order.getId(), List.of());
            List<OrderLineView> views = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (OrderLineEntity line : lines) {
                MasterProductEntity product = productMap.get(line.getProductId());
                BigDecimal lineTotal = line.getLineTotalBs();
                total = total.add(lineTotal);
                views.add(new OrderLineView(
                        line.getProductId(),
                        product == null ? null : product.getInternalCode(),
                        product == null ? null : product.getDescription(),
                        line.getQuantity(),
                        line.getUnitPriceBs(),
                        lineTotal));
            }
            CustomerEntity customer = customerMap.get(order.getCustomerId());
            RegionalDistributorEntity distributor = order.getDistributorId() == null
                    ? null
                    : distributorMap.get(order.getDistributorId());
            summaries.add(new OrderSummary(
                    order.getId(),
                    customer == null ? null : customer.getOwnerName(),
                    order.getDistributorId(),
                    distributor == null ? null : distributor.getName(),
                    order.getClientUuid() == null ? null : order.getClientUuid().toString(),
                    order.getType(),
                    order.getStatus(),
                    total,
                    order.getCreatedAt(),
                    views));
        }
        return summaries;
    }
}
