package com.bnpp.pf.transformation.ratproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.entity.ApplicationRequestEntity;
import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.ApplicationRequestRepository;
import com.bnpp.pf.transformation.ratproxy.datasource.BNPParibasCloverLeafAPI;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RatController {

    private final BNPParibasCloverLeafAPI bnpParibasCloverLeafAPI;
    private final ApplicationRequestRepository applicationRequestRepo;

    @GetMapping("/ping")
    public String ping() {
        return bnpParibasCloverLeafAPI.ping();
    }

    /**
     * The application saved by rat (aggregated from the source proxies, with the rat results), as JSON.
     * Used by sedproxy, which works on this application instead of aggregating again.
     * 404 when nothing is saved for the business key, 400 when the business key is not numeric.
     */
    @GetMapping(value = "/application", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getSavedApplication(@RequestParam String businessKey) {
        if (StringUtils.isBlank(businessKey) || !StringUtils.isNumeric(businessKey.trim())) {
            return ResponseEntity.badRequest().build();
        }
        return applicationRequestRepo.findByBusinessKey(Long.valueOf(businessKey.trim()))
                .map(ApplicationRequestEntity::getApplicationJson)
                .filter(StringUtils::isNotBlank)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
