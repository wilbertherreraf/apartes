package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.DistributorSummary;
import java.util.List;

public interface DistributorService {

    /** Activos, ordenados por nombre (selector de asignacion). */
    List<DistributorSummary> listActive();
}
