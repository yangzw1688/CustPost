package com.kaiyun.infrastructure.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.HandlerMapping;

import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 仅输出结构信息，不记录 SQL 原文、参数、结果集、Redis 键值或数据库异常消息。 */
public final class DatabaseOperationLog {
    private static final Logger LOG = LoggerFactory.getLogger(DatabaseOperationLog.class);
    private static final Pattern SPACE = Pattern.compile("\\s+");
    private static final Pattern OPERATION = Pattern.compile(
            "^(SELECT|INSERT|UPDATE|DELETE|REPLACE|CREATE|ALTER|DROP|TRUNCATE|CALL|WITH|SHOW|SET)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TABLE = Pattern.compile(
            "(?:\\bFROM|\\bJOIN|^UPDATE|\\bINTO|^RENAME TABLE|^(?:CREATE|ALTER|TRUNCATE|DROP) TABLE"
            + "|^CREATE (?:UNIQUE )?INDEX \\w+ ON) (?:IF (?:NOT )?EXISTS )?"
            + "(?:[a-z_][a-z_0-9]*\\.)?([a-z_][a-z_0-9]{0,63})\\b", Pattern.CASE_INSENSITIVE);

    private DatabaseOperationLog() { }

    /** 跳过字符串及注释，避免把文本里的 FROM 等关键字误判为表引用。 */
    static String describe(String sql) {
        if (sql == null) return "UNKNOWN";
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (ch == '\'' || ch == '"') {
                clean.append('?');
                while (++i < sql.length()) {
                    if (sql.charAt(i) == '\\') i++;
                    else if (sql.charAt(i) == ch) break;
                }
            } else if (sql.startsWith("/*", i)) {
                int end = sql.indexOf("*/", i + 2);
                if (end < 0) break;
                i = end + 1;
                clean.append(' ');
            } else if (ch == '#' || sql.startsWith("--", i)) {
                while (i < sql.length() && sql.charAt(i) != '\n' && sql.charAt(i) != '\r') i++;
                clean.append(' ');
            } else if (ch != '`') {
                clean.append(ch);
            }
        }
        String normalized = SPACE.matcher(clean.toString().trim()).replaceAll(" ");
        Matcher operation = OPERATION.matcher(normalized);
        if (!operation.find()) return "UNKNOWN";
        Set<String> tables = new LinkedHashSet<>();
        Matcher table = TABLE.matcher(normalized);
        while (table.find()) tables.add(table.group(1).toLowerCase(Locale.ROOT));
        return operation.group(1).toUpperCase(Locale.ROOT) + " tables=" + (tables.isEmpty() ? "-" : String.join(",", tables));
    }

    static void jdbc(long connectionId, String operation, long start, Throwable failure) {
        write("JDBC", "connection=" + connectionId + " op=" + operation, start, failure);
    }

    /** 只记录脚本用途，成功表示 Redis 已执行，不表示验证码校验通过。 */
    public static void redis(String operation, long start, Throwable failure) {
        write("Redis", "op=" + operation, start, failure);
    }

    private static void write(String store, String operation, long start, Throwable failure) {
        try {
            emit(store, operation, start, failure);
        } catch (RuntimeException ignored) {
            // 请求上下文已释放或日志组件异常时，不能覆盖原始数据库异常或改变事务结果。
        }
    }

    private static void emit(String store, String operation, long start, Throwable failure) {
        if (failure == null ? !LOG.isInfoEnabled() : !LOG.isWarnEnabled()) return;
        long elapsed = TimeUnit.NANOSECONDS.toMicros(System.nanoTime() - start);
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        Object route = attrs == null ? null : attrs.getAttribute(
                HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        String message = "[DB] store=" + store + " " + operation + " elapsedUs=" + elapsed
                + " route=" + (route == null ? "-" : route);
        if (failure == null) {
            LOG.info("{} status=OK", message);
        } else if (failure instanceof SQLException) {
            SQLException sql = (SQLException) failure;
            LOG.warn("{} status=FAILED error={} sqlState={} errorCode={}", message,
                    sql.getClass().getSimpleName(), sql.getSQLState(), sql.getErrorCode());
        } else {
            LOG.warn("{} status=FAILED error={}", message, failure.getClass().getSimpleName());
        }
    }
}
