// REFERINTA - cloud sedproxy (branch arval-process-context), transcris din pozele din 14.12 (complet).
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnpp.pf.transformation.sedproxy.client;

@Service
@Slf4j
public class RestExternalService {

    private final RestClient restClient;
    private final RestClient arvalRestClient;
    private final ObjectMapper sedObjectMapper;

    @Value("${sed-backend.path}")
    private String uri;

    public RestExternalService(@Qualifier("createRestClientWithOauth2") RestClient restClient,
                               @Qualifier("createArvalRestClientWithOauth2") RestClient arvalRestClient,
                               @Qualifier("sedObjectMapper") ObjectMapper sedObjectMapper) {
        this.restClient = restClient;
        this.arvalRestClient = arvalRestClient;
        this.sedObjectMapper = sedObjectMapper;
    }

    public ExpertiseReturn expertise(ExpertiseData expertiseData, String flowId) {
        log.info("calling external service....");
        log.info("Object mapper class: {}", sedObjectMapper.getClass().getName());
        log.info("Naming strategy: {}", sedObjectMapper.getSerializationConfig().getPropertyNamingStrategy());

        sedObjectMapper.getSerializationConfig()
                .introspect(sedObjectMapper.constructType(ExpertiseData.class))
                .findProperties()
                .forEach(p -> log.info("Property: {} - {}",
                        p.getInternalName(),
                        p.getName()));

        log.info("MixIn for ExpertiseData: {}", sedObjectMapper.findMixInClassFor(ExpertiseData.class));
        log.info("MixIn for ExpertiseInformation: {}", sedObjectMapper.findMixInClassFor(ExpertiseInformation.class));

        String requestBody = StringUtils.EMPTY;
        try {
            requestBody = sedObjectMapper.writeValueAsString(expertiseData);
            log.info("external service will be called with the request: {}", requestBody.replaceAll("\\R", " "));
        } catch (JsonProcessingException e) {
            log.error("Could not serialize SED request for logging {}", e.getMessage());
        }

        if (flowId.startsWith(ARVAL_NL_FLOW_ID_PREFIX)) {
            return callArvalExpertise(requestBody);
        }

        return restClient.post()
                .uri(uri)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(requestBody)
                .exchange((request, response) -> {
                    String responseBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);

                    log.info("SED response status: {}", response.getStatusCode());
                    log.info("SED response is: {}", responseBody.replaceAll("\\R", " "));

                    if (response.getStatusCode().is4xxClientError()) {
                        return ExpertiseReturn.builder().error(true).build();
                    }

                    return sedObjectMapper.readValue(responseBody, ExpertiseReturn.class);
                });
    }

    public String ping() {
        return restClient.get()
                .uri("/ping")
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .exchange((request, response) -> LocalDateTime.now().toString());
    }

    private ExpertiseReturn callArvalExpertise(String requestBody) {
        return arvalRestClient.post()
                .uri(uri)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(requestBody)
                .exchange((request, response) -> {
                    String responseBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);

                    log.info("SED response for arval status: {}", response.getStatusCode());
                    log.info("SED response for arval is: {}", responseBody.replaceAll("\\R", " "));

                    if (response.getStatusCode().is4xxClientError()) {
                        return ExpertiseReturn.builder().error(true).build();
                    }

                    return sedObjectMapper.readValue(responseBody, ExpertiseReturn.class);
                });
    }
}

// controller/SedController (complet):
// @RestController @RequiredArgsConstructor
// public class SedController {
//     private final RestExternalService restExternalService;
//     @GetMapping("/ping")
//     public String ping() { return restExternalService.ping(); }
// }
