package com.bnpp.pf.transformation.ckiproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.ckiproxy.service.MappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller used in RAT proxy for fetching data
 *
 * Intoarce toate randurile (unul pentru fiecare client verificat), ca in legacy; inainte intorcea doar ultimul.
 * Calea ramane /checkCki, deci bkrcki.endpoint din agregatoare nu se schimba.
 */
@RestController
@RequiredArgsConstructor
public class BkrCkiController {

    private final MappingService mappingService;

    @GetMapping("/checkCki")
    public List<GeneralProxyObsDto> getCheckCkiRequestsAndResponses(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckCkiRequestsAndResponses(businessKey, flowId);
    }
}
