package com.bnpp.pf.transformation.ratproxy.controller;

import com.bnp.pf.transformation.commons.api.generalproxyobs.entity.ApplicationRequestEntity;
import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.ApplicationRequestRepository;
import com.bnpp.pf.transformation.ratproxy.datasource.BNPParibasCloverLeafAPI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RatControllerTest {

    @Mock
    private BNPParibasCloverLeafAPI bnpParibasCloverLeafAPI;
    @Mock
    private ApplicationRequestRepository applicationRequestRepo;
    @InjectMocks
    private RatController ratController;

    @Test
    void ping_shouldReturnTheClientAnswer() {
        when(bnpParibasCloverLeafAPI.ping()).thenReturn("2026-12-15T10:00");

        assertThat(ratController.ping()).isEqualTo("2026-12-15T10:00");
        verify(bnpParibasCloverLeafAPI).ping();
    }

    private void givenSavedApplication(String applicationJson) {
        ApplicationRequestEntity entity = mock(ApplicationRequestEntity.class);
        when(entity.getApplicationJson()).thenReturn(applicationJson);
        when(applicationRequestRepo.findByBusinessKey(123456L)).thenReturn(Optional.of(entity));
    }

    @Test
    void getSavedApplication_shouldReturnTheSavedJson() {
        String json = "{\"businessKey\":\"123456\"}";
        givenSavedApplication(json);

        ResponseEntity<String> response = ratController.getSavedApplication(" 123456 ");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(json);
    }

    @Test
    void getSavedApplication_whenNothingSaved_shouldReturnNotFound() {
        when(applicationRequestRepo.findByBusinessKey(123456L)).thenReturn(Optional.empty());

        assertThat(ratController.getSavedApplication("123456").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void getSavedApplication_whenSavedJsonIsEmpty_shouldReturnNotFound() {
        givenSavedApplication(" ");

        assertThat(ratController.getSavedApplication("123456").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void getSavedApplication_whenBusinessKeyIsNotNumeric_shouldReturnBadRequest() {
        assertThat(ratController.getSavedApplication("BK-001").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ratController.getSavedApplication(" ").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(applicationRequestRepo);
    }
}
