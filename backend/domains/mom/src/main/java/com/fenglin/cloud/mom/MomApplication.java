package com.fenglin.cloud.mom;

import com.fenglin.cloud.common.config.EnableFlCommon;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableFlCommon
public class MomApplication {

    public static void main(String[] args) {
        SpringApplication.run(MomApplication.class, args);
    }
}
