package com.laimengchao.sso.ai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** AI 助手服务：/api/ai/** 走网关注入身份头 + @Permit；/internal/** 走内部令牌。 */
@MapperScan("com.laimengchao.sso.ai.module.**.mapper")
@EnableScheduling
@SpringBootApplication(scanBasePackages = {"com.laimengchao.sso.ai", "com.laimengchao.sso.common"})
public class AiApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiApplication.class, args);
    }
}
