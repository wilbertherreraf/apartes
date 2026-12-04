package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.RegionalDistributorRequest;
import com.importadora.repuestos.dto.RegionalDistributorResponse;
import org.springframework.data.domain.Page;

public interface RegionalDistributorService {

    Page<RegionalDistributorResponse> search(String role, Boolean active, String query, int page, int size);

    RegionalDistributorResponse create(RegionalDistributorRequest request);

    RegionalDistributorResponse update(Long id, RegionalDistributorRequest request);
}
