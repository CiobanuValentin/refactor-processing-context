package com.bnpp.pf.transformation.ratproxy.datasource.model;

import java.io.Serializable;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;

import com.bnpp.pf.transformation.ratproxy.utils.StringPatternUtils;
import com.fasterxml.jackson.annotation.JsonProperty;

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
public class Address implements Serializable {

    @JsonProperty("address1")
    private String address1;
    @JsonProperty("address2")
    @Builder.Default
    private String address2 = StringUtils.EMPTY;
    @JsonProperty("zip_code")
    private String zipCode;
    @JsonProperty("city")
    private String city;
    @JsonProperty("country")
    private String country;
    // Possible values include: 'Unknown', 'General', 'Residential',
    // 'Business', 'Postal', 'Billing'
    @JsonProperty("type")
    private String type;

    // Validate the object. Throws ValidationException if validation fails.
    public void validate() {
        if (Objects.nonNull(this.country) && !StringPatternUtils.patternMatches(this.country, "^[A-Z]{2,}$")) {
            String message = "Country doesn't match with the pattern ^[A-Z]{2,}$";
            log.error(message);
            throw new ValidationException(message);
        }
    }
}
