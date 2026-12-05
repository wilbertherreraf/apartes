package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.entity.AppSettingEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.AppSettingRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Retencion de reservas: default 72, rango 1-720 y persistencia como texto. */
@ExtendWith(MockitoExtension.class)
class SettingServiceImplTest {

    private static final String KEY = SettingServiceImpl.RESERVATION_TTL_KEY;

    @Mock
    private AppSettingRepository settings;

    private SettingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SettingServiceImpl(settings);
    }

    @Test
    void defaultIs72WhenRowMissing() {
        when(settings.findById(KEY)).thenReturn(Optional.empty());

        assertThat(service.reservationTtlHours()).isEqualTo(72);
    }

    @Test
    void rejectsZeroAnd721() {
        assertThatThrownBy(() -> service.updateReservationTtlHours(0))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.updateReservationTtlHours(721))
                .isInstanceOf(BusinessRuleException.class);

        verifyNoInteractions(settings);
    }

    @Test
    void updatePersistsTextAndReturnsNewValue() {
        AppSettingEntity existing = AppSettingEntity.of(KEY, "72");
        when(settings.findById(KEY)).thenReturn(Optional.of(existing));
        when(settings.save(existing)).thenReturn(existing);

        int result = service.updateReservationTtlHours(24);

        assertThat(result).isEqualTo(24);
        assertThat(existing.getValue()).isEqualTo("24");
        verify(settings).save(existing);
    }

    @Test
    void updateCreatesTheRowWhenMissing() {
        when(settings.findById(KEY)).thenReturn(Optional.empty());
        when(settings.save(any(AppSettingEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.updateReservationTtlHours(48)).isEqualTo(48);
    }

    @Test
    void updateOnlyPersistsTheTtlSetting() {
        AppSettingEntity existing = AppSettingEntity.of(KEY, "72");
        when(settings.findById(KEY)).thenReturn(Optional.of(existing));

        service.updateReservationTtlHours(12);

        verify(settings).save(existing);
        verifyNoMoreInteractions(settings);
    }
}
