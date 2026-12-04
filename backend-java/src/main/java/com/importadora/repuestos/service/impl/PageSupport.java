package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;

/** Paginacion del ABM: `page >= 0` y `size` entre 1 y 100 (spec 4.1). */
final class PageSupport {

    static final int MAX_PAGE_SIZE = 100;

    private PageSupport() {
    }

    static PageRequest pageable(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page debe ser >= 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("size debe estar entre 1 y " + MAX_PAGE_SIZE);
        }
        return PageRequest.of(page, size);
    }

    /** `active`/`voided=false` por defecto; el ADMIN puede pedir el otro valor. */
    static boolean filterDefault(Boolean requested) {
        return requested == null || requested;
    }
}
