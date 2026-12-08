// REFERINTA - cod existent (proiectul arvalnl, branch master), transcris din pozele din 08.12.
// Consumatorul topicului ARVAL_APPLICATION_STATUS: arata ce asteapta Arval de la proxy-uri.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnpp.pf.be.acgroup.arvalnl.service.kafka;

@Slf4j
@Service
public class ArvalApplicationStatusListener {
    private static final String APPLICATION_DATA_SCOPE = "application_data";
    private static final String SED_DATA_SCOPE = "sed_data";
    private static final String BKR_CKI_DATA_SCOPE = "bkr_cki_data";
    private static final String SCOPE_KEY = "scope";
    private static final String DATA_KEY = "data";

    private final ApplicationManagementService applicationManagementService;
    private final OrchestrationMessageKafkaDispatcher orchestrationMessageKafkaDispatcher;

    /* ...constructor */

    @KafkaListener(topics = "#{@kafkaTopicsProperties.topics['arval-application-status']}")
    public void consume(ArvalOrchestrationMessage orchestrationMessage) {
        log.info("Received orchestration message {} ", orchestrationMessage);
        ArvalSignal data = orchestrationMessage.getData();
        String businessKey = convertToString(data.getBusinessKey());
        String flowId = convertToString(data.getFlowId());
        String scope = getProperty(data.getProperties(), SCOPE_KEY);

        // STATUS nu este citit deloc; fara scope mesajul este ignorat.
        if (scope != null) {
            switch (scope) {
                case APPLICATION_DATA_SCOPE -> handleApplicationData(businessKey, flowId);
                case SED_DATA_SCOPE -> handleSedData(businessKey, flowId, data);
                case BKR_CKI_DATA_SCOPE -> handleBkrCkiData(businessKey, flowId, data);
                default -> log.error("Unknown scope received {}", scope);
            }
        }
    }

    private void handleApplicationData(String businessKey, String flowId) {
        log.info("Received application data processed by proxy obs confirmation");
        if (businessKey == null || flowId == null) {
            log.error("Could not initiate Camunda flow. Invalid businessKey/flowId received");
        } else {
            ApplicationEntity applicationEntity = applicationManagementService.getApplication(businessKey, flowId);
            if (applicationEntity == null) {
                log.error("Could not initiate Camunda flow. Application does not exist for business key {} and flow id {}", businessKey, flowId);
            } else {
                orchestrationMessageKafkaDispatcher.initiateCamundaFlow(applicationEntity);
            }
        }
    }

    private void handleBkrCkiData(String businessKey, String flowId, ArvalSignal data) {
        log.info("60 - bkrcki data received  fom proxy obs (ARVAL_APPLICATION_STATUS)");
        if (businessKey == null || flowId == null) {
            log.error("Could not process BKR CKI data . Invalid businessKey/flowId received");
        } else {
            String bkrCkiData = getProperty(data.getProperties(), DATA_KEY);
            List<CheckCkiPersonDto> checkCkiPersonDtoList = JsonUtil.deserialize(bkrCkiData, new TypeReference<>() {});
            applicationManagementService.persistBkrCkiData(businessKey, flowId, checkCkiPersonDtoList);
        }
    }

    private void handleSedData(String businessKey, String flowId, ArvalSignal data) {
        log.info("80 - sed data received from proxy obs (ARVAL_APPLICATION_STATUS)");
        if (businessKey == null || flowId == null) {
            log.error("Could not process SED data . Invalid businessKey/flowId received");
        } else {
            String sedData = getProperty(data.getProperties(), DATA_KEY);
            List<CheckSedExpertiseDto> sedExpertiseDtoList = JsonUtil.deserialize(sedData, new TypeReference<>() {});
            applicationManagementService.persistSedData(businessKey, flowId, sedExpertiseDtoList);
        }
    }

    private static String getProperty(Map<CharSequence, CharSequence> properties, String key) {
        return properties.entrySet().stream()
                .filter(entry -> entry.getKey().toString().equals(key))
                .map(Map.Entry::getValue)
                .findFirst().map(Util::convertToString)
                .orElse(null);
    }
}

// CamundaResponseListener (acelasi pachet), pe topicul 'decision-credit-information', OrchestrationMessage:
//  - ignora mesajele al caror flowId nu incepe cu ${sender.prefix} ("Signal not intended for Arval NL process");
//  - command "error": logheaza erorile (trateaza doar Error_message_1 care incepe cu "timeout", cod 408);
//  - altfel: sendDecisionService.sendDecision(businessKey, flowId).
// Deci esecurile din flow ajung la Arval prin Camunda, nu prin ARVAL_APPLICATION_STATUS.

// ---- Adaugat din pozele din 08.12 (seara) ----
// Importuri: com.bnpp.pf.be.acgroup.arvalnl.common.applicationbuilder.dto.{CheckCkiPersonDto, CheckSedExpertiseDto}
// (dintr-un jar), com.bnpp.pf.be.acgroup.arvalnl.util.JsonUtil, com.fasterxml.jackson.core.type.TypeReference.
//
// CheckCkiPersonDto (Arval): @Getter @Setter @ToString(callSuper = true)
//   public class CheckCkiPersonDto extends RequestAndResponseBase {
//       private SingleBkrRequest request;      // urn.bkr.wsdl.cki
//       private SingleBkrResponse response;
//   }
// Aceeasi forma ca com.bnp.pf.transformation.commons.api.applicationbuilder.dto.CheckCkiPersonDto din common-api
// (acolo are in plus @Builder, @NoArgsConstructor, @AllArgsConstructor).
//
// JsonUtil (Arval): Jackson
//   JsonMapper.builder()
//       .defaultPropertyInclusion(JsonInclude.Value.construct(NON_NULL, NON_NULL))
//       .addModule(new JavaTimeModule())
//       .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
//       .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false)
//       .build();
//   deserialize(json, typeReference): readValue; la JsonProcessingException -> ApplicationStepParseException.
//
// ApplicationManagementService.persistBkrCkiData(businessKey, flowId, list): cauta aplicatia; daca pasul CODE70
// exista deja, sare ("Skipping processing"); altfel createApplicationStep(CODE70, applicationEntity, list).
// persistSedData: la fel, cu CODE90.
