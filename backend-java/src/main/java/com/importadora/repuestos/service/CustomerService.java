package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.CustomerSummary;
import org.springframework.data.domain.Page;

public interface CustomerService {

    Page<CustomerSummary> search(String query, int page, int size);
}
