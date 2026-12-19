package tech.nmhillusion.n2mix.helper.database.result;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ResultSetObjectBuilderTest {

    public static class SampleDto {
        private int id;
        private String name;

        public int getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    @Test
    void buildCurrent_mapsSnakeCaseColumnsAndUsesCachedFieldMetadata() throws Exception {
        final AtomicInteger nextCalls = new AtomicInteger();
        final ResultSet resultSet = stubSingleRowResultSet(nextCalls,
                new String[]{"ID", "NAME"},
                new Object[]{7, "alice"});

        assertTrue(resultSet.next());

        final SampleDto dto = new ResultSetObjectBuilder(resultSet).buildCurrent(SampleDto.class);

        assertEquals(7, dto.getId());
        assertEquals("alice", dto.getName());

        final AtomicInteger nextCalls2 = new AtomicInteger();
        final ResultSet resultSet2 = stubSingleRowResultSet(nextCalls2,
                new String[]{"ID", "NAME"},
                new Object[]{9, "bob"});
        assertTrue(resultSet2.next());
        final SampleDto dto2 = new ResultSetObjectBuilder(resultSet2).buildCurrent(SampleDto.class);
        assertEquals(9, dto2.getId());
        assertEquals("bob", dto2.getName());
    }

    @Test
    void buildList_mapsAllRows() throws Exception {
        final ResultSet resultSet = stubMultiRowResultSet(
                new String[]{"ID", "NAME"},
                new Object[][]{{1, "a"}, {2, "b"}});

        final List<SampleDto> list = new ResultSetObjectBuilder(resultSet).buildList(SampleDto.class);

        assertEquals(2, list.size());
        assertEquals(1, list.get(0).getId());
        assertEquals("a", list.get(0).getName());
        assertEquals(2, list.get(1).getId());
        assertEquals("b", list.get(1).getName());
    }

    private static ResultSet stubSingleRowResultSet(AtomicInteger nextCalls, String[] columns, Object[] values) throws Exception {
        return stubMultiRowResultSet(nextCalls, columns, new Object[][]{values});
    }

    private static ResultSet stubMultiRowResultSet(String[] columns, Object[][] rows) throws Exception {
        return stubMultiRowResultSet(new AtomicInteger(), columns, rows);
    }

    private static ResultSet stubMultiRowResultSet(AtomicInteger nextCalls, String[] columns, Object[][] rows) throws Exception {
        final ResultSetMetaData metaData = stubMetaData(columns);
        final int[] rowIndex = {-1};

        final InvocationHandler handler = (proxy, method, args) -> {
            final String name = method.getName();
            if ("next".equals(name)) {
                nextCalls.incrementAndGet();
                if (rowIndex[0] + 1 < rows.length) {
                    rowIndex[0]++;
                    return true;
                }
                return false;
            }
            if ("getMetaData".equals(name)) {
                return metaData;
            }
            if ("getRow".equals(name)) {
                return rowIndex[0] + 1;
            }
            if ("getObject".equals(name)) {
                final int col = columnIndex(columns, (String) args[0]);
                return rows[rowIndex[0]][col];
            }
            if ("close".equals(name)) {
                return null;
            }
            if ("wasNull".equals(name)) {
                return false;
            }
            if ("toString".equals(name)) {
                return "stubResultSet";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return proxy == args[0];
            }
            return defaultValue(method.getReturnType());
        };

        return (ResultSet) Proxy.newProxyInstance(ResultSet.class.getClassLoader(), new Class<?>[]{ResultSet.class}, handler);
    }

    private static ResultSetMetaData stubMetaData(String[] columns) {
        final InvocationHandler handler = (proxy, method, args) -> {
            final String name = method.getName();
            if ("getColumnCount".equals(name)) {
                return columns.length;
            }
            if ("getColumnLabel".equals(name) || "getColumnName".equals(name)) {
                return columns[((int) args[0]) - 1];
            }
            if ("toString".equals(name)) {
                return "stubMetaData";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return proxy == args[0];
            }
            return defaultValue(method.getReturnType());
        };
        return (ResultSetMetaData) Proxy.newProxyInstance(ResultSetMetaData.class.getClassLoader(), new Class<?>[]{ResultSetMetaData.class}, handler);
    }

    private static int columnIndex(String[] columns, String name) {
        for (int i = 0; i < columns.length; i++) {
            if (columns[i].equalsIgnoreCase(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Unknown column: " + name);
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
}
