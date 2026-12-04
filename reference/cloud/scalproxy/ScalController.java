// Transcris din poze (04.12) - cloud scalproxy, doar referinta.
package com.bnp.pf.transformation.scalproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.scalproxy.service.MappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller used in RAT proxy for fetching data
 */
@RestController
@RequiredArgsConstructor
public class ScalController {
    private final MappingService mappingService;

    @GetMapping("/checkEntity")
    public GeneralProxyObsDto getCheckEntity(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckEntity(businessKey, flowId);
    }

    @GetMapping("/checkPerson")
    public GeneralProxyObsDto getCheckPerson(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckPerson(businessKey, flowId);
    }

    @GetMapping("/checkPersonInitial")
    public GeneralProxyObsDto getCheckPersonInitial(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckPersonInitial(businessKey, flowId);
    }
}
