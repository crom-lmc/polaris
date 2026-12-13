package com.laimengchao.sso.asset;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 资产中心服务：管理端 /api/asset/** 走网关注入身份头 + @Permit；服务间 /internal/** 走内部令牌。 */
@MapperScan("com.laimengchao.sso.asset.module.**.mapper")
@EnableScheduling
@SpringBootApplication(scanBasePackages = {"com.laimengchao.sso.asset", "com.laimengchao.sso.common"})
public class AssetApplication {

    public static void main(String[] args) {
        SpringApplication.run(AssetApplication.class, args);
    }
}
