package com.bnpp.pf.transformation.dnbproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.dnbproxy.service.MappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller used in RAT proxy for fetching data
 *
 * Intoarce toate randurile salvate pentru businessKey si flowId (unul pentru fiecare companie verificata),
 * cel mai nou primul; inainte intorcea doar ultimul. Caile raman aceleasi (ProxySource.DNB / EVENT_INDICATOR din common).
 */
@RestController
@RequiredArgsConstructor
public class DnbController {
    private final MappingService mappingService;

    @GetMapping("/companyCheck")
    public List<GeneralProxyObsDto> getCompanyChecks(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCompanyChecks(businessKey, flowId);
    }

    @GetMapping("/companyEvent")
    public List<GeneralProxyObsDto> getCompanyEvents(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCompanyEvents(businessKey, flowId);
    }
}
