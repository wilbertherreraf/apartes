package com.importadora.repuestos.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.config.SecurityConfig;
import com.importadora.repuestos.dto.UserResponse;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.service.UserService;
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

/** Contrato HTTP de usuarios: 400, 403, 409 y 422. */
@WebMvcTest(AdminUserController.class)
@Import({SecurityConfig.class, CurrentUser.class})
class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void shortPasswordReturns400() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson("corta", "ADMIN", null, null)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        when(userService.create(any()))
                .thenThrow(new ConflictException("Ya existe un usuario con ese email"));

        mockMvc.perform(post("/api/admin/users")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson("Cambiar123!", "ADMIN", null, null)))
                .andExpect(status().isConflict());
    }

    @Test
    void customerWithoutCustomerIdReturns422() throws Exception {
        when(userService.create(any()))
                .thenThrow(new BusinessRuleException("role CUSTOMER exige customerId"));

        mockMvc.perform(post("/api/admin/users")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson("Cambiar123!", "CUSTOMER", null, null)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void selfDeactivationReturns422() throws Exception {
        when(userService.update(any(), any(), any()))
                .thenThrow(new BusinessRuleException("Un ADMIN no puede desactivarse a si mismo"));

        mockMvc.perform(put("/api/admin/users/1")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@importadora.local\",\"role\":\"ADMIN\",\"active\":false}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void approvalRoleCannotManageUsers() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .with(approver())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson("Cambiar123!", "ADMIN", null, null)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesUser() throws Exception {
        when(userService.create(any())).thenReturn(
                new UserResponse(5L, "nuevo@importadora.local", "ADMIN", true, null, null));

        mockMvc.perform(post("/api/admin/users")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson("Cambiar123!", "ADMIN", null, null)))
                .andExpect(status().isCreated());
    }

    private static String userJson(
            String password, String role, Long customerId, Long distributorId) {
        return "{\"email\":\"nuevo@importadora.local\","
                + "\"role\":\"" + role + "\","
                + "\"active\":true,"
                + "\"password\":\"" + password + "\","
                + "\"customerId\":" + customerId + ","
                + "\"distributorId\":" + distributorId + "}";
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
