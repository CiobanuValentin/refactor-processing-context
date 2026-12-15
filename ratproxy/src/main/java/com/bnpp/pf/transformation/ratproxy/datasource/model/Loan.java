package com.bnpp.pf.transformation.ratproxy.datasource.model;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.bnpp.pf.transformation.ratproxy.utils.StringPatternUtils;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Campuri neschimbate fata de cloud. validate() nu mai primeste CollectError: arunca, iar apelantul pune eroarea in ProxyContext. */
@AllArgsConstructor
@NoArgsConstructor
@Slf4j
@Data
@Builder
public class Loan implements Serializable {

    // Possible values include: 'ok', 'scal_unavailable'
    @JsonProperty("scal_availability")
    private String scalAvailability;
    @JsonProperty("supplier")
    private String supplier;
    @JsonProperty("product_type")
    private String productType;
    @JsonProperty("amount")
    private Integer amount;
    // Loan duration in months
    @JsonProperty("duration")
    private Integer duration;
    @JsonProperty("sales_channel")
    private String salesChannel;
    @JsonProperty("dealer_coc")
    private String dealerCoc;
    @JsonProperty("sales_channel_subbroker")
    @Builder.Default
    private String salesChannelSubbroker = StringUtils.EMPTY;
    // ISO 4217 Currency code
    @NotNull
    @JsonProperty("total_amount_currency")
    private String totalAmountCurrency;
    // $applicants
    @JsonProperty("applicants")
    private List<Applicant> applicants;
    // $companies
    @JsonProperty("companies")
    private List<Company> companies;


    // Validate the object. Throws ValidationException if validation fails.
    public void validate() {
        if (Objects.nonNull(this.totalAmountCurrency) && !StringPatternUtils.patternMatches(this.totalAmountCurrency, "[A-Z]{3}$")) {
            String message = "TotalAmountCurrency doesn't match with the pattern [A-Z]{3}$";
            log.error(message);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        if (Objects.nonNull(this.applicants)) {
            for (Applicant applicant : applicants) {
                if (Objects.nonNull(applicant)) {
                    applicant.validate();
                }
            }
        }
        if (Objects.nonNull(this.companies)) {
            for (Company company : companies) {
                if (Objects.nonNull(company)) {
                    company.validate();
                }
            }
        }
    }
}
