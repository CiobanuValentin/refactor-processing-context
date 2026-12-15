package com.bnpp.pf.transformation.ratproxy.datasource.model;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;

import com.bnpp.pf.transformation.ratproxy.utils.StringPatternUtils;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;

import jakarta.validation.ValidationException;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Campuri neschimbate fata de cloud. validate() nu mai primeste CollectError: arunca, iar apelantul pune eroarea in ProxyContext.
 * Cloud loga "TotalAmountCurrency doesn't match..." (copiat din Loan) si arunca alt mesaj; acum logul si exceptia au acelasi mesaj.
 */
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@Slf4j
public class Company implements Serializable {

    // Possible values include: 'Dealer', 'Applicant'
    @JsonProperty("company_id")
    private String companyId;
    // Possible values include: 'Holder', 'CoHolder'
    @JsonProperty("applicant_type")
    private String applicantType;
    @JsonProperty("branch_sbi")
    private String branchSbi;
    // Possible values include: 'BV', 'NV', 'CV', 'Stichting',
    // 'Eenmanszaak', 'VOF', 'Maatschap', 'Ltd', 'Cooperatie',
    // 'Kerkgenootschap'
    @JsonProperty("legal_structure")
    private String legalStructure;
    @JsonProperty("legal_registration_number")
    private String legalRegistrationNumber;
    @JsonProperty("statutory_name")
    private String statutoryName;
    @JsonDeserialize(using = LocalDateDeserializer.class)
    @JsonProperty("establishment_date")
    private LocalDate establishmentDate;
    // Possible values include: 'Email', 'Print', 'Portal', 'NoPreference'
    @JsonProperty("communication_preference")
    private String communicationPreference;
    @JsonProperty("communication_halted")
    private Boolean communicationHalted;
    // ISO 3166 2 letter country code
    @JsonProperty("country_of_establishment")
    private String countryOfEstablishment;
    // ISO 3166 2 letter country code
    @JsonProperty("sector_of_activity")
    private String sectorOfActivity;
    @JsonProperty("email")
    private String email;
    @JsonProperty("phone_number1")
    private String phoneNumber1;
    @JsonProperty("phone_number2")
    @Builder.Default
    private String phoneNumber2 = StringUtils.EMPTY;
    @JsonProperty("addresses")
    private List<Address> addresses;
    @JsonProperty("iban")
    private String iban;
    @JsonProperty("has_vat_liability")
    @Builder.Default
    private Boolean hasVatLiability = false;
    @JsonProperty("is_pep")
    @Builder.Default
    private Boolean isPep = false;
    @JsonProperty("is_sanction")
    @Builder.Default
    private Boolean isSanction = false;

    // Validate the object. Throws ValidationException if validation fails.
    public void validate() {
        if (Objects.nonNull(this.countryOfEstablishment)
                && !StringPatternUtils.patternMatches(this.countryOfEstablishment, "^[A-Z]{2,}$|^$")) {
            String message = "CountryOfEstablishment doesn't match with the pattern ^[A-Z]{2,}$|^$";
            log.error(message);
            throw new ValidationException(message);
        }

        if (Objects.nonNull(this.addresses)) {
            for (Address address : addresses) {
                if (Objects.nonNull(address)) {
                    address.validate();
                }
            }
        }
    }
}
