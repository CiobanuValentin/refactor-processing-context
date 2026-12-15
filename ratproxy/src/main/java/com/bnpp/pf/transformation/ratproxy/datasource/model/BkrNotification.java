package com.bnpp.pf.transformation.ratproxy.datasource.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Neschimbat (nu e folosit nicaieri, nici in cloud). */
@NoArgsConstructor
@AllArgsConstructor
@Data
public class BkrNotification {

    @JsonProperty("SID")
    private String sID;
    @JsonProperty("LOAD_DTS")
    private String lOADDTS;
    @JsonProperty("RelatieReferentie")
    private String relatieReferentie;
    @JsonProperty("Datum")
    private String datum;
    @JsonProperty("Geslacht")
    private String geslacht;

    @JsonProperty("Voorletters")
    private String voorletters;

    @JsonProperty("Tussenvoegsel")
    private String tussenvoegsel;

    @JsonProperty("GeboorteNaam")
    private String geboorteNaam;

    @JsonProperty("GeboorteDatum")
    private String geboorteDatum;

    @JsonProperty("Straat")
    private String straat;

    @JsonProperty("Huisnummer")
    private String huisnummer;

    @JsonProperty("Toevoeging")
    private String toevoeging;

    @JsonProperty("Postcode")
    private String postcode;

    @JsonProperty("Plaats")
    private String plaats;

    @JsonProperty("LandCode")
    private String landCode;

    @JsonProperty("SoortOvereenkomstCode")
    private String soortOvereenkomstCode;

    @JsonProperty("Nummer")
    private String nummer;

    @JsonProperty("Bedrag")
    private String bedrag;

    @JsonProperty("EersteAflossing")
    private String eersteAflossing;

    @JsonProperty("TheoretischLaatste")
    private String theoretischLaatste;

    @JsonProperty("PractischLaatste")
    private String practischLaatste;

    @JsonProperty("Reglementaire_Registratiedatum")
    private String reglementaireRegistratiedatum;

    @JsonProperty("Bijzonderheid")
    private String bijzonderheid;

    @JsonProperty("MutatieCode")
    private String mutatieCode;

    @JsonProperty("Insert_timestamp")
    private String insertTimestamp;

    @JsonProperty("process_timestamp")
    private String processTimestamp;

    @JsonProperty("Result_timestamp")
    private String resultTimestamp;

    @JsonProperty("Batch_id")
    private String batchId;

    @JsonProperty("Rejection_reason")
    private String rejectionReason;

    @JsonProperty("status_message")
    private String statusMessage;

    @JsonProperty("bkr_status_code")
    private String bkrStatusCode;

    @JsonProperty("mutation_reference")
    private String mutationReference;

}
