package com.bnpp.pf.transformation.ratproxy.config.proxy;

import com.bnp.pf.transformation.commons.api.applicationbuilder.utils.SCALMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SCALMapperConfig {

    @Bean
    public SCALMapper createSCALMapper() {
        return new SCALMapper();
    }
}
