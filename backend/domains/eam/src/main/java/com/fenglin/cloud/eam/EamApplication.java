package com.fenglin.cloud.eam;

import com.fenglin.cloud.common.config.EnableFlCommon;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableFlCommon
public class EamApplication {

    public static void main(String[] args) {
        SpringApplication.run(EamApplication.class, args);
    }
}
