package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.MovementSummary;
import com.importadora.repuestos.dto.StockAdjustmentRequest;
import com.importadora.repuestos.dto.StockSummary;
import com.importadora.repuestos.service.StockService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Stock por ubicacion, ajustes atomicos y bitacora de movimientos (spec 4.3-4.5). */
@RestController
@RequestMapping("/api/stock")
public class StockController {

    private final StockService stockService;
    private final CurrentUser currentUser;

    public StockController(StockService stockService, CurrentUser currentUser) {
        this.stockService = stockService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Page<StockSummary> list(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String locationType,
            @RequestParam(required = false) Long distributorId,
            @RequestParam(defaultValue = "false") Boolean lowStock,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return stockService.list(q, locationType, distributorId, lowStock, page, size);
    }

    /** El DISTRIBUTOR ve solo su ubicacion y sin costos ni precios. */
    @GetMapping("/me")
    @PreAuthorize("hasRole('DISTRIBUTOR')")
    public Page<StockSummary> mine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return stockService.listForDistributor(currentUser.id(), page, size);
    }

    @GetMapping("/movements")
    @PreAuthorize("hasRole('ADMIN')")
    public Page<MovementSummary> movements(
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return stockService.movements(productId, page, size);
    }

    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public StockSummary adjust(@RequestBody StockAdjustmentRequest request) {
        return stockService.adjust(request);
    }
}
