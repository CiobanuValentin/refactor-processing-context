// REFERINTA - cloud sedproxy (branch arval-process-context), transcris din poza din 14.12. PARTIAL: liniile 34-75.
// Nu se compileaza. Importurile nu erau vizibile.
package com.bnpp.pf.transformation.sedproxy.service;

@Service
@Slf4j
@RequiredArgsConstructor
public class SedProcessorService {

    private final BnpOutputMessageRepository bnpOutputMessageRepository;
    private final CheckExpertiseRepository checkExpertiseRepository;
    private final CollectError collectError;
    private final ModelMapper modelMapper;
    private final SedMappingService sedMappingService;
    private final RestExternalService restExternalService;

    private final Gson gson = GsonInstance.createGson();

    public void processor(Application application, String flowId, AtomicInteger index, Signal errorMessage, ProcessingContext processingContext) {
        GeneralProxyObsDto generalProxyObsDto = new GeneralProxyObsDto();
        generalProxyObsDto.setBusinessKey(application.getBusinessKey());
        generalProxyObsDto.setFlowId(flowId);
        BnpOutputMessageDto bnpOutputMessageDto;

        if (areParametersProvided(application)) {
            final ExpertiseData expertiseData = sedMappingService.mapApplicationToExpertise(application, flowId);
            generalProxyObsDto.setExpertiseRequestJson(gson.toJson(expertiseData));

            ExpertiseReturn expertiseReturn;
            ScoringResult scoringResult = new ScoringResult();

            try {
                expertiseReturn = restExternalService.expertise(expertiseData, flowId);
                log.info("ExpertiseReturn : {}", expertiseReturn);

                if (expertiseReturn.isError()) {
                    String message = expertiseReturn.getErrorMessage();
                    log.error(message);
                    collectError.addError(processingContext, String.valueOf(HttpStatus.BAD_REQUEST.value()), message);
                    processingContext.getErrorMap().put(ERROR_MESSAGE + index.getAndIncrement(), message);
                    collectError.addErrorSignal(processingContext, errorMessage);
                    throw new RestClientException(expertiseReturn.getErrorMessage());
                } else {
                    bnpOutputMessageDto = sedMappingService.mapExpertiseReturnToBnpOutputMessage(expertiseReturn, application.getBusinessKey(), "Expert System Full Check");

                    final var riskAssessments = application.getLoan().getRiskAssessments();
                    /* ...de la linia 76 nevazut */
                }
            }
        }
    }
}
