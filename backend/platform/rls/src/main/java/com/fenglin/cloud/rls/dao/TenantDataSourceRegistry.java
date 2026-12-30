package com.fenglin.cloud.rls.dao;

import java.sql.SQLException;
import javax.sql.DataSource;

import com.fenglin.cloud.rls.dto.TenantRoute;

/**
 * L2/L3 独立实例数据源注册表。按 {@code instance/cluster} 复用连接池，
 * 而非按租户创建（设计 04 §8.1：上限 50 个、空闲 30 分钟释放）。
 */
public interface TenantDataSourceRegistry {

    /**
     * 解析独立实例数据源；共享形态（L0/L1）不应调用。
     */
    DataSource resolve(TenantRoute route) throws SQLException;
}
