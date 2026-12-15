package com.bnpp.pf.transformation.ratproxy.controller;

import com.bnpp.pf.transformation.ratproxy.datasource.BNPParibasCloverLeafAPI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RatControllerTest {

    @Mock
    private BNPParibasCloverLeafAPI bnpParibasCloverLeafAPI;
    @InjectMocks
    private RatController ratController;

    @Test
    void ping_shouldReturnTheClientAnswer() {
        when(bnpParibasCloverLeafAPI.ping()).thenReturn("2026-12-15T10:00");

        assertThat(ratController.ping()).isEqualTo("2026-12-15T10:00");
        verify(bnpParibasCloverLeafAPI).ping();
    }
}
