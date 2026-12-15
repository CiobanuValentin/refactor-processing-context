package com.bnpp.pf.transformation.ratproxy.datasource.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Neschimbat. */
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class Risk {

    @JsonProperty("application_id")
    private String applicationId;
    // Possible values include: 'Accepted', 'OnHold', 'Rejected', 'Error'
    @JsonProperty("loan_status")
    private String loanStatus;
    @JsonProperty("applicants")
    private List<ApplicantScore> applicants;
    @JsonProperty("legal_entities")
    private List<LegalEntityScore> legalEntities;

}
