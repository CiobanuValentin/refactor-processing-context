package com.bnp.pf.transformation.evaproxy.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.evaproxy.service.MappingService;

/**
 * Controller used in RAT proxy for fetching data
 *
 * Intoarce toate randurile (unul pentru fiecare client / companie verificata), ca in legacy; inainte intorcea doar
 * ultimul. Caile raman /getEvaPerson si /getEvaCompany, deci bkreva.person-endpoint si bkreva.company-endpoint din
 * agregatoare nu se schimba.
 */
@RestController
@RequiredArgsConstructor
public class BkrEvaController {
    private final MappingService mappingService;

    @GetMapping("/getEvaPerson")
    public List<GeneralProxyObsDto> getEvaPersons(String businessKey, String flowId) {
        return mappingService.fetchCheckEvaPersons(businessKey, flowId);
    }

    @GetMapping("/getEvaCompany")
    public List<GeneralProxyObsDto> getEvaCompanies(String businessKey, String flowId) {
        return mappingService.fetchCheckEvaCompanies(businessKey, flowId);
    }
}
