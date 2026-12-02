package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.CustomerSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.service.CustomerService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Solo clientes activos: la lista alimenta el selector de cobros y muestras. */
@Service
public class CustomerServiceImpl implements CustomerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CustomerRepository customers;

    public CustomerServiceImpl(CustomerRepository customers) {
        this.customers = customers;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerSummary> search(String query, int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));

        Page<CustomerEntity> found = StringUtils.hasText(query)
                ? customers.findByNameContainingIgnoreCaseAndActiveTrueOrderByNameAsc(
                        query.trim(), pageable)
                : customers.findByActiveTrueOrderByNameAsc(pageable);

        return found.map(customer -> new CustomerSummary(
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getInformativeCreditLimit(),
                customer.getCurrentBalance()));
    }
}
