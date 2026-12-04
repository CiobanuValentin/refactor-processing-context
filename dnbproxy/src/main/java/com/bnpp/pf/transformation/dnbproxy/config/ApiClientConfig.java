package com.bnpp.pf.transformation.dnbproxy.config;

import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.ApiClient;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.restclient.WrapperControllerV2Api;
import com.bnpp.pf.pfspring.rest.client.restclient.PfRestClientBuilderFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Neschimbat. Inlocuieste @PostConstruct setApiClientUrl() din MappingService legacy (dnb.baseUrl).
@Configuration
public class ApiClientConfig {

    @Value("${pfspring.rest.clients.dnb-backend-endpoint.root-uri}")
    private String dnbBackendEndpointRootUri;

    @Bean
    public ApiClient createApiClient(final PfRestClientBuilderFactory restClientBuilderFactory) {
        ApiClient apiClient = new ApiClient(restClientBuilderFactory.restClient("dnb-backend-endpoint"));
        apiClient.setBasePath(dnbBackendEndpointRootUri);
        return apiClient;
    }

    @Bean
    public WrapperControllerV2Api createWrapperControllerV2Api(ApiClient createApiClient) {
        return new WrapperControllerV2Api(createApiClient);
    }
}
