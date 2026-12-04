package com.bnp.pf.transformation.scalproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.scalproxy.service.MappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller used in RAT proxy for fetching data
 *
 * Intoarce toate randurile salvate pentru businessKey si flowId (unul pentru fiecare client / companie verificata),
 * cel mai nou primul; inainte intorcea doar ultimul. Caile raman aceleasi, deci si ScalServerSecurityConfig.
 */
@RestController
@RequiredArgsConstructor
public class ScalController {
    private final MappingService mappingService;

    @GetMapping("/checkEntity")
    public List<GeneralProxyObsDto> getCheckEntities(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckEntities(businessKey, flowId);
    }

    @GetMapping("/checkPerson")
    public List<GeneralProxyObsDto> getCheckPersons(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckPersons(businessKey, flowId);
    }

    @GetMapping("/checkPersonInitial")
    public List<GeneralProxyObsDto> getCheckPersonInitials(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckPersonInitials(businessKey, flowId);
    }
}
