package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.ProductSummary;
import com.importadora.repuestos.service.ProductService;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Catalogo de venta: ADMIN y CUSTOMER (movil necesita el precio vigente). */
@RestController
@RequestMapping("/api/products")
@PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public Page<ProductSummary> search(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return productService.search(q, page, size);
    }
}
