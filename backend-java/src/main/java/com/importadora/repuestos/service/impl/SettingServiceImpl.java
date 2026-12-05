package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.entity.AppSettingEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.AppSettingRepository;
import com.importadora.repuestos.service.SettingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settings del panel. Solo `reservation_ttl_hours` en este alcance; el valor se
 * guarda como texto y se valida 1-720 (spec 4.4).
 */
@Service
public class SettingServiceImpl implements SettingService {

    static final String RESERVATION_TTL_KEY = "reservation_ttl_hours";
    static final int DEFAULT_TTL_HOURS = 72;
    private static final int MIN_HOURS = 1;
    private static final int MAX_HOURS = 720;

    private final AppSettingRepository settings;

    public SettingServiceImpl(AppSettingRepository settings) {
        this.settings = settings;
    }

    @Override
    public int reservationTtlHours() {
        return settings.findById(RESERVATION_TTL_KEY)
                .map(AppSettingEntity::getValue)
                .map(SettingServiceImpl::parseOrDefault)
                .orElse(DEFAULT_TTL_HOURS);
    }

    @Override
    @Transactional
    public int updateReservationTtlHours(int hours) {
        if (hours < MIN_HOURS || hours > MAX_HOURS) {
            throw new BusinessRuleException(
                    "reservationTtlHours debe estar entre " + MIN_HOURS + " y " + MAX_HOURS);
        }
        String value = String.valueOf(hours);
        AppSettingEntity setting = settings.findById(RESERVATION_TTL_KEY)
                .map(existing -> {
                    existing.changeValue(value);
                    return existing;
                })
                .orElseGet(() -> AppSettingEntity.of(RESERVATION_TTL_KEY, value));
        settings.save(setting);
        return hours;
    }

    /** Un valor corrupto no debe romper el flujo de pedidos: cae al default. */
    private static int parseOrDefault(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return DEFAULT_TTL_HOURS;
        }
    }
}
