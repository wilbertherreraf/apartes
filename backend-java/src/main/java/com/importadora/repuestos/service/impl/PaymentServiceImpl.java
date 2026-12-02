package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.PaymentCreateRequest;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.PaymentEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.PaymentRepository;
import com.importadora.repuestos.repository.UserRepository;
import com.importadora.repuestos.service.PaymentService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Registro de cobros. NO modifica customers.current_balance: el saldo es
 * informativo y se maneja a mano (AGENTS.md §4).
 */
@Service
public class PaymentServiceImpl implements PaymentService {

    private static final Set<String> METHODS = Set.of("CASH", "QR", "TRANSFER");
    private static final int MAX_PAGE_SIZE = 100;

    private final PaymentRepository payments;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final UserRepository users;

    public PaymentServiceImpl(
            PaymentRepository payments,
            CustomerRepository customers,
            OrderRepository orders,
            UserRepository users) {
        this.payments = payments;
        this.customers = customers;
        this.orders = orders;
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentSummary> list(Long userId, int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));

        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        Page<PaymentEntity> found;
        if ("DISTRIBUTOR".equals(user.getRole())) {
            if (user.getDistributorId() == null) {
                throw new BusinessRuleException("El usuario no tiene distribuidor asociado");
            }
            found = payments.findForDistributor(user.getDistributorId(), pageable);
        } else {
            found = payments.findAllByOrderByPaymentDateDesc(pageable);
        }

        List<Long> customerIds = found.getContent().stream()
                .map(PaymentEntity::getCustomerId)
                .distinct()
                .toList();
        Map<Long, CustomerEntity> byId = customers.findAllById(customerIds).stream()
                .collect(Collectors.toMap(CustomerEntity::getId, Function.identity()));

        return found.map(payment -> toSummary(payment, byId.get(payment.getCustomerId())));
    }

    @Override
    @Transactional
    public PaymentSummary create(PaymentCreateRequest request) {
        if (request == null || request.customerId() == null) {
            throw new BusinessRuleException("El cobro necesita un cliente");
        }
        if (request.amountBs() == null || request.amountBs().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("El monto del cobro debe ser mayor a cero");
        }
        String method = normalizeMethod(request.method());

        CustomerEntity customer = customers.findById(request.customerId())
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));

        if (request.orderId() != null) {
            OrderEntity order = orders.findById(request.orderId())
                    .orElseThrow(() -> new NotFoundException("Pedido no encontrado"));
            if (!customer.getId().equals(order.getCustomerId())) {
                throw new BusinessRuleException("El pedido no pertenece a ese cliente");
            }
        }

        String reference = StringUtils.hasText(request.reference())
                ? request.reference().trim()
                : null;
        PaymentEntity payment = payments.save(PaymentEntity.register(
                customer.getId(),
                request.orderId(),
                request.amountBs(),
                method,
                reference));
        return toSummary(payment, customer);
    }

    private static PaymentSummary toSummary(PaymentEntity payment, CustomerEntity customer) {
        return new PaymentSummary(
                payment.getId(),
                payment.getCustomerId(),
                customer == null ? null : customer.getName(),
                payment.getOrderId(),
                payment.getAmountBs(),
                payment.getMethod(),
                payment.getReference(),
                payment.getPaymentDate());
    }

    private static String normalizeMethod(String method) {
        if (!StringUtils.hasText(method)) {
            throw new BusinessRuleException("El método de pago es obligatorio");
        }
        String normalized = method.trim().toUpperCase(Locale.ROOT);
        if (!METHODS.contains(normalized)) {
            throw new BusinessRuleException("Método de pago inválido: " + method);
        }
        return normalized;
    }
}
