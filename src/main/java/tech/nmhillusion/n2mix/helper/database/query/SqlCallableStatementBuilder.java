package tech.nmhillusion.n2mix.helper.database.query;

import org.springframework.lang.NonNull;
import tech.nmhillusion.n2mix.helper.database.query.callback.CallableStatementCallback;
import tech.nmhillusion.n2mix.helper.database.query.callback.NoReturnCallableStatementCallback;
import tech.nmhillusion.n2mix.model.database.DbArgumentModel;
import tech.nmhillusion.n2mix.model.database.DbInputModel;
import tech.nmhillusion.n2mix.model.database.DbOutParameterModel;
import tech.nmhillusion.n2mix.util.DateUtil;
import tech.nmhillusion.n2mix.validator.StringValidator;

import java.sql.CallableStatement;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;

import static tech.nmhillusion.n2mix.helper.log.LogHelper.getLogger;

/**
 * date: 2023-06-03
 * <p>
 * created-by: nmhillusion
 */

public class SqlCallableStatementBuilder {
    private final StatementExecutor statementExecutor;

    private final LinkedList<DbInputModel> dbInputModels = new LinkedList<>();
    private String functionName;
    private String procedureName;
    private Optional<Integer> returnTypeOpt = Optional.empty();
    private boolean hasSetCallType = false;
    private static volatile boolean defaultLogLiteralSql = Boolean.getBoolean("n2mix.db.log.literalSql");
    private boolean isLogLiteralSql = defaultLogLiteralSql;

    public SqlCallableStatementBuilder(StatementExecutor statementExecutor) {
        this.statementExecutor = statementExecutor;
    }

    public static void setDefaultLogLiteralSql(boolean logLiteralSql) {
        defaultLogLiteralSql = logLiteralSql;
    }

    /**
     * <b>Example:</b><br>
     * <pre>
     *
     * ams.pkg_example.f_demo
     *
     * </pre>
     **/
    public SqlCallableStatementBuilder setFunctionName(String functionName) throws SQLException {
        requireName(functionName, "functionName");
        if (!hasSetCallType) {
            this.hasSetCallType = true;
            this.functionName = functionName;
            return this;
        } else {
            throw new SQLException("Can only set callable function/procedure one time!");
        }
    }

    public SqlCallableStatementBuilder setProcedureName(String procedureName) throws SQLException {
        requireName(procedureName, "procedureName");
        if (!hasSetCallType) {
            this.hasSetCallType = true;
            this.procedureName = procedureName;
            return this;
        } else {
            throw new SQLException("Can only set callable function/procedure one time!");
        }
    }

    public SqlCallableStatementBuilder setReturnType(int returnTypeOpt) {
        this.returnTypeOpt = Optional.of(returnTypeOpt);
        return this;
    }

    public SqlCallableStatementBuilder setIsLogLiteralSql(boolean logLiteralSql) {
        this.isLogLiteralSql = logLiteralSql;
        return this;
    }

    public SqlCallableStatementBuilder addArgument(String argumentName, Object argumentValue) {
        return addArgument(argumentName, argumentValue, false);
    }

    public SqlCallableStatementBuilder addArgument(String argumentName, Object argumentValue, boolean sensitive) {
        requireName(argumentName, "argumentName");
        this.dbInputModels.add(new DbArgumentModel()
                .setArgumentName(argumentName)
                .setArgumentValue(argumentValue)
                .setSensitive(sensitive)
        );
        return this;
    }

    public SqlCallableStatementBuilder addSensitiveArgument(String argumentName, Object argumentValue) {
        return addArgument(argumentName, argumentValue, true);
    }

    public SqlCallableStatementBuilder registerOutParameter(String parameterName, int sqlType) {
        requireName(parameterName, "parameterName");
        this.dbInputModels.add(new DbOutParameterModel()
                .setParameterName(parameterName)
                .setSqlType(sqlType)
        );
        return this;
    }

    private static void requireName(String name, String label) {
        if (StringValidator.isBlank(name)) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
    }

    private void addDbInputsToCallable(CallableStatement callableStatement) throws SQLException {
        for (DbInputModel dbInputModel : dbInputModels) {
            if (dbInputModel instanceof DbArgumentModel dbArgumentModel) {
                addArgumentToCallable(
                        callableStatement,
                        dbArgumentModel.getArgumentName(),
                        dbArgumentModel.getArgumentValue()
                );
            } else if (dbInputModel instanceof DbOutParameterModel dbOutParameterModel) {
                registerOutParameterToCallable(
                        callableStatement,
                        dbOutParameterModel.getParameterName(),
                        dbOutParameterModel.getSqlType()
                );
            }
        }
    }

    private void registerOutParameterToCallable(CallableStatement callableStatement, String parameterName, int sqlType) throws SQLException {
        callableStatement.registerOutParameter(parameterName, sqlType);
    }

