package com.importadora.repuestos.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.config.SecurityConfig;
import com.importadora.repuestos.dto.StockSummary;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.service.StockService;
import java.math.BigDecimal;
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

/** Contrato HTTP de stock: 400, 403 y 201. */
@WebMvcTest(StockController.class)
@Import({SecurityConfig.class, CurrentUser.class})
class StockControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StockService stockService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void distributorCannotAdjustStock() throws Exception {
        mockMvc.perform(post("/api/stock/adjustments")
                        .with(distributor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":1,\"locationType\":\"MAIN_STORE\",\"quantityDelta\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotListStock() throws Exception {
        mockMvc.perform(get("/api/stock").with(customer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminAdjustsStock() throws Exception {
        when(stockService.adjust(any())).thenReturn(new StockSummary(
                1L, 2L, "IMP-1", "Filtro", "Mann", "MAIN_STORE", null, null,
                10, 0, 10, 5, false, 3, new BigDecimal("8.00"), new BigDecimal("12.00")));

        mockMvc.perform(post("/api/stock/adjustments")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":2,\"locationType\":\"MAIN_STORE\",\"quantityDelta\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantity").value(10))
                .andExpect(jsonPath("$.lowStock").value(false));
    }

    @Test
    void badRequestFromServiceMapsTo400() throws Exception {
        when(stockService.adjust(any()))
                .thenThrow(new BadRequestException("locationType invalido"));

        mockMvc.perform(post("/api/stock/adjustments")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":1,\"locationType\":\"BODEGA\",\"quantityDelta\":5}"))
                .andExpect(status().isBadRequest());
    }

    private static RequestPostProcessor admin() {
        return jwt()
                .jwt(token -> token.claim("role", "ADMIN").claim("uid", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static RequestPostProcessor distributor() {
        return jwt()
                .jwt(token -> token.claim("role", "DISTRIBUTOR").claim("uid", 5L))
                .authorities(new SimpleGrantedAuthority("ROLE_DISTRIBUTOR"));
    }

    private static RequestPostProcessor customer() {
        return jwt()
                .jwt(token -> token.claim("role", "CUSTOMER").claim("uid", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }
}
