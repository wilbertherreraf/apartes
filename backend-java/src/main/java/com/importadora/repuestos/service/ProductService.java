package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.ProductSummary;
import org.springframework.data.domain.Page;

public interface ProductService {

    Page<ProductSummary> search(String query, int page, int size);
}
