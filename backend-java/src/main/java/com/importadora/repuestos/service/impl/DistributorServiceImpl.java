package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.DistributorSummary;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.service.DistributorService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DistributorServiceImpl implements DistributorService {

    private final RegionalDistributorRepository distributors;

    public DistributorServiceImpl(RegionalDistributorRepository distributors) {
        this.distributors = distributors;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DistributorSummary> listActive() {
        return distributors.findByActiveTrueOrderByNameAsc().stream()
                .map(distributor -> new DistributorSummary(
                        distributor.getId(), distributor.getName(), distributor.getZone()))
                .toList();
    }
}
