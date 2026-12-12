package com.janis.komornikgpt.config;

import org.apache.catalina.connector.Connector;
import org.apache.tomcat.util.descriptor.web.SecurityCollection;
import org.apache.tomcat.util.descriptor.web.SecurityConstraint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.tomcat.TomcatWebServerFactory;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("prod")
public class HttpsRedirectConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> servletContainer(
            @Value("${server.port:443}") int httpsPort) {
        return server -> {
            server.addAdditionalConnectors(createHttpConnector(httpsPort));
            server.addContextCustomizers(context -> {
                SecurityCollection allPaths = new SecurityCollection();
                allPaths.addPattern("/*");
                SecurityConstraint httpsOnly = new SecurityConstraint();
                httpsOnly.setUserConstraint("CONFIDENTIAL");
                httpsOnly.addCollection(allPaths);
                context.addConstraint(httpsOnly);
            });
        };
    }

    private Connector createHttpConnector(int httpsPort) {
        Connector connector = new Connector(TomcatWebServerFactory.DEFAULT_PROTOCOL);
        connector.setScheme("http");
        connector.setPort(80);
        connector.setSecure(false);
        connector.setRedirectPort(httpsPort);
        return connector;
    }
}
