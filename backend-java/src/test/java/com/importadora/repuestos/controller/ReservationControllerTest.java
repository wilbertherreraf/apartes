package com.importadora.repuestos.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.config.SecurityConfig;
import com.importadora.repuestos.dto.ReservationSummary;
import com.importadora.repuestos.service.ReservationService;
import com.importadora.repuestos.service.SettingService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Contrato HTTP de reservas y settings: 403, 200 y el valor vigente. */
@WebMvcTest({ReservationController.class, AdminSettingController.class})
@Import({SecurityConfig.class, CurrentUser.class})
class ReservationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationService reservationService;

    @MockitoBean
    private SettingService settingService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void approverCannotListReservations() throws Exception {
        mockMvc.perform(get("/api/reservations").with(approver()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminListsReservations() throws Exception {
        when(reservationService.list(any(), any(), eq(0), eq(20)))
                .thenReturn(new PageImpl<>(List.of(new ReservationSummary(
                        1L, 10L, "Tienda Sur", 7L, "IMP-7", "Filtro", 2,
                        "PENDING", "EXPIRED",
                        Instant.parse("2026-12-04T10:00:00Z"),
                        Instant.parse("2026-12-01T10:00:00Z")))));

        mockMvc.perform(get("/api/reservations").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].effectiveStatus").value("EXPIRED"))
                .andExpect(jsonPath("$.content[0].customerName").value("Tienda Sur"));
    }

    @Test
    void adminGetsSettings() throws Exception {
        when(settingService.reservationTtlHours()).thenReturn(72);

        mockMvc.perform(get("/api/admin/settings").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationTtlHours").value(72));
    }

    @Test
    void adminUpdatesReservationTtl() throws Exception {
        when(settingService.updateReservationTtlHours(24)).thenReturn(24);

        mockMvc.perform(put("/api/admin/settings/reservation-ttl-hours")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hours\":24}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationTtlHours").value(24));
    }

    private static RequestPostProcessor admin() {
        return jwt()
                .jwt(token -> token.claim("role", "ADMIN").claim("uid", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static RequestPostProcessor approver() {
        return jwt()
                .jwt(token -> token.claim("role", "APPROVER").claim("uid", 3L))
                .authorities(new SimpleGrantedAuthority("ROLE_APPROVER"));
    }
}
