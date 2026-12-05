package com.importadora.repuestos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.config.SecurityConfig;
import com.importadora.repuestos.dto.ReceivablesReport;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.service.ReportService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(AdminReportController.class)
@Import({SecurityConfig.class, CurrentUser.class})
class AdminReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReportService reportService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void approverCannotSeeReports() throws Exception {
        mockMvc.perform(get("/api/admin/reports/summary").with(approver()))
                .andExpect(status().isForbidden());
    }

    @Test
    void csvSalesHasAttachmentAndBom() throws Exception {
        when(reportService.sales(any(), any(), any(), any(), any(), any()))
                .thenReturn(emptyReport());

        mockMvc.perform(get("/api/admin/reports/sales")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-04")
                        .param("format", "csv")
                        .with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("attachment")))
                .andExpect(header().string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("ventas-2026-12-01-2026-12-04.csv")))
                .andExpect(result -> assertThat(
                                result.getResponse().getContentAsByteArray())
                        .startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF));
    }

    @Test
    void csvReceivablesHasSemicolonHeader() throws Exception {
        when(reportService.receivables(null, null)).thenReturn(emptyReceivables());

        mockMvc.perform(get("/api/admin/reports/receivables")
                        .param("format", "csv")
                        .with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(result -> assertThat(
                                result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                        .contains("Cliente;Telefono;Zona;Saldo Bs"));
    }

    @Test
    void invalidFormatReturns422() throws Exception {
        mockMvc.perform(get("/api/admin/reports/stock")
                        .param("format", "xml")
                        .with(admin()))
                .andExpect(status().isUnprocessableEntity());
    }

    private static SalesReport emptyReport() {
        return new SalesReport(
                new SalesReport.SalesTotals(
                        BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private static ReceivablesReport emptyReceivables() {
        return new ReceivablesReport(
                new ReceivablesReport.ReceivablesTotals(BigDecimal.ZERO, 0),
                List.of());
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
