package com.bnp.pf.transformation.scalproxy.config.general;

import org.modelmapper.ModelMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// TODO: importurile erau restranse in poza; pachetele de mai jos sunt cele din vis - pastreaza-le pe cele actuale.
import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.GeneralProxyObsCacheRepository;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;

// Neschimbat.
@Configuration
public class CachingServiceConfig {
    @Bean
    public CachingService createCachingService(ModelMapper modelMapper, GeneralProxyObsCacheRepository generalProxyObsCacheRepository) {
        return new CachingService(modelMapper, generalProxyObsCacheRepository);
    }
}
