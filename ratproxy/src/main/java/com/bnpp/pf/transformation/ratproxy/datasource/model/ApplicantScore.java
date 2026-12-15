package com.bnpp.pf.transformation.ratproxy.datasource.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.*;

/** Neschimbat. */
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Builder
public class ApplicantScore {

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
