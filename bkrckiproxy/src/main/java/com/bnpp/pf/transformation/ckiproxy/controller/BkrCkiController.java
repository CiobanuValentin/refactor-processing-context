package com.bnpp.pf.transformation.ckiproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.ckiproxy.service.ArvalApplicationLoader;
import com.bnpp.pf.transformation.ckiproxy.service.MappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
    private final ArvalApplicationLoader arvalApplicationLoader;

    @GetMapping("/checkCki")
    public List<GeneralProxyObsDto> getCheckCkiRequestsAndResponses(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckCkiRequestsAndResponses(businessKey, flowId);
    }

    /**
     * Aplicatia salvata in cki pentru business key, ca JSON (cea primita pe ARVAL_APPLICATION, pe flow-urile Arval NL).
     * Folosit de sed pe flow-urile Arval NL, unde Camunda nu trimite aplicatia pe mesaj.
     * 404 daca nu exista, 400 daca business key-ul nu este numeric.
     */
    @GetMapping(value = "/application", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getSavedApplication(@RequestParam String businessKey) {
        try {
            return arvalApplicationLoader.findSavedApplicationJson(businessKey)
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}
