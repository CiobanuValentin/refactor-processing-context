// REFERINTA - cod existent (cloud, bkrckiproxy, branch arval), transcris din pozele din 08.12.
package com.bnpp.pf.transformation.ckiproxy.internalfetcher;

import com.bnp.pf.transformation.commons.api.applicationbuilder.dto.CheckCkiPersonDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.ProxyDtoBuilder;
import com.bnpp.pf.transformation.ckiproxy.service.MappingService;

@Slf4j
@Component
@RequiredArgsConstructor
public class CkiFetcher {

    private final MappingService mappingService;
    private final ProxyDtoBuilder proxyDtoBuilder;

    public CheckCkiPersonDto getCkiData(String businessKey, String flowId) {
        AtomicReference<CheckCkiPersonDto> checkCkiPersonDtoAtomic = new AtomicReference<>();
        Optional.ofNullable(mappingService.fetchCheckCkiRequestAndResponse(businessKey, flowId))
                .ifPresentOrElse(generalProxyObsDtoPresent -> checkCkiPersonDtoAtomic.set(proxyDtoBuilder.buildCheckCkiPersonDto(generalProxyObsDtoPresent)),
                        () -> checkCkiPersonDtoAtomic.set(new CheckCkiPersonDto()));

        return checkCkiPersonDtoAtomic.get();
    }
}

// config/ProxyDtoBuilderConfig: @Configuration cu @Bean public ProxyDtoBuilder createProxyDtoBuilder() { return new ProxyDtoBuilder(); }
//
// common-api, ProxyDtoBuilder.buildCheckCkiPersonDto(GeneralProxyObsDto dto):
//   request  = gson.fromJson(dto.getSingleBkrRequestJson(), SingleBkrRequest.class)
//   response = raspunsul null / "{}" / CURLY_BRACES -> new SingleBkrResponse(); altfel gson.fromJson(..., SingleBkrResponse.class)
//   errors   = gson.fromJson(dto.getErrorHandlerJson(), ErrorHandler.class)
//   requestId = String.valueOf(dto.getId()); flowId; creation; businessKey
//
// sedproxy (branch arval-process-context), kafka/KafkaPublisher.arvalPublishToKafka: aceeasi logica + 
// eliminateBackslashFromBnpOutputMessage; NU pune "data" pentru scope sed_data.
