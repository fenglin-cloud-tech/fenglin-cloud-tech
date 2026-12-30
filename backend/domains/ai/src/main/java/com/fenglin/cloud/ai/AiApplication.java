package com.fenglin.cloud.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.fenglin.cloud.common.config.EnableFlCommon;

/**
 * 丰麟云数据·智能预测与 AI 应用（FL-DAI-04）服务入口。
 * 预测、风险预警、智能审单与受限问答四类能力，推理由本地统计/规则适配层实现。
 */
@SpringBootApplication
@EnableFlCommon
public class AiApplication {

    /**
     * 处理相关数据，入参依次为args 入参。
     *
     * @param args args 入参
     */
    public static void main(String[] args) {
        SpringApplication.run(AiApplication.class, args);
    }
}
