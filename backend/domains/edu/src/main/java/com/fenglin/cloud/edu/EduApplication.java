package com.fenglin.cloud.edu;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.fenglin.cloud.common.config.EnableFlCommon;

/**
 * 丰麟云枢 · 教育域服务（fl-biz-edu）：招生录取（EDU-V03）、学籍异动（EDU-V02）、
 * 教务排课与考务（EDU-V01）、教育收费与退费（FIN-V02）。
 *
 * <p>教育收费按 PRD 属 FIN 扩展包；MVP 阶段与 EDU 同库部署（表前缀 {@code fin_edu_}、
 * 路径保持 {@code /api/fin/education/**}），后续可无缝拆分到 {@code fl-biz-fin}。</p>
 */
@SpringBootApplication
@EnableFlCommon
public class EduApplication {

    /**
     * 处理相关数据，入参依次为args 入参。
     *
     * @param args args 入参
     */
    public static void main(String[] args) {
        SpringApplication.run(EduApplication.class, args);
    }
}
