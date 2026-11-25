package uz.kidstoon.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.storage.service.StorageService;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresRlsEnforcementIT {

    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        postgres.start();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockBean
    private ConnectionFactory rabbitConnectionFactory;

    @MockBean
    private StorageService storageService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private VideoJobRepository videoJobRepository;

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("RLS: kidstoon_app non-superuser role and TenantRlsDataSource enforce strict per-tenant isolation")
    void postgresRlsEnforcesTenantIsolationEvenUnderRawJdbcOrFindById() throws Exception {
        Tenant tenantA = tenantRepository.save(Tenant.builder()
                .name("RLS Studio A " + UUID.randomUUID().toString().substring(0, 6))
                .planId("studio")
                .status(TenantStatus.ACTIVE)
                .build());
        Tenant tenantB = tenantRepository.save(Tenant.builder()
                .name("RLS Studio B " + UUID.randomUUID().toString().substring(0, 6))
                .planId("studio")
                .status(TenantStatus.ACTIVE)
                .build());

        VideoJob jobA = videoJobRepository.save(VideoJob.builder()
                .tenant(tenantA)
                .topic("RLS Bunny A")
                .durationSec(60)
                .status(JobStatus.PENDING)
                .build());
        VideoJob jobB = videoJobRepository.save(VideoJob.builder()
                .tenant(tenantB)
                .topic("RLS Bear B")
                .durationSec(60)
                .status(JobStatus.PENDING)
                .build());

        // 1. Raw JDBC as non-superuser NOBYPASSRLS role 'kidstoon_app'
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.execute("SET LOCAL ROLE kidstoon_app");
                st.execute("SELECT set_config('app.current_tenant_id', '" + tenantA.getId() + "', true)");
                try (ResultSet rs = st.executeQuery("SELECT count(*) FROM video_job WHERE id = '" + jobB.getId() + "'")) {
                    rs.next();
                    assertThat(rs.getLong(1)).isZero();
                }
                try (ResultSet rs = st.executeQuery("SELECT count(*) FROM video_job WHERE id = '" + jobA.getId() + "'")) {
                    rs.next();
                    assertThat(rs.getLong(1)).isEqualTo(1L);
                }
            }
            conn.rollback();
        }

        // 2. Transactional repository call via TenantRlsDataSourceConfig (even unscoped findById cannot cross tenants!)
        TenantContextHolder.setContext(TenantContext.of(tenantB.getId(), UUID.randomUUID(), TenantRole.OWNER));
        Boolean visibleUnderTenantB = transactionTemplate.execute(status ->
                videoJobRepository.findById(jobA.getId()).isPresent()
        );
        assertThat(visibleUnderTenantB).isFalse();

        // 3. Staff context without tenantId can inspect both under app.is_staff = 'true'
        TenantContextHolder.setContext(TenantContext.builder().isStaff(true).build());
        Boolean visibleUnderStaff = transactionTemplate.execute(status ->
                videoJobRepository.findById(jobA.getId()).isPresent()
        );
        assertThat(visibleUnderStaff).isTrue();
    }
}
