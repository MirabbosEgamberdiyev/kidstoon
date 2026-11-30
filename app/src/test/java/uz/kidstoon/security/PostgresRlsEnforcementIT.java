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
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    private static final String[] V17_TABLES = {"audit_log", "playlist", "refresh_token", "takedown_request"};

    private Tenant newTenant(String label) {
        return tenantRepository.save(Tenant.builder()
                .name(label + " " + UUID.randomUUID().toString().substring(0, 6))
                .planId("studio")
                .status(TenantStatus.ACTIVE)
                .build());
    }

    private void seedV17Rows(Statement st, UUID tenantId, UUID userId) throws SQLException {
        // FK triggers are skipped so we can seed without building the whole youtube/user graph.
        st.execute("SET LOCAL session_replication_role = replica");
        st.execute("INSERT INTO audit_log (tenant_id, action, entity_type, entity_id) VALUES ('" + tenantId + "','TEST','T','1')");
        st.execute("INSERT INTO playlist (tenant_id, channel_id, youtube_playlist_id, title) VALUES ('" + tenantId + "','"
                + UUID.randomUUID() + "','pl-" + UUID.randomUUID() + "','P')");
        st.execute("INSERT INTO refresh_token (tenant_id, user_id, token_hash, jti, expires_at) VALUES ('" + tenantId + "','"
                + userId + "','" + UUID.randomUUID().toString().replace("-", "") + "','" + UUID.randomUUID()
                + "', now() + interval '1 day')");
        st.execute("INSERT INTO takedown_request (tenant_id, claimant_name, claimant_email, copyrighted_work_title, infringing_url, digital_signature) "
                + "VALUES ('" + tenantId + "','c','c@x.io','w','http://x','sig')");
        st.execute("SET LOCAL session_replication_role = DEFAULT");
    }

    private long countOwnedBy(Connection conn, String table, UUID ownerTenantId) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM " + table + " WHERE tenant_id = '" + ownerTenantId + "'")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    @DisplayName("RLS (V17): audit_log/playlist/refresh_token/takedown_request are tenant-isolated; audit_log is immutable")
    void rlsCoversRemainingTablesAndAuditLogIsImmutable() throws Exception {
        Tenant a = newTenant("V17 A");
        Tenant b = newTenant("V17 B");
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();

        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                seedV17Rows(st, a.getId(), userA);
                seedV17Rows(st, b.getId(), userB);
            }
            conn.commit();
        }

        // Catalog check: RLS enabled and forced on all four tables
        try (Connection conn = dataSource.getConnection(); Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM pg_class WHERE relname IN "
                     + "('audit_log','playlist','refresh_token','takedown_request') AND relrowsecurity AND relforcerowsecurity")) {
            rs.next();
            assertThat(rs.getLong(1)).isEqualTo(4L);
        }

        // Tenant A under kidstoon_app sees its own rows and none of tenant B's
        for (String table : V17_TABLES) {
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.execute("SET LOCAL ROLE kidstoon_app");
                    st.execute("SELECT set_config('app.current_tenant_id', '" + a.getId() + "', true)");
                    assertThat(countOwnedBy(conn, table, a.getId())).as(table + " own").isEqualTo(1L);
                    assertThat(countOwnedBy(conn, table, b.getId())).as(table + " foreign").isZero();
                }
                conn.rollback();
            }
        }

        // Staff (no tenant) and no-context callers (login/refresh, public takedown) still see both
        for (String ctx : new String[]{"staff", "none"}) {
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.execute("SET LOCAL ROLE kidstoon_app");
                    if (ctx.equals("staff")) {
                        st.execute("SELECT set_config('app.is_staff', 'true', true)");
                    }
                    for (String table : V17_TABLES) {
                        assertThat(countOwnedBy(conn, table, a.getId())).as(table + ctx).isEqualTo(1L);
                        assertThat(countOwnedBy(conn, table, b.getId())).as(table + ctx).isEqualTo(1L);
                    }
                }
                conn.rollback();
            }
        }

        // refresh_token: a user's own tokens in another tenant stay reachable via app.current_user_id (logout-all)
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.execute("SET LOCAL ROLE kidstoon_app");
                st.execute("SELECT set_config('app.current_tenant_id', '" + a.getId() + "', true)");
                st.execute("SELECT set_config('app.current_user_id', '" + userB + "', true)");
                assertThat(countOwnedBy(conn, "refresh_token", b.getId())).isEqualTo(1L);
            }
            conn.rollback();
        }

        // Tenant A cannot UPDATE/DELETE tenant B rows (0 rows affected under RLS)
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.execute("SET LOCAL ROLE kidstoon_app");
                st.execute("SELECT set_config('app.current_tenant_id', '" + a.getId() + "', true)");
                assertThat(st.executeUpdate("UPDATE refresh_token SET revoked = true WHERE tenant_id = '" + b.getId() + "'")).isZero();
                assertThat(st.executeUpdate("DELETE FROM takedown_request WHERE tenant_id = '" + b.getId() + "'")).isZero();
                assertThat(st.executeUpdate("DELETE FROM playlist WHERE tenant_id = '" + b.getId() + "'")).isZero();
            }
            conn.rollback();
        }

        // audit_log INSERT stays permissive (system/async writers)
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.execute("SET LOCAL ROLE kidstoon_app");
                st.execute("SELECT set_config('app.current_tenant_id', '" + a.getId() + "', true)");
                st.execute("INSERT INTO audit_log (tenant_id, action, entity_type, entity_id) VALUES ('" + b.getId() + "','SYS','T','2')");
            }
            conn.rollback();
        }

        // UPDATE/DELETE rejected by the immutability trigger, for the tenant role AND for the owner/superuser
        for (String role : new String[]{"kidstoon_app", null}) {
            for (String sql : new String[]{
                    "UPDATE audit_log SET action = 'TAMPERED' WHERE tenant_id = '" + a.getId() + "'",
                    "DELETE FROM audit_log WHERE tenant_id = '" + a.getId() + "'"}) {
                try (Connection conn = dataSource.getConnection()) {
                    conn.setAutoCommit(false);
                    try (Statement st = conn.createStatement()) {
                        if (role != null) {
                            st.execute("SET LOCAL ROLE " + role);
                            st.execute("SELECT set_config('app.current_tenant_id', '" + a.getId() + "', true)");
                        }
                        assertThatThrownBy(() -> st.executeUpdate(sql))
                                .isInstanceOf(SQLException.class)
                                .hasMessageContaining("append-only");
                    } finally {
                        conn.rollback();
                    }
                }
            }
        }

        // Tenant deletion (FK ON DELETE CASCADE) must still purge its audit rows
        Tenant disposable = newTenant("V17 Disposable");
        try (Connection conn = dataSource.getConnection(); Statement st = conn.createStatement()) {
            st.execute("INSERT INTO audit_log (tenant_id, action, entity_type, entity_id) VALUES ('" + disposable.getId() + "','X','T','3')");
            st.execute("DELETE FROM tenant WHERE id = '" + disposable.getId() + "'");
            try (ResultSet rs = st.executeQuery("SELECT count(*) FROM audit_log WHERE tenant_id = '" + disposable.getId() + "'")) {
                rs.next();
                assertThat(rs.getLong(1)).isZero();
            }
        }
    }
}
