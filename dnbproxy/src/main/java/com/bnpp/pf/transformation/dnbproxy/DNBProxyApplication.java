package com.bnpp.pf.transformation.dnbproxy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

// Neschimbat. Clasele din common-api nu sunt scanate (doar repo/entity); bean-urile lor sunt in config.
@SpringBootApplication(scanBasePackages = {"org.springframework.util",
        "com.bnpp.pf.transformation.dnbproxy"})
@EnableJpaAuditing
@EnableJpaRepositories({"com.bnpp.pf.transformation.dnbproxy.repository",
        "com.bnp.pf.transformation.commons.api.generalproxyobs.repo"})
@EntityScan({"com.bnpp.pf.transformation.dnbproxy.entity",
        "com.bnp.pf.transformation.commons.api.generalproxyobs.entity"})
public class DNBProxyApplication {
    public static void main(String[] args) {
        SpringApplication.run(DNBProxyApplication.class, args);
    }
}
