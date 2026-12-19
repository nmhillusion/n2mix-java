package tech.nmhillusion.n2mix.helper.database.query;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.ResultSetMetaData;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtractResultToPageTest {

    @Test
    void toStringResultSetMetadata_includesLastColumn() throws Exception {
        final ResultSetMetaData metaData = stubMetaData(new String[]{"ID", "NAME"}, new String[]{"NUMBER", "VARCHAR2"});

        final String text = ExtractResultToPage.toStringResultSetMetadata(metaData);

        assertTrue(text.contains("columnCount: 2"));
        assertTrue(text.contains("name: ID"));
        assertTrue(text.contains("name: NAME"), "last column must be included");
    }

    private static ResultSetMetaData stubMetaData(String[] names, String[] typeNames) {
        final InvocationHandler handler = (proxy, method, args) -> {
            final String methodName = method.getName();
            if ("getColumnCount".equals(methodName)) {
                return names.length;
            }
            if ("getColumnName".equals(methodName) || "getColumnLabel".equals(methodName)) {
                return names[((int) args[0]) - 1];
            }
            if ("getColumnTypeName".equals(methodName)) {
                return typeNames[((int) args[0]) - 1];
            }
            if ("getColumnDisplaySize".equals(methodName)) {
                return 0;
            }
            if ("getColumnClassName".equals(methodName)) {
                return "java.lang.Object";
            }
            if ("getTableName".equals(methodName) || "getSchemaName".equals(methodName) || "getCatalogName".equals(methodName)) {
                return "";
            }
            if ("toString".equals(methodName)) {
                return "stubMetaData";
            }
            if ("hashCode".equals(methodName)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(methodName)) {
                return proxy == args[0];
            }
            final Class<?> returnType = method.getReturnType();
            if (!returnType.isPrimitive()) {
                return null;
            }
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == int.class) {
                return 0;
            }
            return 0;
        };
        return (ResultSetMetaData) Proxy.newProxyInstance(ResultSetMetaData.class.getClassLoader(),
                new Class<?>[]{ResultSetMetaData.class}, handler);
    }
}
