package com.bnpp.pf.transformation.ratproxy.controller;

import com.bnpp.pf.transformation.ratproxy.datasource.BNPParibasCloverLeafAPI;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// Neschimbat.
@RestController
@RequiredArgsConstructor
public class RatController {

    private final BNPParibasCloverLeafAPI bnpParibasCloverLeafAPI;

    @GetMapping("/ping")
    public String ping() {
        return bnpParibasCloverLeafAPI.ping();
    }
}
