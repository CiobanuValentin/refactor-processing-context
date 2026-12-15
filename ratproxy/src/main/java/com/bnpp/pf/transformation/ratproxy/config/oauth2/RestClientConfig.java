package com.bnpp.pf.transformation.ratproxy.config.oauth2;

import com.bnpp.pf.pfspring.core.http.AuthorizationHeaderHelper;
import com.bnpp.pf.pfspring.rest.client.restclient.PfRestClientBuilderFactory;
import com.bnpp.pf.pfspring.rest.client.restclient.interceptor.OrderAwareRequestInterceptorInserter;
import com.bnpp.pf.pfspring.rest.client.restclient.interceptor.RestClientAuthorizationHeaderInterceptor;
import com.bnpp.pf.pfspring.security.oauth2.client.utils.Oauth2ClientAuthenticationUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.web.client.RestClient;

// Neschimbat. createRestClientWithOauth2 e pentru CloverLeaf; createRestClient (fara oauth2) e folosit de ProxyResultsFetcher.
@Configuration
@Slf4j
@Data
public class RestClientConfig {
    @Value("${pfspring.rest.clients.rat-apigee-endpoint.root-uri}")
    private String baseUrl;

    @Bean
    public RestClient createRestClientWithOauth2(final PfRestClientBuilderFactory restClientBuilderFactory,
                                                 final OrderAwareRequestInterceptorInserter interceptorInserter,
                                                 final OAuth2AuthorizedClientManager oauth2AuthorizedClientManager) {

        final RestClient.Builder restClientBuilder = restClientBuilderFactory.restClientBuilder("rat-apigee-endpoint").baseUrl(baseUrl);

        restClientBuilder.requestInterceptors(interceptorInserter
                .insertWithDefaultOrder(new RestClientAuthorizationHeaderInterceptor((request, body) -> {
                    OAuth2AuthorizeRequest oauth2AuthorizeRequest = OAuth2AuthorizeRequest
                            .withClientRegistrationId("apigee-ratproxy-client-registration")
                            .principal(Oauth2ClientAuthenticationUtils.ANONYMOUS_AUTHENTICATION)
                            .build();
                    final String tokenForThisCall = oauth2AuthorizedClientManager.authorize(oauth2AuthorizeRequest).getAccessToken().getTokenValue();
                    return AuthorizationHeaderHelper.bearerHeaderValueFromToken(tokenForThisCall);
                })));

        return restClientBuilder.build();
    }

    @Bean
    public RestClient createRestClient() {
        return RestClient.builder().build();
    }
}
