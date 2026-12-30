package com.fenglin.cloud.hcm;

import com.fenglin.cloud.common.config.EnableFlCommon;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableFlCommon
public class HcmApplication {

    public static void main(String[] args) {
        SpringApplication.run(HcmApplication.class, args);
    }
}
