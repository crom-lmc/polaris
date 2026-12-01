package com.laimengchao.sso.wiki;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 知识库服务：管理端 /api/wiki/** 走网关注入身份头 + @Permit；服务间 /internal/** 走内部令牌。 */
@MapperScan("com.laimengchao.sso.wiki.module.**.mapper")
@SpringBootApplication(scanBasePackages = {"com.laimengchao.sso.wiki", "com.laimengchao.sso.common"})
public class WikiApplication {

    public static void main(String[] args) {
        SpringApplication.run(WikiApplication.class, args);
    }
}
