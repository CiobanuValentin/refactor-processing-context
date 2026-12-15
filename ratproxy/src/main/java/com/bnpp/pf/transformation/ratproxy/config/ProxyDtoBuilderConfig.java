package com.bnpp.pf.transformation.ratproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.ProxyDtoBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Neschimbat. ProxyResultMapperConfig din common are nevoie de el.
@Configuration
public class ProxyDtoBuilderConfig {

    @Bean
    public ProxyDtoBuilder createProxyDtoBuilder() {
        return new ProxyDtoBuilder();
    }
}
