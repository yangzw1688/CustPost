package com.kaiyun.modules.auth.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.pagination.AdminListQuery;
import com.kaiyun.modules.cases.dto.SettlementQuery;
import com.kaiyun.modules.cases.mapper.ServiceRecordMapper;
import com.kaiyun.modules.cases.service.SettlementBatchService;
import com.kaiyun.modules.cases.service.SettlementExportService;
import com.kaiyun.modules.cases.service.SettlementReconciliationService;
import com.kaiyun.modules.policy.mapper.ServicePolicyMapper;
import com.kaiyun.modules.policy.service.impl.ServicePolicyServiceImpl;
import com.kaiyun.modules.project.dto.ManagementQuery;
import com.kaiyun.modules.project.service.InsuranceCompanyService;
import com.kaiyun.modules.project.service.ProjectService;
import com.kaiyun.modules.user.dto.UserQuery;
import com.kaiyun.modules.user.service.CustomerUserService;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.Assert.*;

/** 独立内存库复用生产 SQL、MyBatis 映射及 Excel 解析，不加载业务环境配置。 */
public class SettlementScopeTest {
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final SettlementQuery query = new SettlementQuery();
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private ServiceRecordMapper records;
    private ServicePolicyServiceImpl policies;
    private SettlementExportService exports;
    private SettlementBatchService batches;

