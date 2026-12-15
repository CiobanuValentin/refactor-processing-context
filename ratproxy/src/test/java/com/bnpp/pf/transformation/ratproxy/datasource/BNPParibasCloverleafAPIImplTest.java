package com.bnpp.pf.transformation.ratproxy.datasource;

import com.bnpp.pf.transformation.ratproxy.config.ObjectMapperConfig;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Loan;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Risk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * RestClient real legat de MockRestServiceServer: URL-uri, trim, validarile din legacy si erorile 4xx/5xx.
 */
class BNPParibasCloverleafAPIImplTest {

    private static final String BASE_URL = "http://rat";

    private MockRestServiceServer server;
    private BNPParibasCloverleafAPIImpl client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new BNPParibasCloverleafAPIImpl(builder.build(), new ObjectMapperConfig().objectMapper());
    }

    private static Loan loan() {
        return Loan.builder().totalAmountCurrency("EUR").applicants(List.of()).companies(List.of()).build();
    }

    @Test
    void getScore_shouldTrimTheIdAndReadTheRisk() {
        server.expect(requestTo(BASE_URL + "/score/123456"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"application_id\":\"123456\",\"loan_status\":\"Accepted\"}", MediaType.APPLICATION_JSON));

        Risk risk = client.getScoreWithHttpMessages(" 123456 ");

        assertThat(risk.getApplicationId()).isEqualTo("123456");
        assertThat(risk.getLoanStatus()).isEqualTo("Accepted");
        server.verify();
    }

    @Test
    void getScore_whenIdEmpty_shouldThrowBadRequestWithoutCalling() {
        assertThatThrownBy(() -> client.getScoreWithHttpMessages(""))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("applicationId is null or empty");
        server.verify();
    }

    @Test
    void putSanction_shouldSendTheLoanAsJson() {
        server.expect(requestTo(BASE_URL + "/sanction/123456"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"total_amount_currency\":\"EUR\"")))
                .andRespond(withSuccess());

        assertThat(client.putSanctionWithHttpMessages("123456", loan())).isTrue();
        server.verify();
    }

    @Test
    void putSanction_whenLoanInvalid_shouldThrowWithoutCalling() {
        Loan invalid = Loan.builder().totalAmountCurrency("eur").build();

        assertThatThrownBy(() -> client.putSanctionWithHttpMessages("123456", invalid))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("TotalAmountCurrency doesn't match with the pattern");
        server.verify();
    }

    @Test
    void putSanction_whenLoanNull_shouldThrowBadRequest() {
        assertThatThrownBy(() -> client.putSanctionWithHttpMessages("123456", null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("the loan mapped from application is null");
    }

    @Test
    void putSanction_whenServerError_shouldThrowWithTheReceivedStatus() {
        server.expect(requestTo(BASE_URL + "/sanction/123456"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("down"));

        assertThatThrownBy(() -> client.putSanctionWithHttpMessages("123456", loan()))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(503);
                    assertThat(e.getReason()).contains("down", "ErrorCode is: 503", "/sanction/123456");
                });
    }

    @Test
    void putComplianceCompany_shouldTrimTheId() {
        server.expect(requestTo(BASE_URL + "/compliance/company/123456"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess());

        assertThat(client.putComplianceCompanyWithHttpMessages(" 123456 ", loan())).isTrue();
        server.verify();
    }

    @Test
    void putCompliance_shouldCallTheComplianceEndpoint() {
        server.expect(requestTo(BASE_URL + "/compliance/123456"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess());

        assertThat(client.putComplianceWithHttpMessages("123456", loan())).isTrue();
        server.verify();
    }

    @Test
    void putCompliance_whenClientError_shouldThrowWithTheReceivedStatus() {
        server.expect(requestTo(BASE_URL + "/compliance/123456"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("invalid"));

        assertThatThrownBy(() -> client.putComplianceWithHttpMessages("123456", loan()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
    }
}
