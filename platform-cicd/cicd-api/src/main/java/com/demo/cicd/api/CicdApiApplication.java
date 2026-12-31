package com.demo.cicd.api;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * FlowDeploy 控制面启动应用（:8080）。
 */
@SpringBootApplication(scanBasePackages = "com.demo.cicd")
@MapperScan("com.demo.cicd.dao.mapper")
@EnableScheduling
public class CicdApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(CicdApiApplication.class, args);
    }
}
