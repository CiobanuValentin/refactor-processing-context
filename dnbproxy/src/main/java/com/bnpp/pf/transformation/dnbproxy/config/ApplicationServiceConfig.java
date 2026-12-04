package com.bnpp.pf.transformation.dnbproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.ApplicationRequestRepository;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import org.modelmapper.ModelMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Neschimbat: ApplicationService din common-api nou are acelasi constructor (ModelMapper, ApplicationRequestRepository).
 * arg applicationRequestRepo will not impact your functionality, even if intellij has marked it with red because you have
 * EnableJpaRepositories annotation in DNBProxyApplication
 */
@Configuration
public class ApplicationServiceConfig {

    @Bean
    public ApplicationService createApplicationService(ModelMapper modelMapper, ApplicationRequestRepository applicationRequestRepo) {
        return new ApplicationService(modelMapper, applicationRequestRepo);
    }
}
