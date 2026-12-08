package com.fenglin.common.mybatis;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import javax.sql.DataSource;

@AutoConfiguration
@ConditionalOnClass(SqlSessionFactory.class)
public class MybatisTenantAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public TenantRlsInterceptor tenantRlsInterceptor() {
        return new TenantRlsInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.POSTGRE_SQL));
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        return interceptor;
    }

    @Bean
    @ConditionalOnMissingBean
    public DatabaseIdentityGuard databaseIdentityGuard(DataSource dataSource, Environment environment) {
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        boolean enabled = environment.getProperty("fenglin.db.identity-check.enabled", Boolean.class, false);
        boolean failFast = environment.getProperty("fenglin.db.identity-check.fail-fast", Boolean.class, false);
        return new DatabaseIdentityGuard(dataSource, enabled, failFast, production);
    }
}
