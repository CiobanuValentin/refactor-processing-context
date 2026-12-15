package com.bnpp.pf.transformation.ratproxy.datasource.model;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;

import com.bnp.pf.transformation.commons.api.message.input.ContractType;
import com.bnp.pf.transformation.commons.api.message.input.EmploymentType;
import com.bnp.pf.transformation.commons.api.message.input.IncomeType;
import com.bnp.pf.transformation.commons.api.message.input.PeriodType;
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
public class Profession implements Serializable {

    @JsonProperty("gross_income")
    private Integer grossIncome;
    @JsonProperty("nett_income")
    private Integer nettIncome;
    @JsonProperty("profession_name")
    @Builder.Default
    private String professionName = StringUtils.EMPTY;
    @JsonProperty("employer_zip_code")
    @Builder.Default
    private String employerZipCode = StringUtils.EMPTY;
    // ISO 3166 2 letter country code
    @JsonProperty("employer_country")
    private String employerCountry;
    @JsonProperty("is_independent_professional")
    private Boolean isIndependentProfessional;
    @JsonProperty("is_ubo")
    private Boolean isUbo = Boolean.FALSE;
    @JsonProperty("is_smo")
    private Boolean isSmo;
    @JsonProperty("is_director")
    private Boolean isDirector;
    @JsonProperty("start_date")
    @JsonDeserialize(using = LocalDateDeserializer.class)
    private LocalDate startDate;
    @JsonProperty("end_date")
    @JsonDeserialize(using = LocalDateDeserializer.class)
    private LocalDate endDate;
    // . possible values include: 'Fulltime', 'Parttime'
    @JsonProperty("employment_type")
    @Builder.Default
    private String employmentType = EmploymentType.UNKNOWN.getEmployment();
    // . possible values include: 'Permanent', 'Temporary'
    @JsonProperty("contract_type")
    @Builder.Default
    private String contractType = ContractType.UNKNOWN.getContractTypeValue();
    // . possible values include: 'Unknown', 'Employment',
    // 'SocialSecurity', 'Pension', 'Other'
    @JsonProperty("income_type")
    @Builder.Default
    private String incomeType = IncomeType.UNKNOWN.getIncomingType();
    // . possible values include: 'Unknown', 'Weekly', 'FourWeekly',
    // 'Monthly', 'Yearly'
    @JsonProperty("period_type")
    @Builder.Default
    private String periodType = PeriodType.UNKNOWN.getPeriod();

    // Validate the object. Throws ValidationException if validation fails.
    public void validate() {
        if (Objects.nonNull(this.employerCountry) && !StringPatternUtils.patternMatches(this.employerCountry, "^[A-Z]{2,}$|^$")) {
            String message = "EmployerCountry doesn't match with the pattern ^[A-Z]{2,}$|^$";
            log.error(message);
            throw new ValidationException(message);
        }
    }
}
