package com.kaiyun.modules.policy.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

@Configuration
public class PolicyChangeSchemaConfig {
    /** 创建保单变更申请表。 */
    @Bean
    @ConditionalOnProperty(name = "app.policy.initialize-schema", matchIfMissing = true)
    ApplicationRunner initializePolicyChanges(DataSource dataSource) {
        return args -> new ResourceDatabasePopulator(
                new ClassPathResource("db/policy/policy_change_request.sql")).execute(dataSource);
    }
}
