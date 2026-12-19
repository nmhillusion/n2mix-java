package tech.nmhillusion.n2mix.helper.database.query;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import tech.nmhillusion.n2mix.helper.database.query.executor.JdbcTemplateDatabaseExecutor;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseHelperTest {

    private static DataSource stubDataSource() {
        return (DataSource) Proxy.newProxyInstance(
                DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, args) -> defaultValue(method.getReturnType()));
    }

    private static SessionFactory stubSessionFactory() {
        return (SessionFactory) Proxy.newProxyInstance(
                SessionFactory.class.getClassLoader(),
                new Class<?>[]{SessionFactory.class},
                (proxy, method, args) -> defaultValue(method.getReturnType()));
    }

    private static HikariDataSource countingHikariDataSource(String poolName,
                                                             int activeConnections,
                                                             AtomicInteger activeReadCounter) {
        final HikariPoolMXBean poolMXBean = (HikariPoolMXBean) Proxy.newProxyInstance(
                HikariPoolMXBean.class.getClassLoader(),
                new Class<?>[]{HikariPoolMXBean.class},
                (proxy, method, args) -> {
                    if ("getActiveConnections".equals(method.getName())) {
                        activeReadCounter.incrementAndGet();
                        return activeConnections;
                    }
                    if ("getIdleConnections".equals(method.getName())) {
                        return 0;
                    }
                    if ("getTotalConnections".equals(method.getName())) {
                        return activeConnections;
                    }
                    if ("getThreadsAwaitingConnection".equals(method.getName())) {
                        return 0;
                    }
                    return defaultValue(method.getReturnType());
                });

        return new HikariDataSource() {
            @Override
            public HikariPoolMXBean getHikariPoolMXBean() {
                return poolMXBean;
            }

            @Override
            public String getPoolName() {
                return poolName;
            }
        };
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == double.class) {
            return 0d;
        }
        if (returnType == float.class) {
            return 0f;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == byte.class) {
            return (byte) 0;
        }
        if (returnType == char.class) {
            return '\0';
        }
        return null;
    }

    @Test
    void getExecutor_unsupportedExecutorClass_throwsIllegalArgumentException() throws Exception {
        final DataSource dataSource = stubDataSource();
        final SessionFactory sessionFactory = stubSessionFactory();

        final DatabaseHelper databaseHelper = new DatabaseHelper(dataSource, sessionFactory, DatabaseExecutor.class);

        final IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> databaseHelper.getExecutor(sessionFactory, dataSource));

        assertTrue(ex.getMessage().contains("not supported"));
        assertTrue(ex.getMessage().contains(DatabaseExecutor.class.getName()));
    }

    @Test
    void warningLargeConnections_monitorsPassedDataSource_notField() throws Exception {
        final AtomicInteger fieldActiveReads = new AtomicInteger();
        final AtomicInteger argActiveReads = new AtomicInteger();

        final HikariDataSource fieldDataSource = countingHikariDataSource("field-pool", 25, fieldActiveReads);
        final HikariDataSource argDataSource = countingHikariDataSource("arg-pool", 25, argActiveReads);

        final DatabaseHelper databaseHelper = new DatabaseHelper(fieldDataSource, stubSessionFactory(),
                JdbcTemplateDatabaseExecutor.class);

        databaseHelper.warningLargeConnections(argDataSource);

        assertEquals(1, argActiveReads.get(), "passed data source must be inspected");
        assertEquals(0, fieldActiveReads.get(), "field data source must not be inspected");
    }

    @Test
    void warningLargeConnections_readsActiveConnectionsOnce() throws Exception {
        final AtomicInteger activeReads = new AtomicInteger();
        final HikariDataSource dataSource = countingHikariDataSource("pool", 25, activeReads);

        final DatabaseHelper databaseHelper = new DatabaseHelper(dataSource, stubSessionFactory(),
                JdbcTemplateDatabaseExecutor.class);

        databaseHelper.warningLargeConnections(dataSource);

        assertEquals(1, activeReads.get(), "activeConnections should be read once");
    }

    @Test
    void warningLargeConnections_doesNotWarnWhenBelowThreshold() throws Exception {
        final AtomicInteger activeReads = new AtomicInteger();
        final HikariDataSource dataSource = countingHikariDataSource("pool", 5, activeReads);

        final DatabaseHelper databaseHelper = new DatabaseHelper(dataSource, stubSessionFactory(),
                JdbcTemplateDatabaseExecutor.class);

        databaseHelper.warningLargeConnections(dataSource);

        assertEquals(1, activeReads.get(), "activeConnections should be read once even below threshold");
    }
}
