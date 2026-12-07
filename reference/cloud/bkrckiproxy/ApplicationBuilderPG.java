// REFERINTA - cod existent (cloud, bkrckiproxy, branch arval), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile; liniile taiate: /* ...taiat */.
// DE STERS la migrare: cki nu este agregator (decizia lui Valentin, 07.12).
package com.bnpp.pf.transformation.ckiproxy.builder;

@Component
@RequiredArgsConstructor
@Slf4j
public class ApplicationBuilderPG {

    private final DNBMapper dnbMapper;
    private final SCALMapper scalMapper;
    private final BKRCKIMapper ckiMapper;
    private final RVDRMapper rvdrMapper;
    private final BKREVAMapper bkrevaMapper;
    private final BKRVISMapper bkrvisMapper;
    private final EventIndicatorMapper eventIndMapper;
    private final PartialDataFetcher fetcher;
    private final CkiFetcher ckiFetcher;

    public Application buildApplication(ProcessingContext processingContext, String businessKey, String flowId, Application application, Signal errorMessage, Atomi/* ...taiat */) {

        log.debug("Building application Object started for business key {} and flow ID {}", businessKey, flowId);

        //SCAL Mapping
        scalMapper.mapScalPersonData(fetcher.getScalPersonData(businessKey, flowId, errorMessage, index, processingContext), application);
        scalMapper.mapScalPersonInitialData(fetcher.getScalPersonInitialData(businessKey, flowId, errorMessage, index, processingContext), application);
        scalMapper.mapScalEntityData(fetcher.getScalEntityData(businessKey, flowId, errorMessage, index, processingContext), application);

        //DNB Mapping
        dnbMapper.mapDNBData(fetcher.getDNBData(businessKey, flowId, errorMessage, index, processingContext), application);

        //CKI Mapping
        ckiMapper.mapCKIData(ckiFetcher.getCkiData(businessKey, flowId), application);

        //RVDR Mapping
        rvdrMapper.mapRVDRData(fetcher.getRVDRData(businessKey, flowId, errorMessage, index, processingContext), application);

        //BKR VIS Mapping
        bkrvisMapper.mapVISData(fetcher.getVisData(businessKey, flowId, errorMessage, index, processingContext), application);

        //BKR EVA Mapping
        bkrevaMapper.mapEVACompanyData(Collections.singletonList(fetcher.getEvaCompanyData(businessKey, flowId, errorMessage, index, processingContext)), application);
        bkrevaMapper.mapEVAPersonData(fetcher.getEvaPersonData(businessKey, flowId, errorMessage, index, processingContext), application);

        //Event Indicator Mapping
        eventIndMapper.mapEventIndicatorData(fetcher.getEventIndicatorData(businessKey, flowId, errorMessage, index, processingContext), application);

        log.debug("Application object successfully built for business key {} and flow ID {}", businessKey, flowId);

        return application;
    }
}
