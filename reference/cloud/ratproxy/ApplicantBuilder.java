// REFERINTA - cod existent (cloud, ratproxy, builder), transcris din poze. Nu se compileaza.
package com.bnpp.pf.transformation.ratproxy.builder;

import com.bnp.pf.transformation.commons.api.error.CollectError;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProcessingContext;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Email;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Applicant;
import lombok.experimental.UtilityClass;

import java.util.concurrent.atomic.AtomicInteger;

import static com.bnpp.pf.transformation.ratproxy.utils.mapper.LoanMapping.genderTransform;
import static com.bnpp.pf.transformation.ratproxy.utils.mapper.LoanMapping.getDate;
import static com.bnpp.pf.transformation.ratproxy.utils.mapper.LoanMapping.getValue;

@UtilityClass
public class ApplicantBuilder {

    public Applicant createApplicant(Customer customer, Email email, Boolean isSanction, CollectError collectError,
                                     Signal errorMessage, AtomicInteger index, ProcessingContext processingContext) {

        return Applicant.builder()
                .applicantId(customer.getBusinessKey())
                .applicantType(customer.getApplicantType())
                .firstName(customer.getFirstName())
                .lastName(customer.getLastName())
                .initials(customer.getInitialsName())
                .prefix(customer.getPrefixLastName())
                .iban(getValue(customer.getIban()))
                .dateOfBirth(getDate(customer.getBirthDate()))
                .gender(genderTransform(customer.getGenderType(), collectError, errorMessage, index, processingContext))
                .email(email.getAddress())
                .communicationPreference(customer.getPreferedCommunicationType())
                .communicationHalted(customer.getCommunicationHalted())
                .nationality(customer.getIsoNationalityCode())
                .nationalitySecondary(getValue(customer.getIsoSecondaryNationalityCode()))
                .placeOfBirth(customer.getBirthCity())
                .civilClass(customer.getCivilStatusType())
                .idDocumentType(customer.getIdentification() != null ? customer.getIdentification().getIdentificationType() : null)
                .idNumber(customer.getIdentification() != null ? customer.getIdentification().getCode() : null)
                .idNameIssuingAuthority(customer.getIdentification() != null ? customer.getIdentification().getIssuedBy() : null)
                .idIssuingDate(customer.getIdentification() != null ? customer.getIdentification().getIssuedDate().toLocalDate() : null)
                .idIssuingCity(customer.getIdentification() != null ? customer.getIdentification().getIssuingCity() : null)
                .idExpirationDate(customer.getIdentification() != null ? customer.getIdentification().getEndDate().toLocalDate() : null)
                .isSanction(customer.getHasSanction() != null && !isSanction && customer.getHasSanction())
                .isPep(customer.getIsPep())
                .hasProofOfIdentity(customer.isHasProofOfIdentity())
                .build();
    }
}
