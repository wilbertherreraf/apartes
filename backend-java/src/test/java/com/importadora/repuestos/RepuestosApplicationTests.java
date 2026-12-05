package com.importadora.repuestos;

import com.importadora.repuestos.repository.AppSettingRepository;
import com.importadora.repuestos.repository.CreditRequestRepository;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.CustodyLogRepository;
import com.importadora.repuestos.repository.ExternalSupplierRepository;
import com.importadora.repuestos.repository.ImportDocumentRepository;
import com.importadora.repuestos.repository.ImportProfileRepository;
import com.importadora.repuestos.repository.InventoryMovementRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.OrderLineRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.PaymentRepository;
import com.importadora.repuestos.repository.PriceHistoryRepository;
import com.importadora.repuestos.repository.RefreshTokenRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import com.importadora.repuestos.repository.SampleRepository;
import com.importadora.repuestos.repository.StagingProductRepository;
import com.importadora.repuestos.repository.StockRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import com.importadora.repuestos.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Smoke test: el contexto arranca sin PostgreSQL.
 * Sin DataSource no existen los repositorios Spring Data, y los services los
 * inyectan por constructor: por eso se mockean aqui.
 * Si un test necesita JPA/DB real, usar Testcontainers en lugar de habilitar
 * el datasource en esta clase.
 */
@SpringBootTest(properties = {
    "spring.autoconfigure.exclude="
        + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration"
})
class RepuestosApplicationTests {

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository;

    @MockitoBean
    private ImportDocumentRepository importDocumentRepository;

    @MockitoBean
    private ImportProfileRepository importProfileRepository;

    @MockitoBean
    private StagingProductRepository stagingProductRepository;

    @MockitoBean
    private MasterProductRepository masterProductRepository;

    @MockitoBean
    private SupplierReferenceRepository supplierReferenceRepository;

    @MockitoBean
    private PriceHistoryRepository priceHistoryRepository;

    @MockitoBean
    private ExternalSupplierRepository externalSupplierRepository;

    @MockitoBean
    private OrderRepository orderRepository;

    @MockitoBean
    private OrderLineRepository orderLineRepository;

    @MockitoBean
    private CreditRequestRepository creditRequestRepository;

    @MockitoBean
    private CustomerRepository customerRepository;

    @MockitoBean
    private PaymentRepository paymentRepository;

    @MockitoBean
    private SampleRepository sampleRepository;

    @MockitoBean
    private RegionalDistributorRepository regionalDistributorRepository;

    @MockitoBean
    private CustodyLogRepository custodyLogRepository;

    @MockitoBean
    private StockRepository stockRepository;

    @MockitoBean
    private InventoryMovementRepository inventoryMovementRepository;

    @MockitoBean
    private ReservationRepository reservationRepository;

    @MockitoBean
    private AppSettingRepository appSettingRepository;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
    }
}
