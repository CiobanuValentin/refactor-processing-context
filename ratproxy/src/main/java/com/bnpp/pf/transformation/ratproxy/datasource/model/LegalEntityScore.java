package com.bnpp.pf.transformation.ratproxy.datasource.model;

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
public class LegalEntityScore {

    @JsonProperty("applicant_id")
    private String applicantId;
    // Possible values include: 'Low', 'Medium', 'High'
    @JsonProperty("risk")
    private String risk;
    @JsonProperty("score")
    private Integer score;
    @JsonProperty("reason")
    private String reason;
    @JsonProperty("has_alerts")
    private Boolean hasAlerts;

}
