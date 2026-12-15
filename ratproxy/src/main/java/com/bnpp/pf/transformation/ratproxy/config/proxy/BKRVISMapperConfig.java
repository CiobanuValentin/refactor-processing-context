package com.bnpp.pf.transformation.ratproxy.config.proxy;

import com.bnp.pf.transformation.commons.api.applicationbuilder.utils.BKRVISMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Neschimbat. Mapperul e folosit de ProxyResultMapperConfig (importat in PartialDataFetcherConfig).
@Configuration
public class BKRVISMapperConfig {

    @Bean
    public BKRVISMapper createBKRVISMapper() {
        return new BKRVISMapper();
    }
}
