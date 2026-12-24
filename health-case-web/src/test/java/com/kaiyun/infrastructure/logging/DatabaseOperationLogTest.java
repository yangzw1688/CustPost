package com.kaiyun.infrastructure.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.modules.auth.service.SmsVerificationService;
import com.kaiyun.modules.cases.mapper.ServiceRecordImageMapper;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

public class DatabaseOperationLogTest {
    private final Logger logger = (Logger) LoggerFactory.getLogger(DatabaseOperationLog.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private DataSource source;

    @Before public void start() {
        events.start();
        logger.addAppender(events);
        context.register(DatabaseLoggingPostProcessor.class);
        context.registerBean(DataSource.class, () -> new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
        context.refresh();
        source = context.getBean(DataSource.class);
    }

    @After public void stop() {
        RequestContextHolder.resetRequestAttributes();
        logger.detachAppender(events);
        events.stop();
        if (source != null) new JdbcTemplate(source).execute("SET DB_CLOSE_DELAY 0");
        context.close();
    }

    private String messages() {
        return events.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.joining("\n"));
    }

    @Test public void logsActualExecutionAndPreservesRollbackAndExceptionTranslation() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users/13000000001");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/users/{phone}");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        JdbcTemplate jdbc = new JdbcTemplate(source);
        TransactionTemplate transactions = new TransactionTemplate(new DataSourceTransactionManager(source));
        jdbc.execute("CREATE TABLE IF NOT EXISTS qa (id INT PRIMARY KEY, secret VARCHAR(99))");
        transactions.execute(status -> jdbc.update("INSERT INTO qa VALUES (?,?)", 1, "13000000001"));
        transactions.execute(status -> {
            jdbc.update("UPDATE qa SET secret=? WHERE id=?", "privateText", 1);
            status.setRollbackOnly();
            return null;
        });
        assertEquals("13000000001", jdbc.queryForObject("SELECT secret FROM qa", String.class));
        assertThrows(DuplicateKeyException.class, () -> jdbc.update("INSERT INTO qa VALUES(1,'from hiddenText')"));
        jdbc.batchUpdate("INSERT INTO qa VALUES(?,?)",
                Arrays.asList(new Object[]{2, "privateText"}, new Object[]{3, "privateText"}));
        try (Connection c = source.getConnection(); Statement stmt = c.createStatement()) {
            assertSame(c, stmt.getConnection());
            stmt.addBatch("UPDATE qa SET secret = 'from hiddenText'");
            stmt.addBatch("DELETE FROM qa WHERE id = 3");
            assertEquals(2, stmt.executeBatch().length);
            c.getMetaData().getColumns(null, null, "QA", "%").close();
        }
        String text = messages();
        for (String part : Arrays.asList("route=/api/users/{phone}", "CREATE tables=qa", "UPDATE tables=qa affected=1",
                "op=COMMIT", "op=ROLLBACK", "op=SELECT tables=qa", "status=FAILED", "sqlState=23505",
                "BATCH size=2 statements=[INSERT tables=qa]", "UPDATE tables=qa | DELETE tables=qa", "METADATA method=getColumns")) {
            assertTrue(part, text.contains(part));
        }
        assertFalse(text.contains("13000000001") || text.contains("privateText") || text.contains("hiddenText"));
    }

    @Test public void prepareFailureAndExecuteBooleanAreRecorded() throws Exception {
        try (Connection connection = source.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE demo(id INT PRIMARY KEY)");
            assertFalse(statement.execute("INSERT INTO demo VALUES(1)"));
            assertEquals(1, statement.getUpdateCount());
            assertThrows(java.sql.SQLException.class,
                    () -> connection.prepareStatement("SELECT * FROM missing_table WHERE secret='sensitiveValue'"));
        }
        assertTrue(messages().contains("INSERT tables=demo affected=1"));
        assertTrue(messages().contains("SELECT tables=missing_table phase=prepare"));
        assertFalse(messages().contains("sensitiveValue"));
    }

    @Test public void mybatisJoinsProduceOneEntryWithoutBindings() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE service_record(id BIGINT, phone VARCHAR(11))");
        jdbc.execute("CREATE TABLE service_record_image(service_record_id BIGINT, file_url VARCHAR(100))");
        MybatisConfiguration config = new MybatisConfiguration();
        config.addMapper(ServiceRecordImageMapper.class);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setConfiguration(config);
        ServiceRecordImageMapper mapper = new SqlSessionTemplate(factory.getObject()).getMapper(ServiceRecordImageMapper.class);
        events.list.clear();
        assertTrue(mapper.findOwnedUrls("13000000001", "/privateFile").isEmpty());
        assertEquals(1, events.list.size());
        assertTrue(messages().contains("SELECT tables=service_record_image,service_record"));
        assertFalse(messages().contains("13000000001") || messages().contains("privateFile"));
    }

    @Test public void redisFailureDoesNotExposeKeysOrChangeServiceResponse() {
        StringRedisTemplate redis = new StringRedisTemplate() {
            @Override public <T> T execute(RedisScript<T> script, List<String> keys, Object... args) {
                return null;
            }
        };
        SmsVerificationService sms = new SmsVerificationService(redis, null, UUID.randomUUID().toString(), 100);
        assertEquals(503, assertThrows(BusinessException.class, () -> sms.verify("13000000001", "123456")).getStatus());
        assertTrue(messages().contains("store=Redis op=SMS_VERIFY"));
        assertTrue(messages().contains("status=FAILED"));
        assertFalse(messages().contains("13000000001") || messages().contains("123456") || messages().contains("health-case:sms"));
    }
}
