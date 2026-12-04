package com.bnpp.pf.transformation.dnbproxy.client;

import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.Company;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.RequestCompany;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.ResponseRoot;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.restclient.WrapperControllerV2Api;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Clientul doar deleaga; exceptiile ajung neschimbate la MappingService, care le pune pe rand ca in legacy. */
@ExtendWith(MockitoExtension.class)
class DnbRestExternalClientTest {
    @Mock
    private WrapperControllerV2Api wrapperControllerV2Api;
    @InjectMocks
    private DnbRestExternalClient dnbRestExternalClient;

    private static RequestCompany request(String register) {
        Company company = new Company();
        company.setCocNumber("12345678");
        company.setCountryCode("NL");
        RequestCompany request = new RequestCompany();
        request.setCompany(company);
        request.addRegistersItem(register);
        return request;
    }

    @Test
    void executeRequestDnB_shouldSendTheRequestAndReturnTheResponse() {
        RequestCompany request = request("DNB_CCDP");
        ResponseRoot response = mock(ResponseRoot.class);
        when(wrapperControllerV2Api.executeRequestDnBUsingPOST(request)).thenReturn(response);

        assertThat(dnbRestExternalClient.executeRequestDnB(request)).isSameAs(response);
        verify(wrapperControllerV2Api).executeRequestDnBUsingPOST(request);
    }

    @Test
    void executeRequestDnB_whenDnbReturnsNothing_shouldReturnNull() {
        RequestCompany request = request("DNB_GBKVK");
        when(wrapperControllerV2Api.executeRequestDnBUsingPOST(request)).thenReturn(null);

        assertThat(dnbRestExternalClient.executeRequestDnB(request)).isNull();
    }

    @Test
    void executeRequestDnB_whenHttpError_shouldPropagateTheException() {
        RequestCompany request = request("DNB_CCDP");
        HttpServerErrorException error = new HttpServerErrorException(HttpStatus.BAD_GATEWAY);
        when(wrapperControllerV2Api.executeRequestDnBUsingPOST(request)).thenThrow(error);

        assertThatThrownBy(() -> dnbRestExternalClient.executeRequestDnB(request)).isSameAs(error);
    }

    @Test
    void executeRequestDnB_whenConnectionFails_shouldPropagateTheException() {
        RequestCompany request = request("DNB_CCDP");
        ResourceAccessException error = new ResourceAccessException("Connection refused");
        when(wrapperControllerV2Api.executeRequestDnBUsingPOST(request)).thenThrow(error);

        assertThatThrownBy(() -> dnbRestExternalClient.executeRequestDnB(request)).isSameAs(error);
    }

    @Test
    void executeRequestDnB_whenCompanyMissing_shouldStillCallDnb() {
        RequestCompany request = new RequestCompany();
        ResponseRoot response = mock(ResponseRoot.class);
        when(wrapperControllerV2Api.executeRequestDnBUsingPOST(request)).thenReturn(response);

        assertThat(dnbRestExternalClient.executeRequestDnB(request)).isSameAs(response);
    }
}
