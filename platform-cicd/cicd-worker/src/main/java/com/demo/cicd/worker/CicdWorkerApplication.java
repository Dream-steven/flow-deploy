package com.demo.cicd.worker;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * FlowDeploy 执行面启动应用（:8081，可多副本）。
 */
@SpringBootApplication(scanBasePackages = "com.demo.cicd")
@MapperScan("com.demo.cicd.dao.mapper")
@EnableScheduling
public class CicdWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CicdWorkerApplication.class, args);
    }
}
