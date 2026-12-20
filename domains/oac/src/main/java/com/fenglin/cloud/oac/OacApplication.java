package com.fenglin.cloud.oac;

import com.fenglin.cloud.common.config.EnableFlCommon;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableFlCommon
public class OacApplication {

    public static void main(String[] args) {
        SpringApplication.run(OacApplication.class, args);
    }
}
