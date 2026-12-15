package com.bnpp.pf.transformation.ratproxy.utils.mapper;

import com.bnp.pf.transformation.commons.api.message.input.ApplicantType;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Email;
import com.bnp.pf.transformation.commons.api.message.input.GenderType;
import com.bnp.pf.transformation.commons.api.message.input.LegalStructureType;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.ratproxy.builder.ContextBuilder;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Applicant;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Loan;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comportamentul din legacy, acolo unde cloud-ul il schimbase (vezi javadoc-ul din LoanMapping).
 */
class LoanMappingTest {

    private static Customer customerOf(Application application) {
        return application.getLoan().getCustomers().get(0);
    }

    @Test
    void genderTransform_shouldMapMaleToMAndOtherToV() {
        assertThat(LoanMapping.genderTransform(GenderType.MALE.getGenderCode())).isEqualTo("M");
        assertThat(LoanMapping.genderTransform("X")).isEqualTo("V");
    }

    @Test
    void genderTransform_whenNull_shouldReturnNullLikeLegacy() {
        assertThat(LoanMapping.genderTransform(null)).isNull();
    }

    @Test
    void map_shouldCopyLoanFields() {
        Application application = ContextBuilder.application(null);

        Loan loan = LoanMapping.map(application, true);

        assertThat(loan.getTotalAmountCurrency()).isEqualTo("EUR");
        assertThat(loan.getAmount()).isEqualTo(10000);
        assertThat(loan.getDuration()).isEqualTo(24);
        assertThat(loan.getSalesChannel()).isEqualTo("BROKER-1");
        assertThat(loan.getDealerCoc()).isEqualTo("COC-1");
        assertThat(loan.getSalesChannelSubbroker()).isEmpty();
        assertThat(loan.getScalAvailability()).isEqualTo("scal_unavailable");
        assertThat(loan.getApplicants()).extracting(Applicant::getApplicantId).containsExactly(ContextBuilder.CUSTOMER_KEY);
        assertThat(loan.getCompanies()).isEmpty();
    }

    @Test
    void map_whenScalAnswered_shouldSetScalAvailabilityOk() {
        Application application = ContextBuilder.application(null);
        customerOf(application).setHasSanction(true);

        assertThat(LoanMapping.map(application, true).getScalAvailability()).isEqualTo("ok");
    }

    @Test
    void map_isSanctionFlag_shouldOnlyBeSentOutsideTheSanctionStep() {
        Application application = ContextBuilder.application(null);
        customerOf(application).setHasSanction(true);

        assertThat(LoanMapping.map(application, true).getApplicants().get(0).getIsSanction()).isFalse();
        assertThat(LoanMapping.map(application, false).getApplicants().get(0).getIsSanction()).isTrue();
    }

    @Test
    void map_whenCustomerHasNoEmail_shouldSendNullLikeLegacy() {
        Application application = ContextBuilder.application(null);

        assertThat(LoanMapping.map(application, true).getApplicants().get(0).getEmail()).isNull();
    }

    @Test
    void map_whenCustomerHasEmail_shouldSendTheFirstOne() {
        Application application = ContextBuilder.application(null);
        Email email = new Email();
        email.setAddress("a@b.c");
        customerOf(application).setEmails(new ArrayList<>(List.of(email)));

        assertThat(LoanMapping.map(application, true).getApplicants().get(0).getEmail()).isEqualTo("a@b.c");
    }

    @Test
    void map_whenEmploymentHasNoEndDate_shouldSendNullLikeLegacy() {
        Application application = ContextBuilder.application(null);

        assertThat(LoanMapping.map(application, true).getApplicants().get(0).getProfessions().get(0).getEndDate()).isNull();
    }

    @Test
    void map_whenHolderIsBv_shouldMarkCoHolderAsDirectorAndSetOthersUnknown() {
        Application application = ContextBuilder.application("BV");
        Organisation related = ContextBuilder.company("O-2", "BV");
        related.setApplicantType(ApplicantType.CO_HOLDER.getApplicant());
        application.getLoan().getCompanies().add(related);

        LoanMapping.map(application, true);

        Customer customer = customerOf(application);
        assertThat(customer.getEmployments().get(0).isDirector()).isTrue();
        assertThat(customer.getApplicantType()).isEqualTo(ApplicantType.UNKNOWN.getApplicant());
        assertThat(related.getApplicantType()).isEqualTo(ApplicantType.UNKNOWN.getApplicant());
    }

    @Test
    void map_whenHolderIsVof_shouldSetEveryoneCoHolderWithoutDirector() {
        Application application = ContextBuilder.application(LegalStructureType.VOF.getValue());

        LoanMapping.map(application, true);

        Customer customer = customerOf(application);
        assertThat(customer.getEmployments().get(0).isDirector()).isFalse();
        assertThat(customer.getApplicantType()).isEqualTo(ApplicantType.CO_HOLDER.getApplicant());
    }

    @Test
    void map_whenFirstCompanyIsNotHolder_shouldNotChangeApplicantTypes() {
        Application application = ContextBuilder.application("BV");
        application.getLoan().getCompanies().get(0).setApplicantType(ApplicantType.CO_HOLDER.getApplicant());

        LoanMapping.map(application, true);

        assertThat(customerOf(application).getApplicantType()).isEqualTo(ApplicantType.CO_HOLDER.getApplicant());
        assertThat(customerOf(application).getEmployments().get(0).isDirector()).isFalse();
    }

    @Test
    void map_whenHolderHasNoLegalStructure_shouldStillApplyTheRulesLikeLegacy() {
        Application application = ContextBuilder.application("");

        LoanMapping.map(application, true);

        // Legacy aplica regulile pentru orice HOLDER (cloud: doar cu legalStructure nevid).
        assertThat(customerOf(application).getApplicantType()).isEqualTo(ApplicantType.UNKNOWN.getApplicant());
    }

    @Test
    void map_whenOnlyCompaniesWithEmptyCustomerList_shouldMapTheCompanies() {
        Application application = ContextBuilder.application("BV");
        application.getLoan().setCustomers(new ArrayList<>());

        Loan loan = LoanMapping.map(application, true);

        assertThat(loan.getApplicants()).isEmpty();
        assertThat(loan.getCompanies()).hasSize(1);
        assertThat(loan.getScalAvailability()).isEqualTo("scal_unavailable");
    }

    /** Neschimbat (identic in legacy si cloud): fara lista de clienti maparea crapa; vezi MIGRATION.md. */
    @Test
    void map_whenCustomersNull_shouldFailLikeLegacy() {
        Application application = ContextBuilder.application(null);
        application.getLoan().setCustomers(null);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> LoanMapping.map(application, true))
                .isInstanceOf(NullPointerException.class);
    }
}
