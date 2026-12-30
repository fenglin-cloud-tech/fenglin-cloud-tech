package com.fenglin.cloud.fin;

import com.fenglin.cloud.common.config.EnableFlCommon;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableFlCommon
public class FinApplication {

    public static void main(String[] args) {
        SpringApplication.run(FinApplication.class, args);
    }
}
