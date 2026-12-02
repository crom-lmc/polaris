package com.laimengchao.sso.service;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 服务台服务：管理端 /api/service/** 走网关注入身份头 + @Permit；服务间 /internal/** 走内部令牌。 */
@MapperScan("com.laimengchao.sso.service.module.**.mapper")
@SpringBootApplication(scanBasePackages = {"com.laimengchao.sso.service", "com.laimengchao.sso.common"})
public class ServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServiceApplication.class, args);
    }
}
