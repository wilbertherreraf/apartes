package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.SampleCreateRequest;
import com.importadora.repuestos.dto.SampleSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.SampleEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.SampleRepository;
import com.importadora.repuestos.service.SampleService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Muestras en consignacion: se entregan, y despues se venden o se devuelven. */
@Service
public class SampleServiceImpl implements SampleService {

    private static final int MAX_PAGE_SIZE = 100;

    private final SampleRepository samples;
    private final CustomerRepository customers;
    private final MasterProductRepository products;
    private final SampleSummaryAssembler summaries;

    public SampleServiceImpl(
            SampleRepository samples,
            CustomerRepository customers,
            MasterProductRepository products,
            SampleSummaryAssembler summaries) {
        this.samples = samples;
        this.customers = customers;
        this.products = products;
        this.summaries = summaries;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SampleSummary> list(Long customerId, int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        Page<SampleEntity> found = customerId == null
                ? samples.findAllByOrderByCreatedAtDesc(pageable)
                : samples.findByCustomerIdOrderByCreatedAtDesc(customerId, pageable);
        return summaries.toSummaries(found);
    }

    @Override
    @Transactional
    public SampleSummary create(SampleCreateRequest request) {
        if (request == null || request.customerId() == null) {
            throw new BusinessRuleException("La muestra necesita un cliente");
        }
        if (request.productId() == null) {
            throw new BusinessRuleException("La muestra necesita un producto");
        }
        if (request.quantity() == null || request.quantity() <= 0) {
            throw new BusinessRuleException("La cantidad de la muestra debe ser mayor a cero");
        }

        CustomerEntity customer = customers.findById(request.customerId())
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));
        MasterProductEntity product = products.findById(request.productId())
                .orElseThrow(() -> new NotFoundException("Producto no encontrado"));

        SampleEntity sample = samples.save(SampleEntity.consignment(
                customer.getId(), product.getId(), request.quantity()));
        return toSummary(sample, customer, product);
    }

    @Override
    @Transactional
    public SampleSummary sell(Long id) {
        SampleEntity sample = requireConsignment(id);
        sample.sell();
        samples.save(sample);
        return toSummary(sample);
    }

    @Override
    @Transactional
    public SampleSummary giveBack(Long id) {
        SampleEntity sample = requireConsignment(id);
        sample.giveBack();
        samples.save(sample);
        return toSummary(sample);
    }

    private SampleEntity requireConsignment(Long id) {
        SampleEntity sample = samples.findById(id)
                .orElseThrow(() -> new NotFoundException("Muestra no encontrada"));
        if (!sample.isConsignment()) {
            throw new BusinessRuleException("La muestra ya fue vendida o devuelta");
        }
        return sample;
    }

    private SampleSummary toSummary(SampleEntity sample) {
        CustomerEntity customer = customers.findById(sample.getCustomerId()).orElse(null);
        MasterProductEntity product = products.findById(sample.getProductId()).orElse(null);
        return summaries.toSummary(sample, customer, product);
    }

    private static SampleSummary toSummary(
            SampleEntity sample,
            CustomerEntity customer,
            MasterProductEntity product) {
        return SampleSummaryAssembler.toSummary(sample, customer, product);
    }
}
