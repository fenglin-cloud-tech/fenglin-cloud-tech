package com.fenglin.cloud.cln;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.fenglin.cloud.common.config.EnableFlCommon;

/**
 * 丰麟云枢 · 临床域服务（fl-biz-cln）：医疗门诊闭环（EMPI、号源挂号、就诊、医嘱/EMR、医疗收费、医保结算）。
 *
 * <p>LIS/PACS 只保留申请与结果索引，不建检查检验主数据；第三方系统为 SoR。
 * 医疗收费与医保结算为本服务内置的 FIN 医疗扩展端点（/api/fin/medical/**），
 * MVP 阶段与 CLN 同库部署，便于门诊闭环与对账一致性。</p>
 */
@SpringBootApplication
@EnableFlCommon
public class ClnApplication {

    /**
     * 处理相关数据，入参依次为args 入参。
     *
     * @param args args 入参
     */
    public static void main(String[] args) {
        SpringApplication.run(ClnApplication.class, args);
    }
}
