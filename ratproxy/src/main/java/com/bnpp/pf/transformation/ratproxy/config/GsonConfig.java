package com.bnpp.pf.transformation.ratproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson.GsonInstance;
import com.google.gson.Gson;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GsonConfig {

    @Bean
    public Gson gson() {
        return GsonInstance.createGson();
    }
}
