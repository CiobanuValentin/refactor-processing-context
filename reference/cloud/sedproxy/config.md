# Cloud sedproxy (branch `arval-process-context`): configurare (poze din 14.12)

## `config/oauth2/RestClientConfig` (`@Data`, liniile 19-70)

```java
@Value("${pfspring.rest.clients.sed-apigee-endpoint.root-uri}")
private String baseUrl;
@Value("${pfspring.rest.clients.sed-arval-apigee-endpoint.root-uri}")
private String arvalBaseUrl;

@Bean
public RestClient createRestClientWithOauth2(final PfRestClientBuilderFactory restClientBuilderFactory,
                                             final OrderAwareRequestInterceptorInserter interceptorInserter,
                                             final OAuth2AuthorizedClientManager oauth2AuthorizedClientManager) {

    final RestClient.Builder restClientBuilder = restClientBuilderFactory.restClientBuilder("sed-apigee-endpoint").baseUrl(baseUrl);

    restClientBuilder.requestInterceptors(interceptorInserter
            .insertWithDefaultOrder(new RestClientAuthorizationHeaderInterceptor((HttpRequest request, byte[] body) -> {
                OAuth2AuthorizeRequest oauth2AuthorizeRequest = OAuth2AuthorizeRequest
                        .withClientRegistrationId("apigee-sedproxy-client-credentials")
                        .principal(Oauth2ClientAuthenticationUtils.ANONYMOUS_AUTHENTICATION)
                        .build();
                final String tokenForThisCall = oauth2AuthorizedClientManager.authorize(oauth2AuthorizeRequest).getAccessToken().getTokenValue();
                return AuthorizationHeaderHelper.bearerHeaderValueFromToken(tokenForThisCall);
            })));

    return restClientBuilder.build();
}

// createArvalRestClientWithOauth2(...): identic, cu clientId "sed-arval-apigee-endpoint" si baseUrl(arvalBaseUrl);
// aceeasi inregistrare OAuth2 "apigee-sedproxy-client-credentials".

@Bean
public RestClient createRestClient() { return RestClient.builder().build(); }   // clientul simplu, pentru apelurile catre celelalte proxy-uri
```

## `config/oauth2/Oauth2Config` (`@Configuration @Slf4j`)

```java
@Bean
public Oauth2RestOperationDispatchEntry apiManagerOauth2ServiceRestOperationDispatchEntry(
        final PfRestTemplateBuildHelper restTemplateBuildHelper,
        final Oauth2ClientRestOperationDispatchEntryPredicateBuilder clientDispatchEntryPredicateBuilder) {

    final RestTemplate oauthServiceRestTemplate = restTemplateBuildHelper.buildAndRegister("oauth-apigee-endpoint");

    return new Oauth2RestOperationDispatchEntry(clientDispatchEntryPredicateBuilder.clientProviderIdPredicate("api-manager"), oauthServiceRestTemplate);
}
```

## `config/PartialDataFetcherConfig`

```java
@Bean
public PartialDataFetcher createPartialDataFetcher(CollectError collectError,
                                                   ProxyDtoBuilder proxyDtoBuilder, ObjectMapper objectMapper,
                                                   @Qualifier("createRestClient") RestClient restClient) {
    return new PartialDataFetcherPG(collectError, proxyDtoBuilder, objectMapper, restClient);
}
```

## `config/ObjectMapperConfig`

```java
@Bean("sedObjectMapper")
public ObjectMapper sedObjectMapper() {
    return JsonMapper.builder()
            .findAndAddModules()
            .propertyNamingStrategy(PropertyNamingStrategies.LOWER_CAMEL_CASE)
            .build();
}
```

## `application-local.yml` (ce contează; gazdele interne și client-id-ul nu sunt transcrise)

| Cheie | Valoare |
|---|---|
| `spring.jpa.properties.hibernate.default_schema` | `sedproxy` |
| `spring.liquibase.change-log` | `classpath:db/changelog/db.changelog-master.xml` |
| `spring.security.oauth2.client.registration` | `apigee-sedproxy-client-credentials` (provider `api-manager`, `client_credentials`, `client_secret_basic`, scope `read, write`) |
| `pfspring.rest.clients` | `oauth-apigee-endpoint`, `sed-apigee-endpoint`, `sed-arval-apigee-endpoint` (fiecare cu `root-uri` și `healthcheck.disabled: true`) |
| `kafka.producers[0].topic` | `AP26136B311-PFBEL-GRANTING-EXPERTSYSTEMDESICIONTOPIC-DEV` (status) |
| `kafka.producers[1].topic` | `AP26136B311-PFBEL-GRANTING-ERRORTOPIC-DEV` |
| `kafka.producers[2].topic` | `ARVAL_APPLICATION_STATUS` |
| `kafka.consumers[0].topic` | `AP26136B314-PFBEL-GRANTING-CREDITAPPLICATIONFORSCORINGTOPIC-DEV`, grup `AP26136B314-PFBNL-GRANTING-API-GROUP` |
| `kafka.retries.max.attempts` / `interval` | `1` / `1000` |
| `proxy-name` | `SED` |
| `dnb` | `root-url` port 14008, `check-endpoint: "/companyCheck"`, `event-endpoint: "/companyEvent"` |
| `bkrcki` | `root-url` port 14006, `endpoint: "/checkCki"` |
| `scal` | `root-url` port 14002, `entity-endpoint: "/checkEntity"`, `personInitial-endpoint: "/checkPersonInitial"`, `person-endpoint: "/checkPerson"` |
| `rvdr` | `root-url` port 14010, `checkCredit-endpoint: "/checkCredit"` |
| `bkreva` | `root-url` port 14011, `company-endpoint: "/getEvaCompany"`, `person-endpoint: "/getEvaPerson"` |
| `bkrvis` | `root-url` port 14012, `credit-endpoint: "/getVisEntity"` |
| `server.port` | `14004` |
| `sed-backend.path` | `"/expertise"` |

Migrări Liquibase: `20260507-001-sed-create_schema_...`, `20260507-002-sed-create_sequence...`, `20260513-003-sed-change_businessKey_data_type.sql`, `20260515-004-sed-change_hasError_data_type.sql`.

De reținut la migrare: `bkrvis.credit-endpoint` e încă `/getVisEntity` (vis migrat expune `/getVisEntities`); nu există nicio secțiune pentru rat.
