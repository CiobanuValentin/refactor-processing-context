package com.bnpp.pf.transformation.ratproxy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

// Neschimbat. Clasele din common-api nu sunt scanate (doar repo/entity); bean-urile lor sunt in config.
@EnableAspectJAutoProxy(proxyTargetClass = true)
@SpringBootApplication(scanBasePackages = {"org.springframework.util",
        "com.bnpp.pf.transformation.ratproxy"})
@EnableJpaAuditing
@EnableJpaRepositories({"com.bnpp.pf.transformation.ratproxy.repository",
        "com.bnp.pf.transformation.commons.api.generalproxyobs.repo"})
@EntityScan({"com.bnpp.pf.transformation.ratproxy.entity",
        "com.bnp.pf.transformation.commons.api.generalproxyobs.entity"})
public class RATProxyApplication {

    public static void main(String[] args) {
        SpringApplication.run(RATProxyApplication.class, args);

    }

}
