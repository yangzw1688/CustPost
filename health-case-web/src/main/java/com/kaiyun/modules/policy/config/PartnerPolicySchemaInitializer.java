package com.kaiyun.modules.policy.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
@ConditionalOnProperty(name = "app.partner-inbound.initialize-schema", matchIfMissing = true)
public class PartnerPolicySchemaInitializer implements ApplicationRunner {
    private final DataSource dataSource;

    public PartnerPolicySchemaInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** 在应用启动时创建合作保单来源表及外部用户标识绑定表。 */
    @Override
    public void run(ApplicationArguments args) {
        new ResourceDatabasePopulator(new ClassPathResource("db/policy/partner_policy.sql")).execute(dataSource);
    }
}
