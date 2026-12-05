package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.SampleCreateRequest;
import com.importadora.repuestos.dto.SampleSummary;
import com.importadora.repuestos.service.SampleService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Muestras en consignacion: entregar, vender o devolver. Solo ADMIN. */
@RestController
@RequestMapping("/api/samples")
@PreAuthorize("hasRole('ADMIN')")
public class SampleController {

    private final SampleService sampleService;

    public SampleController(SampleService sampleService) {
        this.sampleService = sampleService;
    }

    @GetMapping
    public Page<SampleSummary> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return sampleService.list(customerId, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SampleSummary create(@RequestBody SampleCreateRequest request) {
        return sampleService.create(request);
    }

    @PostMapping("/{id}/sell")
    public SampleSummary sell(@PathVariable Long id) {
        return sampleService.sell(id);
    }

    @PostMapping("/{id}/return")
    public SampleSummary giveBack(@PathVariable Long id) {
        return sampleService.giveBack(id);
    }
}
