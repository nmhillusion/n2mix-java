package tech.nmhillusion.n2mix.helper.database.query;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SqlCallableStatementBuilderTest {
    private Boolean originalDefaultLogLiteralSql;

    @BeforeEach
    void captureDefaultLogLiteralSql() {
        originalDefaultLogLiteralSql = readDefaultLogLiteralSqlOrNull();
    }

    @AfterEach
    void restoreDefaultLogLiteralSql() {
        if (originalDefaultLogLiteralSql != null) {
            setDefaultLogLiteralSqlViaReflection(originalDefaultLogLiteralSql);
        }
    }

    @Test
    void setFunctionName_rejectsBlankName() {
        final SqlCallableStatementBuilder builder = newBuilder();

        assertThrows(IllegalArgumentException.class, () -> builder.setFunctionName("  "));
    }

    @Test
    void setProcedureName_rejectsBlankName() {
        final SqlCallableStatementBuilder builder = newBuilder();

        assertThrows(IllegalArgumentException.class, () -> builder.setProcedureName(""));
    }

    @Test
    void addArgument_rejectsBlankName() {
        final SqlCallableStatementBuilder builder = newBuilder();

        assertThrows(IllegalArgumentException.class, () -> builder.addArgument("", "value"));
        assertThrows(IllegalArgumentException.class, () -> builder.addArgument("  ", "value", true));
    }

    @Test
    void registerOutParameter_rejectsBlankName() {
        final SqlCallableStatementBuilder builder = newBuilder();

        assertThrows(IllegalArgumentException.class, () -> builder.registerOutParameter("", 12));
    }

    @Test
    void toString_returnsPlaceholderSqlWithoutArgumentValues() throws Exception {
        final SqlCallableStatementBuilder builder = newBuilder()
                .setProcedureName("pkg.debug_proc")
                .addArgument("i_user", "secret-user")
                .addArgument("i_pwd", "secret-pwd", true);

        final String sql = builder.toString();

        assertEquals("pkg.debug_proc(i_user => :i_user,i_pwd => :i_pwd)", sql);
        assertFalse(sql.contains("secret-user"));
        assertFalse(sql.contains("secret-pwd"));
    }

    @Test
    void buildLiteralSql_rendersValuesAndMasksSensitiveArguments() throws Exception {
        final SqlCallableStatementBuilder builder = newBuilder()
                .setProcedureName("pkg.debug_proc")
                .addArgument("i_user", "o'brien")
                .addArgument("i_pwd", "secret-pwd", true);

        final String sql = builder.buildLiteralSql("pkg.debug_proc");

        assertEquals("pkg.debug_proc(i_user => 'o''brien',i_pwd => ***)", sql);
    }

    @Test
    void twoArgAddArgument_defaultsToNonSensitive() throws Exception {
        final SqlCallableStatementBuilder builder = newBuilder()
                .setProcedureName("pkg.debug_proc")
                .addArgument("i_user", "visible");

        assertTrue(builder.buildLiteralSql("pkg.debug_proc").contains("visible"));
        assertTrue(builder.toString().contains("i_user => :i_user"));
    }

    @Test
    void addSensitiveArgument_masksValueInLiteralSql() throws Exception {
        final SqlCallableStatementBuilder builder = newBuilder()
                .setProcedureName("pkg.debug_proc")
                .addSensitiveArgument("i_pwd", "secret-pwd");

        assertEquals("pkg.debug_proc(i_pwd => ***)", builder.buildLiteralSql("pkg.debug_proc"));
    }

    @Test
    void setDefaultLogLiteralSql_affectsNewBuilders() {
        setDefaultLogLiteralSqlViaReflection(true);

        final SqlCallableStatementBuilder builder = newBuilder();

        assertTrue(readIsLogLiteralSql(builder));
    }

    @Test
    void setIsLogLiteralSql_overridesDefaultForOneBuilder() {
        setDefaultLogLiteralSqlViaReflection(true);
        final SqlCallableStatementBuilder builder = newBuilder();

        builder.setIsLogLiteralSql(false);

        assertFalse(readIsLogLiteralSql(builder));
    }

    @Test
    void configBean_appliesN2mixDbLogLiteralSqlPropertyToDefault() throws Exception {
        final Class<?> configClass;
        try {
            configClass = Class.forName("tech.nmhillusion.n2mix.config.SqlCallableStatementBuilderConfig");
        } catch (ClassNotFoundException ex) {
            fail("Missing Spring config bean for n2mix.db.log-literal-sql", ex);
            return;
        }

        final Map<String, Object> properties = new HashMap<>();
        properties.put("n2mix.db.log-literal-sql", true);

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("testProperties", properties)
            );
            context.register(PlaceholderConfig.class, configClass);
            context.refresh();
        }

        assertEquals(Boolean.TRUE, readDefaultLogLiteralSqlOrNull());
    }

    private static SqlCallableStatementBuilder newBuilder() {
        return new SqlCallableStatementBuilder(null);
    }

    private static Boolean readDefaultLogLiteralSqlOrNull() {
        try {
            final Field field = SqlCallableStatementBuilder.class.getDeclaredField("defaultLogLiteralSql");
            field.setAccessible(true);
            return field.getBoolean(null);
        } catch (NoSuchFieldException ex) {
            return null;
        } catch (IllegalAccessException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void setDefaultLogLiteralSqlViaReflection(boolean value) {
        try {
            final Method method = SqlCallableStatementBuilder.class.getDeclaredMethod(
                    "setDefaultLogLiteralSql", boolean.class
            );
            method.setAccessible(true);
            method.invoke(null, value);
        } catch (NoSuchMethodException ex) {
            throw new AssertionError("Missing setDefaultLogLiteralSql(boolean)", ex);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static boolean readIsLogLiteralSql(SqlCallableStatementBuilder builder) {
        try {
            final Field field = SqlCallableStatementBuilder.class.getDeclaredField("isLogLiteralSql");
            field.setAccessible(true);
            return field.getBoolean(builder);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    @Configuration
    static class PlaceholderConfig {
        @Bean
        static PropertySourcesPlaceholderConfigurer propertySourcesPlaceholderConfigurer() {
            return new PropertySourcesPlaceholderConfigurer();
        }
    }
}