    @Before
    public void setUp() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(ds));
        new ResourceDatabasePopulator(new ClassPathResource("db/core.sql"),
                new ClassPathResource("db/project/project.sql"),
                new ClassPathResource("db/auth/admin_permissions.sql"),
                new ClassPathResource("db/user/customer_user.sql"),
                new ClassPathResource("db/cases/case_event.sql"),
                new ClassPathResource("db/cases/case_payment_review.sql"),
                new ClassPathResource("db/cases/settlement_batch.sql")).execute(ds);
        jdbc.update("INSERT INTO insurance_company(id,code,name) VALUES(10,'A','Alpha'),(20,'B','Beta')");
        jdbc.update("INSERT INTO service_project(id,insurer_id,code,name) VALUES"
                + "(101,10,'P1','One'),(102,10,'P2','Two'),(201,20,'P3','Three')");
        jdbc.update("INSERT INTO service_policy(id,project_id,policy_no,product_name) VALUES(11,101,'AA','P1'),(12,102,'AB','P2'),(13,201,'BB','P3')");
        jdbc.update("INSERT INTO service_record(id,policy_id,status,name,phone,case_title) VALUES"
                + "(1,11,'COMPLETED','A','13000000001','First'),(2,12,'COMPLETED','B','13000000001','Second'),"
                + "(3,13,'COMPLETED','C','13000000001','Third'),(4,NULL,'PENDING','D','13000000001','Fourth')");
        jdbc.update("UPDATE service_policy SET insured_phone='13000000001'");
        jdbc.update("INSERT INTO service_record_image(service_record_id,file_name,file_path) VALUES"
                + "(1,'one.jpg','a'),(2,'two.jpg','b'),(3,'three.jpg','c')");
        for (int id = 1; id <= 3; id++) {
            jdbc.update("INSERT INTO case_payment_review(case_id,decision,payout_amount,review_remark,reviewer_phone,"
                    + "reviewed_at,payment_confirmed_at) VALUES(?,'APPROVED',?,'test','review',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",
                    id, id * 10);
        }
        MybatisConfiguration config = new MybatisConfiguration();
        config.setMapUnderscoreToCamelCase(true);
        config.addMapper(ServicePolicyMapper.class);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setConfiguration(config);
        factory.setMapperLocations(new ClassPathResource("mapper/cases/ServiceRecordMapper.xml"));
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
        records = session.getMapper(ServiceRecordMapper.class);
        policies = new ServicePolicyServiceImpl(session.getMapper(ServicePolicyMapper.class), null);
        exports = new SettlementExportService(records, jdbc);
        batches = new SettlementBatchService(jdbc, records, exports, new SettlementReconciliationService(records));
        query.setFrom(LocalDate.now().minusDays(1));
        query.setTo(LocalDate.now().plusDays(1));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @After
    public void reset() {
        RequestContextHolder.resetRequestAttributes();
        if (jdbc != null) jdbc.execute("SET DB_CLOSE_DELAY 0");
    }

    @Test
    public void scopeIsReloadedFromTheAccountOnEachRequest() {
        String primary = "13000000002";
        String operator = "13000000003";
        String firstPassword = UUID.randomUUID().toString();
        String secondPassword = UUID.randomUUID().toString();
        AdminPermissionService auth = new AdminPermissionService(new LoginService(false, "", null, null), jdbc, primary);
        auth.initializeRoot(firstPassword);
        assertEquals("ALL", auth.login(primary, firstPassword, request).getDataScope());
        auth.grant(request, operator, AdminModules.ALL, false, false, secondPassword, true, true, null, "P:101");
        MockHttpServletRequest scoped = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(scoped));
        auth.login(operator, secondPassword, scoped);
        auth.requireAdmin(scoped);
        assertEquals(1, records.selectAdminList().size());
        assertThrows(BusinessException.class, () -> auth.list(scoped));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        auth.grant(request, operator, AdminModules.ALL, false, false, "", true, false, null, "C:10");
        MockHttpServletRequest next = new MockHttpServletRequest();
        next.setSession(scoped.getSession());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(next));
        auth.requireAdmin(next);
        assertEquals(2, records.selectAdminList().size());
        assertThrows(BusinessException.class, () -> DataScope.validate("P:9999", jdbc));
    }

    @Test
    public void projectScopeAppliesBeforeCountingAndLocking() {
        DataScope.bind(request, "P:101");
        assertEquals(1, records.selectAdminList().size());
        assertEquals(1, records.countAdminPage(new AdminListQuery()));
        assertEquals(1, records.countPaidCases(query));
        assertEquals(1, policies.page(query).getTotal());
        assertEquals(404, assertThrows(BusinessException.class, () -> policies.detail(12L)).getStatus());
        assertNull(records.selectProgressForUpdate(2L));
        assertEquals(1, records.selectCasesWithAttachments().size());
        assertEquals(1, exports.options().size());
        assertEquals(1, exports.page(query).getTotal());
        CustomerUserService users = new CustomerUserService(jdbc);
        assertEquals(1, users.detail("13000000001").getCaseCount());
        assertEquals(1, users.policies("13000000001", new UserQuery()).getTotal());
        InsuranceCompanyService companies = new InsuranceCompanyService(jdbc, null);
        assertEquals(1, companies.page(new ManagementQuery()).getTotal());
        assertEquals(1, new ProjectService(jdbc, companies).page(new ManagementQuery()).getTotal());
        DataScope.bind(request, "");
        assertTrue(records.selectAdminList().isEmpty());
        assertTrue(exports.options().isEmpty());
        assertTrue(records.selectCasesWithAttachments().isEmpty());
        DataScope.bind(request, "C:10,P:201");
        assertEquals(3, records.selectAdminList().size());
        assertEquals(400, assertThrows(BusinessException.class, this::create).getStatus());
    }

    private String create() {
        return transaction.execute(status -> {
            try {
                return batches.create(query, "maker");
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
    }

    @Test
    public void duplicateAndPartialAccessAreRejected() {
        DataScope.bind(request, "C:10");
        String no = create();
        assertEquals(409, assertThrows(BusinessException.class, this::create).getStatus());
        assertEquals(1, batches.history(query, "", "").getTotal());
        assertEquals(30, batches.detail(no).getSystemTotal().intValueExact());
        DataScope.bind(request, "P:101");
        assertEquals(0, batches.history(query, "", "").getTotal());
        assertThrows(BusinessException.class, () -> batches.pageItems(no, query));
        assertThrows(BusinessException.class, () -> batches.download(no, false));
        DataScope.bind(request, "C:20");
        assertThrows(BusinessException.class, () -> batches.detail(no));
    }

    @Test
    public void snapshotAndReconciliationSurviveReviewAndReopening() throws Exception {
        DataScope.bind(request, "C:10");
        String no = create();
        jdbc.update("UPDATE case_payment_review SET payout_amount=999 WHERE case_id=1");
        assertEquals(10, batches.pageItems(no, query).getRows().get(0).getPayoutAmount().intValueExact());
        byte[] original = batches.download(no, false);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook book = WorkbookFactory.create(new ByteArrayInputStream(original))) {
            Sheet detail = book.getSheetAt(1);
            assertEquals(10, detail.getRow(1).getCell(7).getNumericCellValue(), 0);
            detail.getRow(1).getCell(7).setCellValue(9);
            detail.getRow(2).removeCell(detail.getRow(2).getCell(0));
            detail.getRow(2).createCell(0).setCellValue("333");
            book.write(out);
        }
        batches.compare(no, 0, new MockMultipartFile("file", out.toByteArray()), "maker");
        assertEquals(3, batches.detail(no).getPendingCount());
        assertTrue(batches.download(no, true).length > 0);
        assertThrows(BusinessException.class, () -> batches.act(no, 1, "CONFIRM", null, "", "admin"));
        assertThrows(BusinessException.class, () -> batches.act(no, 1, "RESOLVE", 1L, "", "admin"));
        batches.act(no, 1, "RESOLVE", 1L, "resolved", "admin");
        assertThrows(BusinessException.class, () -> batches.act(no, 1, "RESOLVE", 2L, "stale", "admin"));
        batches.act(no, 2, "RESOLVE", 2L, "reviewed", "admin");
        batches.act(no, 3, "RESOLVE", 333L, "extra", "admin");
        assertEquals("READY", batches.detail(no).getStatus());
        batches.act(no, 4, "CONFIRM", null, "", "admin");
        assertThrows(BusinessException.class, () -> batches.act(no, 5, "VOID", null, "locked", "admin"));
        batches.act(no, 5, "ARCHIVE", null, "reply", "admin");
        batches.act(no, 6, "REOPEN", null, "corrected", "admin");
        batches.compare(no, 7, new MockMultipartFile("file", original), "maker");
        assertTrue(batches.detail(no).getDifferences().isEmpty());
        assertEquals(2, batches.detail(no).getRoundNo());
        batches.act(no, 8, "VOID", null, "cancel", "admin");
        assertNotEquals(no, create());
    }
}
