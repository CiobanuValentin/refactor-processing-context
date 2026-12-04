package com.bnpp.pf.transformation.dnbproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.GeneralProxyObsCacheRepository;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import org.modelmapper.ModelMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Neschimbat.
@Configuration
public class CachingServiceConfig {

    @Bean
    public CachingService createCachingService(ModelMapper modelMapper, GeneralProxyObsCacheRepository generalProxyObsCacheRepository) {
        return new CachingService(modelMapper, generalProxyObsCacheRepository);
    }
}
