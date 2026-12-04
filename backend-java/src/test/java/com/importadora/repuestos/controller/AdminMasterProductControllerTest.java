package com.importadora.repuestos.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.config.SecurityConfig;
import com.importadora.repuestos.dto.MasterProductAdminResponse;
import com.importadora.repuestos.dto.MasterProductResponse;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.service.ProductService;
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

/** Contrato HTTP de productos maestros y ausencia real de precios para APPROVER. */
@WebMvcTest(AdminMasterProductController.class)
@Import({SecurityConfig.class, CurrentUser.class})
class AdminMasterProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void approverGetsJsonWithoutPriceKeys() throws Exception {
        Page<MasterProductResponse> page = new PageImpl<>(
                List.of(new MasterProductResponse(
                        1L, "IMP-1", "Filtro", "Mann", "Toyota", "90915", true)),
                PageRequest.of(0, 20), 1);
        doReturn(page)
                .when(productService).listForRole(any(), any(), any(), anyInt(), anyInt());

        mockMvc.perform(get("/api/admin/master-products").with(approver()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].internalCode").value("IMP-1"))
                .andExpect(jsonPath("$.content[0].costOriginalUsd").doesNotExist())
                .andExpect(jsonPath("$.content[0].tasaCambioUsdBs").doesNotExist())
                .andExpect(jsonPath("$.content[0].salePriceBs").doesNotExist());
    }

    @Test
    void adminGetsPriceKeys() throws Exception {
        Page<MasterProductAdminResponse> page = new PageImpl<>(
                List.of(new MasterProductAdminResponse(
                        1L, "IMP-1", "Filtro", "Mann", "Toyota", "90915", true,
                        new BigDecimal("10.00"), new BigDecimal("6.96"),
                        new BigDecimal("12.00"))),
                PageRequest.of(0, 20), 1);
        doReturn(page)
                .when(productService).listForRole(any(), any(), any(), anyInt(), anyInt());

        mockMvc.perform(get("/api/admin/master-products").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].salePriceBs").value(12.00))
                .andExpect(jsonPath("$.content[0].tasaCambioUsdBs").value(6.96));
    }

    @Test
    void approverCannotCreateProduct() throws Exception {
        mockMvc.perform(post("/api/admin/master-products")
                        .with(approver())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"internalCode\":\"IMP-9\",\"description\":\"Filtro\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateInternalCodeReturns409() throws Exception {
        when(productService.create(any()))
                .thenThrow(new ConflictException("Ya existe un producto con ese internalCode"));

        mockMvc.perform(post("/api/admin/master-products")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"internalCode\":\"IMP-1\",\"description\":\"Filtro\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void changingInternalCodeReturns422() throws Exception {
        when(productService.update(any(), any()))
                .thenThrow(new BusinessRuleException("internalCode es inmutable"));

        mockMvc.perform(put("/api/admin/master-products/1")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"internalCode\":\"IMP-2\",\"description\":\"Filtro\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void sizeOver100Returns400() throws Exception {
        when(productService.listForRole(eq("ADMIN"), any(), any(), eq(0), eq(101)))
                .thenThrow(new BadRequestException("size debe estar entre 1 y 100"));

        mockMvc.perform(get("/api/admin/master-products?size=101").with(admin()))
                .andExpect(status().isBadRequest());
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

