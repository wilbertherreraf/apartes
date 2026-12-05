package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.SampleCreateRequest;
import com.importadora.repuestos.dto.SampleSummary;
import org.springframework.data.domain.Page;

public interface SampleService {

    Page<SampleSummary> list(Long customerId, int page, int size);

    SampleSummary create(SampleCreateRequest request);

    SampleSummary sell(Long id);

    SampleSummary giveBack(Long id);
}
