package com.importadora.repuestos.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.config.SecurityConfig;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Contrato HTTP de cobros: 400, 403, 404, 405 y 422. */
@WebMvcTest(AdminPaymentController.class)
@Import({SecurityConfig.class, CurrentUser.class})
class AdminPaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void deleteIsNotAllowed() throws Exception {
        mockMvc.perform(delete("/api/admin/payments/1").with(admin()))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void voidedPaymentCannotBeModified() throws Exception {
        when(paymentService.update(any(), any()))
                .thenThrow(new BusinessRuleException("Un pago anulado no puede modificarse"));

        mockMvc.perform(put("/api/admin/payments/3")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"voided\":true}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void invalidAmountReturns400() throws Exception {
        mockMvc.perform(post("/api/admin/payments")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"amountBs\":0,\"method\":\"QR\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingCustomerReturns404() throws Exception {
        when(paymentService.create(any()))
                .thenThrow(new NotFoundException("Cliente no encontrado"));

        mockMvc.perform(post("/api/admin/payments")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":99,\"amountBs\":10,\"method\":\"QR\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void approverCannotCreatePayment() throws Exception {
        mockMvc.perform(post("/api/admin/payments")
                        .with(approver())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"amountBs\":10,\"method\":\"QR\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesPayment() throws Exception {
        when(paymentService.create(any())).thenReturn(new PaymentSummary(
                7L, 1L, "Tienda Demo", null, new BigDecimal("10.00"),
                "QR", null, Instant.parse("2026-12-03T10:00:00Z"), false));

        mockMvc.perform(post("/api/admin/payments")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"amountBs\":10,\"method\":\"QR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.voided").value(false));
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
