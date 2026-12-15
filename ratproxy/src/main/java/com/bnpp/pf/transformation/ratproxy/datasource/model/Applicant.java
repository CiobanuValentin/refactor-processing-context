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

/** Campuri neschimbate fata de cloud. validate() nu mai primeste CollectError: arunca, iar apelantul pune eroarea in ProxyContext. */
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@Slf4j
public class Applicant implements Serializable {

    @JsonProperty("applicant_id")
    private String applicantId;
    // possible values include: 'holder', 'Coholder',
    // 'LegalRepresentative', 'AuthorisedSignatory'
    @JsonProperty("applicant_type")
    private String applicantType;
    @JsonProperty("initials")
    private String initials;
    @JsonProperty("first_name")
    private String firstName;
    @JsonProperty("prefix")
    private String prefix;
    @JsonProperty("last_name")
    private String lastName;
    @JsonProperty("date_of_birth")
    @JsonDeserialize(using = LocalDateDeserializer.class)
    private LocalDate dateOfBirth;
    // possible values include: 'm', 'v'
    @JsonProperty("gender")
    private String gender;
    @JsonProperty("email")
    private String email;
    // possible values include: 'Email', 'Print', 'Portal', 'NoPreference'
    @JsonProperty("communication_preference")
    private String communicationPreference;
    @JsonProperty("communication_halted")
    private Boolean communicationHalted;
    @JsonProperty("phone_number1")
    private String phoneNumber1;
    @JsonProperty("phone_number2")
    @Builder.Default
    private String phoneNumber2 = StringUtils.EMPTY;
    @JsonProperty("addresses")
    private List<Address> addresses;
    // ISO 3166 2 letter country code
    @JsonProperty("nationality")
    private String nationality;
    // ISO 3166 2 letter country code
    @JsonProperty("nationality_secondary")
    @Builder.Default
    private String nationalitySecondary = StringUtils.EMPTY;
    @JsonProperty("place_of_birth")
    private String placeOfBirth;
    // possible values include: 'Unknown', 'Married', 'Single',
    // 'FactuallySeparated', 'LegallySeparated', 'Divorced', 'Widow',
    // 'LivingTogether'
    @JsonProperty("civil_class")
    private String civilClass;
    @JsonProperty("iban")
    @Builder.Default
    private String iban = StringUtils.EMPTY;
    @JsonProperty("professions")
    private List<Profession> professions;
    // possible values include: 'Unknown', 'LimitedRegularPermit',
    // 'UnlimitedRegularPermit', 'LimitedAsylumPermit',
    // 'UnlimitedAsylumPermit', 'LongTermPermit', 'EuOrEea', 'Passport',
    // 'DrivingLicense', 'IdCard', 'Other', 'Permit'
    @JsonProperty("id_document_type")
    private String idDocumentType;
    @JsonProperty("id_number")
    private String idNumber;
    @JsonProperty("id_name_issuing_authority")
    private String idNameIssuingAuthority;
    @JsonProperty("id_issuing_date")
    @JsonDeserialize(using = LocalDateDeserializer.class)
    private LocalDate idIssuingDate;
    @JsonProperty("id_issuing_city")
    private String idIssuingCity;
    @JsonProperty("id_expiration_date")
    @JsonDeserialize(using = LocalDateDeserializer.class)
    private LocalDate idExpirationDate;
    @JsonProperty("has_proof_of_identity")
    private Boolean hasProofOfIdentity;
    @JsonProperty("has_sufficient_financial_assets")
    private Boolean hasSufficientFinancialAssets;
    @JsonProperty("has_income")
    @Builder.Default
    private Boolean hasIncome = Boolean.FALSE;
    @JsonProperty("has_proof_of_address")
    private Boolean hasProofOfAddress;
    @JsonProperty("is_pep")
    @Builder.Default
    private Boolean isPep = Boolean.FALSE;
    @JsonProperty("is_sanction")
    @Builder.Default
    private Boolean isSanction = Boolean.FALSE;

    // Validate the object. Throws ValidationException if validation fails.
    public void validate() {
        if (Objects.nonNull(this.addresses)) {
            validateAddress();
        }

        if (Objects.nonNull(this.nationality) && !StringPatternUtils.patternMatches(this.nationality, "^[A-Z]{2,}$")) {
            fail("Nationality doesn't match with the pattern ^[A-Z]{2,}$");
        }

        if (Objects.nonNull(this.nationalitySecondary) && !this.nationalitySecondary.equals(StringUtils.EMPTY)
                && !StringPatternUtils.patternMatches(this.nationalitySecondary, "^[A-Z]{2,}$")) {
            fail("NationalitySecondary doesn't match with the pattern ^[A-Z]{2,}$");
        }

        if (Objects.nonNull(this.professions)) {
            validateProfession();
        }
    }

    private void validateAddress() {
        for (Address address : addresses) {
            if (Objects.nonNull(address)) {
                address.validate();
            }
        }
    }

    private void validateProfession() {
        for (Profession profession : professions) {
            if (Objects.nonNull(profession)) {
                profession.validate();
            }
        }
    }

    private static void fail(String message) {
        log.error(message);
        throw new ValidationException(message);
    }
}
