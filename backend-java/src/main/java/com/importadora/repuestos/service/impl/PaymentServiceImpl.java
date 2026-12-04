package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.PaymentCreateRequest;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.dto.PaymentUpdateRequest;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.PaymentEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.OrderLineRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.PaymentRepository;
import com.importadora.repuestos.repository.UserRepository;
import com.importadora.repuestos.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Registro de cobros con anulacion logica. Cualquier alta, edicion o anulacion
 * recalcula y persiste `customers.current_balance` (spec 3.2).
 */
@Service
public class PaymentServiceImpl implements PaymentService {

    private static final Set<String> METHODS = Set.of("CASH", "QR", "TRANSFER");
    private static final String ADMIN = "ADMIN";
    private static final String DISTRIBUTOR = "DISTRIBUTOR";
    private static final String CUSTOMER = "CUSTOMER";

    private final PaymentRepository payments;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final UserRepository users;
    private final OrderLineRepository orderLines;

    public PaymentServiceImpl(
            PaymentRepository payments,
            CustomerRepository customers,
            OrderRepository orders,
            UserRepository users,
            OrderLineRepository orderLines) {
        this.payments = payments;
        this.customers = customers;
        this.orders = orders;
        this.users = users;
        this.orderLines = orderLines;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentSummary> list(Long userId, Boolean voided, int page, int size) {
        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        if (!ADMIN.equals(user.getRole()) && Boolean.TRUE.equals(voided)) {
            throw new AccessDeniedException("Solo ADMIN puede listar pagos anulados");
        }
        // `voided` es false por defecto: solo el ADMIN puede pedir los anulados.
        boolean filterVoided = Boolean.TRUE.equals(voided);
        PageRequest pageable = PageSupport.pageable(page, size);

        Page<PaymentEntity> found = switch (user.getRole()) {
            case ADMIN -> payments.searchAdmin("", filterVoided, pageable);
            case DISTRIBUTOR -> {
                if (user.getDistributorId() == null) {
                    throw new BusinessRuleException("El usuario no tiene distribuidor asociado");
                }
                yield payments.findByReceivedByDistributorIdAndVoidedOrderByPaymentDateDesc(
                        user.getDistributorId(), false, pageable);
            }
            case CUSTOMER -> {
                if (user.getCustomerId() == null) {
                    throw new BusinessRuleException("El usuario no tiene cliente asociado");
                }
                yield payments.findByCustomerIdAndVoidedOrderByPaymentDateDesc(
                        user.getCustomerId(), false, pageable);
            }
            default -> throw new AccessDeniedException("Rol sin acceso a cobros");
        };

        return withCustomerNames(found);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentSummary> listAdmin(String query, boolean voided, int page, int size) {
        PageRequest pageable = PageSupport.pageable(page, size);
        String term = StringUtils.hasText(query) ? query.trim() : "";
        return withCustomerNames(payments.searchAdmin(term, voided, pageable));
    }

    @Override
    @Transactional
    public PaymentSummary create(PaymentCreateRequest request) {
        if (request.customerId() == null) {
            throw new BadRequestException("El cobro necesita un cliente");
        }
        BigDecimal amount = requirePositiveAmount(request.amountBs());
        String method = requireMethod(request.method());

        CustomerEntity customer = customers.findById(request.customerId())
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));
        validateOrder(request.orderId(), customer.getId());

        PaymentEntity payment = payments.save(PaymentEntity.register(
                customer.getId(),
                request.orderId(),
                amount,
                method,
                normalizeOptional(request.reference()),
                request.paymentDate() == null ? Instant.now() : request.paymentDate()));

        recalculateBalance(customer);
        return toSummary(payment, customer);
    }

    @Override
    @Transactional
    public PaymentSummary update(Long id, PaymentUpdateRequest request) {
        PaymentEntity payment = payments.findById(id)
                .orElseThrow(() -> new NotFoundException("Pago no encontrado"));
        if (payment.isVoided()) {
            throw new BusinessRuleException("Un pago anulado no puede modificarse ni revertirse");
        }

        if (Boolean.TRUE.equals(request.voided())) {
            payment.voidIt();
            payments.save(payment);
            CustomerEntity customer = requireCustomer(payment.getCustomerId());
            recalculateBalance(customer);
            return toSummary(payment, customer);
        }

        BigDecimal amount = requirePositiveAmount(request.amountBs());
        String method = requireMethod(request.method());
        validateOrder(request.orderId(), payment.getCustomerId());

        payment.update(
                request.orderId(),
                amount,
                method,
                normalizeOptional(request.reference()),
                request.paymentDate() == null ? payment.getPaymentDate() : request.paymentDate());
        payments.save(payment);

        CustomerEntity customer = requireCustomer(payment.getCustomerId());
        recalculateBalance(customer);
        return toSummary(payment, customer);
    }

    /** saldo = deuda confirmada (SALE/CREDIT) - pagos vigentes. Persistido. */
    private void recalculateBalance(CustomerEntity customer) {
        BigDecimal debt = orderLines.sumConfirmedDebtByCustomer(customer.getId());
        BigDecimal paid = payments.sumActiveByCustomer(customer.getId());
        customer.recalculateBalance(zeroIfNull(debt).subtract(zeroIfNull(paid)));
        customers.save(customer);
    }

    private Page<PaymentSummary> withCustomerNames(Page<PaymentEntity> found) {
        List<Long> customerIds = found.getContent().stream()
                .map(PaymentEntity::getCustomerId)
                .distinct()
                .toList();
        Map<Long, CustomerEntity> byId = customerIds.isEmpty()
                ? Map.of()
                : customers.findAllById(customerIds).stream()
                        .collect(Collectors.toMap(CustomerEntity::getId, Function.identity()));
        return found.map(payment -> toSummary(payment, byId.get(payment.getCustomerId())));
    }

    private void validateOrder(Long orderId, Long customerId) {
        if (orderId == null) {
            return;
        }
        OrderEntity order = orders.findById(orderId)
                .orElseThrow(() -> new BusinessRuleException("El pedido indicado no existe"));
        if (!customerId.equals(order.getCustomerId())) {
            throw new BusinessRuleException("El pedido no pertenece a ese cliente");
        }
    }

    private CustomerEntity requireCustomer(Long customerId) {
        return customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));
    }

    private static PaymentSummary toSummary(PaymentEntity payment, CustomerEntity customer) {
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

    private static BigDecimal requirePositiveAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("El monto del cobro debe ser mayor a cero");
        }
        return amount;
    }

    private static String requireMethod(String method) {
        if (!StringUtils.hasText(method)) {
            throw new BadRequestException("El metodo de pago es obligatorio");
        }
        String normalized = method.trim().toUpperCase(Locale.ROOT);
        if (!METHODS.contains(normalized)) {
            throw new BadRequestException("Metodo de pago invalido: " + method);
        }
        return normalized;
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