    private void addArgumentToCallable(CallableStatement callableStatement, String argumentName, Object argumentValue) throws SQLException {
        if (argumentValue instanceof Integer) {
            callableStatement.setInt(argumentName, (Integer) argumentValue);
        } else if (argumentValue instanceof Long) {
            callableStatement.setLong(argumentName, (Long) argumentValue);
        } else if (argumentValue instanceof Float) {
            callableStatement.setFloat(argumentName, (Float) argumentValue);
        } else if (argumentValue instanceof Double) {
            callableStatement.setDouble(argumentName, (Double) argumentValue);
        } else if (argumentValue instanceof java.sql.Date) {
            callableStatement.setDate(argumentName, (java.sql.Date) argumentValue);
        } else if (argumentValue instanceof Date dateValue) {
            callableStatement.setDate(argumentName, DateUtil.parseSqlDate(dateValue));
        } else if (argumentValue instanceof Boolean) {
            callableStatement.setBoolean(argumentName, (Boolean) argumentValue);
        } else if (argumentValue instanceof String) {
            callableStatement.setString(argumentName, (String) argumentValue);
        } else {
            callableStatement.setObject(argumentName, argumentValue);
        }
    }

    public String toString() {
        return buildQueryBuilder(
                !StringValidator.isBlank(functionName)
                        ? functionName
                        : procedureName
        );
    }

    private String buildQueryBuilder(@NonNull String callName) {
        final String finalQuery = buildPlaceholderSql(callName);

        {//-- Mark: LOG QUERY
            try {
                getLogger(this).info(finalQuery);
                if (isLogLiteralSql) {
                    getLogger(this).info(
                            "[literal-sql opt-in] " + buildLiteralSql(callName)
                    );
                }
            } catch (Throwable ex) {
                getLogger(this).error(ex);
            }
        }

        return finalQuery;
    }

    String buildPlaceholderSql(@NonNull String callName) {
        final List<String> argsStatements = new ArrayList<>();
        for (DbInputModel dbInputModel : dbInputModels) {
            argsStatements.add(
                    "$argumentName => :$argumentName"
                            .replace("$argumentName", dbInputModel.getInputName())
            );
        }

        return "$callName($argumentList)"
                .replace("$callName", callName)
                .replace("$argumentList", String.join(",", argsStatements));
    }

    String buildLiteralSql(@NonNull String callName) {
        final String argumentListValue_ = dbInputModels
                .stream()
                .map((k) -> {
                    String argv = "<Cannot obtain value of param>";
                    try {
                        if (k instanceof DbArgumentModel dbArgumentModel && dbArgumentModel.isSensitive()) {
                            argv = "***";
                        } else {
                            final String rawInputValue = String.valueOf(k.getInputValue());
                            argv = String.class.isAssignableFrom(k.getInputType())
                                    ? "'%s'".formatted(rawInputValue.replace("'", "''"))
                                    : rawInputValue;
                        }
                    } catch (SQLException ex) {
                        argv = "<Cannot obtain value of param: %s>"
                                .formatted(ex.getMessage());
                    }
                    return k.getInputName() + " => " + argv;
                })
                .collect(Collectors.joining(","));

        return "$callName($argumentList)"
                .replace("$callName", callName)
                .replace("$argumentList", argumentListValue_);
    }

    public void build(NoReturnCallableStatementCallback noReturnCallback) throws SQLException {
        if (null == statementExecutor) {
            throw new IllegalArgumentException("Fail when not exist statementExecutor");
        }

        if (!StringValidator.isBlank(functionName)) {
            if (returnTypeOpt.isEmpty()) {
                throw new IllegalArgumentException("Fail when setting function name without returnType, by setReturnType(int)");
            }

            statementExecutor.doCallableStatementNamed(
                    buildQueryBuilder(functionName),
                    returnTypeOpt.get(),
                    (callableStatement) -> {
                        addDbInputsToCallable(callableStatement);
                        noReturnCallback.apply(callableStatement);
                    }
            );
        } else if (!StringValidator.isBlank(procedureName)) {
            statementExecutor.doPureCallableStatement(
                    buildQueryBuilder(procedureName),
                    (callableStatement) -> {
                        addDbInputsToCallable(callableStatement);
                        noReturnCallback.apply(callableStatement);
                    }
            );
        } else {
            throw new SQLException("Does NOT set functionName or procedureName");
        }
    }

    public <T> T buildReturning(CallableStatementCallback<T> callback) throws SQLException {
        if (null == statementExecutor) {
            throw new IllegalArgumentException("Fail when not exist statementExecutor");
        }

        if (!StringValidator.isBlank(functionName)) {
            if (returnTypeOpt.isEmpty()) {
                throw new IllegalArgumentException("Fail when setting function name without returnType, by setReturnType(int)");
            }

            return statementExecutor.doReturningCallableStatementNamed(
                    buildQueryBuilder(functionName),
                    returnTypeOpt.get(),
                    (callableStatement) -> {
                        addDbInputsToCallable(callableStatement);
                        return callback.apply(callableStatement);
                    }
            );
        } else if (!StringValidator.isBlank(procedureName)) {
            return statementExecutor.doReturningPureCallableStatement(
                    buildQueryBuilder(procedureName),
                    (callableStatement) -> {
                        addDbInputsToCallable(callableStatement);
                        return callback.apply(callableStatement);
                    }
            );
        } else {
            throw new SQLException("Does NOT set functionName or procedureName");
        }
    }
}
