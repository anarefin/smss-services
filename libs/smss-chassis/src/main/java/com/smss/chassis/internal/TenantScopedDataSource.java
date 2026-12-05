package com.smss.chassis.internal;

import com.smss.chassis.tenant.TenancyLevel;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.tenant.TenantDirectory;
import com.smss.chassis.tenant.TenantPlacement;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;

/**
 * Not public API: behind {@link TenantDataSource#wrap}. A DataSource proxy whose connections get
 * {@code app.mfi_id} (and, at level 2, {@code search_path}) before they are handed out, and have both
 * cleared before they go back to the pool.
 */
public final class TenantScopedDataSource {

    private static final String APPLY = "SELECT set_config('" + TenantDataSource.TENANT_SETTING + "', ?, false)";
    private static final String APPLY_WITH_SCHEMA = APPLY + ", set_config('search_path', ?, false)";
    private static final String CLEAR = "SELECT set_config('" + TenantDataSource.TENANT_SETTING + "', '', false)";

    private TenantScopedDataSource() {
    }

    /** {@code directory} and {@code dedicated} are both {@code null} for a level-1-only pool. */
    public static DataSource create(DataSource shared, TenantDirectory directory, Function<String, DataSource> dedicated) {
        InvocationHandler handler = new DataSourceHandler(shared, directory, dedicated);
        return (DataSource) Proxy.newProxyInstance(TenantScopedDataSource.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, handler);
    }

    /**
     * Tenantless DataSources, one per distinct placement of {@code dataSource}: the shared pool with the
     * role's default schema, then each level-2 schema and level-3 database (with its schema, if any) its
     * directory lists in {@link TenantDirectory#placements()}. Connections have an empty tenant setting
     * (and the placement's search_path) and are reset on close. A DataSource not made by
     * {@link #create} is returned as is.
     */
    public static List<DataSource> placements(DataSource dataSource) {
        if (!Proxy.isProxyClass(dataSource.getClass())
                || !(Proxy.getInvocationHandler(dataSource) instanceof DataSourceHandler h)) {
            return List.of(dataSource);
        }
        if (TenantContext.current().isPresent()) {
            throw new IllegalStateException("Placement-wide maintenance runs without a tenant");
        }
        Map<List<String>, DataSource> targets = new LinkedHashMap<>();
        targets.put(Arrays.asList(null, null), tenantless(h.shared(), null));
        if (h.directory() != null) {
            for (TenantPlacement p : h.directory().placements()) {
                List<String> key = Arrays.asList(p.database(), p.schema());
                if (targets.containsKey(key)) {
                    continue;
                }
                DataSource target = h.shared();
                if (p.level() == TenancyLevel.DEDICATED_DATABASE) {
                    target = h.dedicated().apply(p.database());
                    if (target == null) {
                        throw new IllegalStateException("No connection pool for dedicated database " + p.database());
                    }
                }
                targets.put(key, tenantless(target, p.schema()));
            }
        }
        return List.copyOf(targets.values());
    }

    private static DataSource tenantless(DataSource target, String schema) {
        return (DataSource) Proxy.newProxyInstance(TenantScopedDataSource.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getConnection": {
                            Connection connection = target.getConnection();
                            try {
                                apply(connection, "", schema);
                            } catch (SQLException | RuntimeException e) {
                                closeQuietly(connection, e);
                                throw e;
                            }
                            return Proxy.newProxyInstance(TenantScopedDataSource.class.getClassLoader(),
                                    new Class<?>[] {Connection.class}, new ConnectionHandler(connection, schema != null));
                        }
                        case "toString":
                            return "TenantlessPlacement[" + schema + ", " + target + "]";
                        case "hashCode":
                            return System.identityHashCode(proxy);
                        case "equals":
                            return proxy == args[0];
                        default:
                            return call(target, method, args);
                    }
                });
    }

    private record DataSourceHandler(DataSource shared, TenantDirectory directory, Function<String, DataSource> dedicated)
            implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "getConnection":
                    return open(args);
                case "unwrap":
                    return ((Class<?>) args[0]).isInstance(proxy) ? proxy : shared.unwrap((Class<?>) args[0]);
                case "isWrapperFor":
                    return ((Class<?>) args[0]).isInstance(proxy) || shared.isWrapperFor((Class<?>) args[0]);
                case "toString":
                    return "TenantDataSource[" + shared + "]";
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    return call(shared, method, args);
            }
        }

        private Connection open(Object[] args) throws SQLException {
            UUID mfiId = TenantContext.current().orElse(null);
            TenantPlacement placement = null;
            DataSource target = shared;
            if (mfiId != null && directory != null) {
                placement = directory.lookup(mfiId)
                        .orElseThrow(() -> new SQLException("No tenant placement for the current tenant"));
                if (placement.level() == TenancyLevel.DEDICATED_DATABASE) {
                    target = dedicated.apply(placement.database());
                    if (target == null) {
                        throw new SQLException("No connection pool for the tenant's dedicated database");
                    }
                }
            }
            Connection connection = args == null || args.length == 0
                    ? target.getConnection()
                    : target.getConnection((String) args[0], (String) args[1]);
            String schema = placement == null ? null : placement.schema();
            try {
                apply(connection, mfiId == null ? "" : mfiId.toString(), schema);
            } catch (SQLException | RuntimeException e) {
                closeQuietly(connection, e);
                throw e;
            }
            return (Connection) Proxy.newProxyInstance(TenantScopedDataSource.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, new ConnectionHandler(connection, schema != null));
        }
    }

    private static void apply(Connection connection, String mfiId, String schema) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(schema == null ? APPLY : APPLY_WITH_SCHEMA)) {
            ps.setString(1, mfiId);
            if (schema != null) {
                ps.setString(2, schema);
            }
            ps.execute();
        }
        // A pool configured with autoCommit=false would otherwise leave the setting in a transaction
        // the caller may roll back.
        if (!connection.getAutoCommit()) {
            connection.commit();
        }
    }

    private static final class ConnectionHandler implements InvocationHandler {

        private final Connection target;
        private final boolean schemaChanged;

        ConnectionHandler(Connection target, boolean schemaChanged) {
            this.target = target;
            this.schemaChanged = schemaChanged;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "close":
                    close();
                    return null;
                case "toString":
                    return "TenantConnection[" + target + "]";
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    return call(target, method, args);
            }
        }

        private void close() throws SQLException {
            if (target.isClosed()) {
                return;
            }
            try {
                boolean autoCommit = target.getAutoCommit();
                if (!autoCommit) {
                    target.rollback();
                }
                try (Statement st = target.createStatement()) {
                    st.execute(CLEAR);
                    if (schemaChanged) {
                        st.execute("RESET search_path");
                    }
                }
                if (!autoCommit) {
                    target.commit();
                }
            } catch (SQLException | RuntimeException e) {
                // Never let a connection that may still carry a tenant go back to the pool.
                try {
                    target.abort(Runnable::run);
                } catch (SQLException | RuntimeException abortFailure) {
                    e.addSuppressed(abortFailure);
                }
                closeQuietly(target, e);
                throw e;
            }
            target.close();
        }
    }

    private static Object call(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static void closeQuietly(Connection connection, Exception cause) {
        try {
            connection.close();
        } catch (SQLException | RuntimeException e) {
            cause.addSuppressed(e);
        }
    }
}
