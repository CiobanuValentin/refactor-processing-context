package com.bnpp.pf.transformation.ratproxy.datasource.model;

import java.io.Serializable;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Neschimbat (nefolosit, nici in cloud). */
public class Error implements Serializable {

    @JsonProperty("code")
    private String code;

    @JsonProperty("message")
    private String message;

}
