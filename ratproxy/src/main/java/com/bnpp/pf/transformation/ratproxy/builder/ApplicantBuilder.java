package com.bnpp.pf.transformation.ratproxy.builder;

import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Email;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Applicant;
import lombok.experimental.UtilityClass;

import java.util.Objects;

import static com.bnpp.pf.transformation.ratproxy.utils.mapper.LoanMapping.genderTransform;
import static com.bnpp.pf.transformation.ratproxy.utils.mapper.LoanMapping.getDate;
import static com.bnpp.pf.transformation.ratproxy.utils.mapper.LoanMapping.getValue;

/**
 * Schimbat: nu mai primeste CollectError, Signal, index si ProcessingContext (genderTransform nu mai scrie erori).
 * Email-ul poate fi null, ca in legacy: clientul fara email trimite email null (in cloud: "" sau NPE).
 */
@UtilityClass
public class ApplicantBuilder {

    public Applicant createApplicant(Customer customer, Email email, Boolean isSanction) {

        return Applicant.builder()
                .applicantId(customer.getBusinessKey())
                .applicantType(customer.getApplicantType())
                .firstName(customer.getFirstName())
                .lastName(customer.getLastName())
                .initials(customer.getInitialsName())
                .prefix(customer.getPrefixLastName())
                .iban(getValue(customer.getIban()))
                .dateOfBirth(getDate(customer.getBirthDate()))
                .gender(genderTransform(customer.getGenderType()))
                .email(Objects.nonNull(email) ? email.getAddress() : null)
                .communicationPreference(customer.getPreferedCommunicationType())
                .communicationHalted(customer.getCommunicationHalted())
                .nationality(customer.getIsoNationalityCode())
                .nationalitySecondary(getValue(customer.getIsoSecondaryNationalityCode()))
                .placeOfBirth(customer.getBirthCity())
                .civilClass(customer.getCivilStatusType())
                .idDocumentType(Objects.nonNull(customer.getIdentification()) ? customer.getIdentification().getIdentificationType() : null)
                .idNumber(Objects.nonNull(customer.getIdentification()) ? customer.getIdentification().getCode() : null)
                .idNameIssuingAuthority(Objects.nonNull(customer.getIdentification()) ? customer.getIdentification().getIssuedBy() : null)
                .idIssuingDate(Objects.nonNull(customer.getIdentification()) ? customer.getIdentification().getIssuedDate().toLocalDate() : null)
                .idIssuingCity(Objects.nonNull(customer.getIdentification()) ? customer.getIdentification().getIssuingCity() : null)
                .idExpirationDate(Objects.nonNull(customer.getIdentification()) ? customer.getIdentification().getEndDate().toLocalDate() : null)
                .isSanction(Objects.nonNull(customer.getHasSanction()) && !isSanction && customer.getHasSanction())
                .isPep(customer.getIsPep())
                .hasProofOfIdentity(customer.isHasProofOfIdentity())
                .build();
    }
}
