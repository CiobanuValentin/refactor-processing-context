// REFERINTA - cloud sedproxy (branch arval-process-context), transcris din poza din 14.12 (liniile 24-67).
// Nu se compileaza. Liniile taiate in poza: /* ...taiat */. Importurile si primele campuri nu erau vizibile.
package com.bnpp.pf.transformation.sedproxy.builder;

public class ApplicationBuilderPG {
    private final DNBMapper dnbMapper;
    private final SCALMapper scalMapper;
    private final BKRCKIMapper ckiMapper;
    private final RVDRMapper rvdrMapper;
    private final BKREVAMapper bkrevaMapper;
    private final BKRVISMapper bkrvisMapper;
    private final EventIndicatorMapper eventIndMapper;
    private final PartialDataFetcher fetcher;

    public Application buildApplication(String businessKey, String flowId, Application application, Signal errorMessage, AtomicInteger index, ProcessingCo/* ...taiat */) {

        log.debug("Building application Object started for business key {} and flow ID {}", businessKey, flowId);

        //SCAL Mapping
        scalMapper.mapScalPersonData(fetcher.getScalPersonData(businessKey, flowId, errorMessage, index, processingContext), application);
        scalMapper.mapScalPersonInitialData(fetcher.getScalPersonInitialData(businessKey, flowId, errorMessage, index, processingContext), application);
        scalMapper.mapScalEntityData(fetcher.getScalEntityData(businessKey, flowId, errorMessage, index, processingContext), application);

        //DNB Mapping
        dnbMapper.mapDNBData(fetcher.getDNBData(businessKey, flowId, errorMessage, index, processingContext), application);

        //CKI Mapping
        ckiMapper.mapCKIData(fetcher.getCkiData(businessKey, flowId, errorMessage, index, processingContext), application);

        //RVDR Mapping
        rvdrMapper.mapRVDRData(fetcher.getRVDRData(businessKey, flowId, errorMessage, index, processingContext), application);

        //BKR VIS Mapping
        bkrvisMapper.mapVISData(fetcher.getVisData(businessKey, flowId, errorMessage, index, processingContext), application);

        //BKR EVA Mapping
        bkrevaMapper.mapEVACompanyData(Collections.singletonList(fetcher.getEvaCompanyData(businessKey, flowId, errorMessage, index, processingContext)), /* ...taiat */);
        bkrevaMapper.mapEVAPersonData(fetcher.getEvaPersonData(businessKey, flowId, errorMessage, index, processingContext), application);

        //Event Indicator Mapping
        eventIndMapper.mapEventIndicatorData(fetcher.getEventIndicatorData(businessKey, flowId, errorMessage, index, processingContext), application);

        log.debug("Application object successfully built for business key {} and flow ID {}", businessKey, flowId);

        return application;
    }
}
