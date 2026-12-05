package com.importadora.repuestos.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.config.SecurityConfig;
import com.importadora.repuestos.dto.CustomerResponse;
import com.importadora.repuestos.dto.CustomerSummaryDetail;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.service.CustomerService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Contrato HTTP del ABM de clientes: 400, 403, 404, 409 y filtrado por rol. */
@WebMvcTest(AdminCustomerController.class)
@Import({SecurityConfig.class, CurrentUser.class})
class AdminCustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerService customerService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void approverListOmitsBalanceAndPinKeys() throws Exception {
        Page<CustomerResponse> page = new PageImpl<>(
                List.of(new CustomerResponse(
                        1L, "Tienda Demo", null, "+59170000000", "1234567", null, null, true)),
                PageRequest.of(0, 20), 1);
        when(customerService.list(any(), any(), any(), anyInt(), anyInt())).thenReturn(page);

        mockMvc.perform(get("/api/admin/customers").with(approver()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].ownerName").value("Tienda Demo"))
                .andExpect(jsonPath("$.content[0].informativeCreditLimit").doesNotExist())
                .andExpect(jsonPath("$.content[0].currentBalance").doesNotExist())
                .andExpect(jsonPath("$.content[0].pin").doesNotExist())
                .andExpect(jsonPath("$.content[0].pinHash").doesNotExist());
    }

    @Test
    void approverCannotCreateCustomer() throws Exception {
        mockMvc.perform(post("/api/admin/customers")
                        .with(approver())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"Tienda Demo\",\"carnet\":\"1234567\",\"informativeCreditLimit\":0,\"pin\":\"1234\",\"active\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotListAdminCustomers() throws Exception {
        mockMvc.perform(get("/api/admin/customers").with(customer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidPhoneReturns400() throws Exception {
        mockMvc.perform(post("/api/admin/customers")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"Tienda Demo\",\"phone\":\"123\",\"pin\":\"1234\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidCarnetReturns400() throws Exception {
        mockMvc.perform(post("/api/admin/customers")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"Tienda Demo\",\"carnet\":\"ABC\",\"pin\":\"1234\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidPinReturns400() throws Exception {
        mockMvc.perform(post("/api/admin/customers")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"Tienda Demo\",\"pin\":\"12\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void negativeCreditLimitReturns400() throws Exception {
        mockMvc.perform(post("/api/admin/customers")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"Tienda Demo\",\"informativeCreditLimit\":-1,\"pin\":\"1234\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateCarnetReturns409() throws Exception {
        when(customerService.create(any()))
                .thenThrow(new ConflictException("Ya existe un cliente con ese carnet"));

        mockMvc.perform(post("/api/admin/customers")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerJson("Tienda Demo", "1234567")))
                .andExpect(status().isConflict());
    }

    @Test
    void missingCustomerReturns404() throws Exception {
        when(customerService.get("ADMIN", 99L))
                .thenThrow(new NotFoundException("Cliente no encontrado"));

        mockMvc.perform(get("/api/admin/customers/99").with(admin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void approverCannotSeeCustomerSummary() throws Exception {
        mockMvc.perform(get("/api/admin/customers/1/summary").with(approver()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminGetsCustomerSummary() throws Exception {
        when(customerService.summary(1L)).thenReturn(new CustomerSummaryDetail(
                new CustomerResponse(
                        1L, "Tienda Demo", null, null, "1234567",
                        new BigDecimal("500.00"), new BigDecimal("150.00"), true),
                new BigDecimal("150.00"),
                new BigDecimal("500.00"),
                new BigDecimal("30.00"),
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                0));

        mockMvc.perform(get("/api/admin/customers/1/summary").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceBs").value(150.00))
                .andExpect(jsonPath("$.creditUsagePct").value(30.00))
                .andExpect(jsonPath("$.customer.ownerName").value("Tienda Demo"));
    }

    @Test
    void adminCreatesCustomer() throws Exception {
        when(customerService.create(any())).thenReturn(new CustomerResponse(
                7L, "Tienda Demo", null, null, "1234567", BigDecimal.ZERO,
                BigDecimal.ZERO, true));

        mockMvc.perform(post("/api/admin/customers")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerJson("Tienda Demo", "1234567")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.carnet").value("1234567"));
    }

    @Test
    void sizeOver100Returns400() throws Exception {
        when(customerService.list(eq("ADMIN"), any(), any(), eq(0), eq(101)))
                .thenThrow(new com.importadora.repuestos.exception.BadRequestException(
                        "size debe estar entre 1 y 100"));

        mockMvc.perform(get("/api/admin/customers?size=101").with(admin()))
                .andExpect(status().isBadRequest());
    }

    private static String customerJson(String ownerName, String carnet) {
        return "{\"ownerName\":\"" + ownerName + "\","
                + "\"carnet\":\"" + carnet + "\","
                + "\"informativeCreditLimit\":0,"
                + "\"pin\":\"1234\","
                + "\"active\":true}";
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

    private static RequestPostProcessor customer() {
        return jwt()
                .jwt(token -> token.claim("role", "CUSTOMER").claim("uid", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }
}
