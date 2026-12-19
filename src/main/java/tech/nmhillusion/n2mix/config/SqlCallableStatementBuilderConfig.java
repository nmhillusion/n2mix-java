package tech.nmhillusion.n2mix.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import tech.nmhillusion.n2mix.helper.database.query.SqlCallableStatementBuilder;

import javax.annotation.PostConstruct;

/**
 * created by: nmhillusion
 * <p>
 * created date: 2026-12-19
 */
@Configuration
public class SqlCallableStatementBuilderConfig {
    @Value("${n2mix.db.log-literal-sql:${n2mix.db.log.literalSql:false}}")
    private boolean logLiteralSql;

    @PostConstruct
    public void applyLogLiteralSqlDefault() {
        SqlCallableStatementBuilder.setDefaultLogLiteralSql(logLiteralSql);
    }
}
