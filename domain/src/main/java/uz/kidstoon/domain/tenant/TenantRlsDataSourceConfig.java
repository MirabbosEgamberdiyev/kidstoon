package uz.kidstoon.domain.tenant;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Propagates {@link TenantContextHolder} into PostgreSQL session variables
 * ({@code app.current_tenant_id} and {@code app.is_staff}) inside transactional boundaries
 * using {@code set_config(..., is_local=true)} and resets session state on connection close.
 */
@Slf4j
@Configuration
public class TenantRlsDataSourceConfig {

    @Bean
    public static BeanPostProcessor tenantRlsDataSourcePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof DataSource dataSource && !(bean instanceof TenantRlsAwareDataSource)) {
                    return new TenantRlsAwareDataSource(dataSource);
                }
                return bean;
            }
        };
    }

    static final class TenantRlsAwareDataSource extends DelegatingDataSource {

        private volatile Boolean postgresDatabase;

        TenantRlsAwareDataSource(DataSource targetDataSource) {
            super(targetDataSource);
        }

        @Override
        public Connection getConnection() throws SQLException {
            return wrapConnection(super.getConnection());
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return wrapConnection(super.getConnection(username, password));
        }

        private Connection wrapConnection(Connection delegate) {
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        String name = method.getName();
                        if ("setAutoCommit".equals(name) && args != null && args.length == 1
                                && Boolean.FALSE.equals(args[0])) {
                            Object result = method.invoke(delegate, args);
                            applyRlsSettings(delegate, true);
                            return result;
                        }
                        if ("close".equals(name) && !delegate.isClosed()) {
                            resetRlsSettings(delegate);
                        }
                        try {
                            return method.invoke(delegate, args);
                        } catch (java.lang.reflect.InvocationTargetException ite) {
                            throw ite.getTargetException();
                        }
                    }
            );
        }

        private void applyRlsSettings(Connection connection, boolean isLocal) throws SQLException {
            if (!isPostgres(connection)) {
                return;
            }
            TenantContext ctx = TenantContextHolder.getContext().orElse(null);
            String tenantId = (ctx != null && ctx.getTenantId() != null) ? ctx.getTenantId().toString() : "";
            String isStaff = (ctx != null && ctx.isStaff() && ctx.getTenantId() == null) ? "true" : "false";
            boolean useAppRole = ctx != null && (ctx.getTenantId() != null || ctx.isStaff());

            if (useAppRole) {
                try (PreparedStatement ps = connection.prepareStatement(
                        "SELECT kidstoon_apply_rls_context(?, ?, ?)")) {
                    ps.setString(1, tenantId);
                    ps.setString(2, isStaff);
                    ps.setBoolean(3, true);
                    ps.execute();
                }
            } else {
                try (PreparedStatement ps = connection.prepareStatement(
                        "SELECT set_config('app.current_tenant_id', ?, ?), set_config('app.is_staff', ?, ?)")) {
                    ps.setString(1, tenantId);
                    ps.setBoolean(2, isLocal);
                    ps.setString(3, isStaff);
                    ps.setBoolean(4, isLocal);
                    ps.execute();
                }
            }

            if (ctx != null && ctx.getUserId() != null) {
                // Lets refresh_token RLS grant a user access to their own sessions across tenants.
                try (PreparedStatement ps = connection.prepareStatement(
                        "SELECT set_config('app.current_user_id', ?, true)")) {
                    ps.setString(1, ctx.getUserId().toString());
                    ps.execute();
                }
            }
        }

        private void resetRlsSettings(Connection connection) {
            try {
                if (!isPostgres(connection)) {
                    return;
                }
                if (connection.getAutoCommit()) {
                    try (Statement st = connection.createStatement()) {
                        st.execute("RESET ROLE; RESET app.current_tenant_id; RESET app.is_staff; RESET app.current_user_id;");
                    }
                }
            } catch (SQLException ex) {
                log.debug("Failed to reset RLS variables before connection close: {}", ex.getMessage());
            }
        }

        private boolean isPostgres(Connection connection) {
            Boolean cached = this.postgresDatabase;
            if (cached != null) {
                return cached;
            }
            try {
                String product = connection.getMetaData().getDatabaseProductName();
                boolean pg = product != null && product.toLowerCase().contains("postgresql");
                this.postgresDatabase = pg;
                return pg;
            } catch (SQLException e) {
                return false;
            }
        }
    }
}
