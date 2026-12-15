package com.bnpp.pf.transformation.ratproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson.GsonInstance;
import com.google.gson.Gson;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Nou. In cloud, RatMappingService si RatNullOrEmptyCheckService isi creau singure Gson-ul (GsonInstance.createGson()); acum e bean, ca la scal,
 * ca sa poata fi inlocuit in teste. Aceeasi instanta ca inainte.
 */
@Configuration
public class GsonConfig {

    @Bean
    public Gson gson() {
        return GsonInstance.createGson();
    }
}
