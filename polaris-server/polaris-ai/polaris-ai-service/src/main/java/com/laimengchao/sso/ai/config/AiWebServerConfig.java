package com.laimengchao.sso.ai.config;

import org.apache.catalina.connector.Connector;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * EHR 等权限较多的业务应用 JWT 可达 6KB+，经网关注入账号头后总请求头易超过 Tomcat 默认 8KB。
 * 直接对 Connector 设置上限，避免从业务应用调 /api/ai/** 时返回 HTTP 400。
 */
@Configuration
public class AiWebServerConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> aiLargeHeaderCustomizer() {
        return factory -> factory.addConnectorCustomizers((Connector connector) -> {
            connector.setProperty("maxHttpRequestHeaderSize", "32768");
            connector.setProperty("maxHttpResponseHeaderSize", "32768");
            connector.setProperty("maxHttpHeaderSize", "32768");
        });
    }
}
