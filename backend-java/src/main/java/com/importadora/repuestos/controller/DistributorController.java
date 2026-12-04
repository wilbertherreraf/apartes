package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.DistributorSummary;
import com.importadora.repuestos.service.DistributorService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Distribuidores activos: ADMIN asigna pedidos; DISTRIBUTOR consulta los suyos. */
@RestController
@RequestMapping("/api/distributors")
@PreAuthorize("hasAnyRole('ADMIN','DISTRIBUTOR')")
public class DistributorController {

    private final DistributorService distributorService;

    public DistributorController(DistributorService distributorService) {
        this.distributorService = distributorService;
    }

    @GetMapping
    public List<DistributorSummary> list() {
        return distributorService.listActive();
    }
}
