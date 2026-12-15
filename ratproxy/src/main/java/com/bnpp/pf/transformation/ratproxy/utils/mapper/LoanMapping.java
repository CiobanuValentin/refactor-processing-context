package com.bnpp.pf.transformation.ratproxy.utils.mapper;

import com.bnp.pf.transformation.commons.api.message.input.Address;
import com.bnp.pf.transformation.commons.api.message.input.ApplicantType;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Email;
import com.bnp.pf.transformation.commons.api.message.input.GenderType;
import com.bnp.pf.transformation.commons.api.message.input.LegalStructureType;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnp.pf.transformation.commons.api.message.input.TelecomDevice;
import com.bnpp.pf.transformation.ratproxy.builder.ApplicantBuilder;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Applicant;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Company;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Loan;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Profession;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Maparea Application -> Loan pentru CloverLeaf, adusa inapoi la legacy acolo unde cloud-ul o schimbase:
 *  - genderTransform: gen lipsa -> log + null, ca in legacy (cloud: eroare in context si "");
 *  - email: clientul fara email trimite null, ca in legacy (cloud: Email cu adresa "");
 *  - endDate: getDate, ca in legacy (cloud: getDateForEmploymentEndDate, cu 0001-01-01 cand lipseste);
 *  - setRelatedPersons: regulile se aplica doar daca prima companie e HOLDER, ca in legacy (cloud: doar daca are
 *    legalStructure nevid). Fara companii nu mai crapa (legacy: NPE pe companies.size(); cloud: isNotEmpty, pastrat).
 * Neschimbat, desi arata a bug (identic in legacy si cloud): o aplicatie fara lista de clienti (customers null) da
 * NPE in map (getCustomers().stream()), deci eroare de mapare si KO, chiar daca are companii.
 * Nu mai primeste CollectError / Signal / index / ProcessingContext: o exceptie de mapare e prinsa in RatMappingService.
 */
@Slf4j
public class LoanMapping {

    private LoanMapping() {
    }

    public static String genderTransform(String input) {
        if (Objects.nonNull(input)) {
            return input.equals(GenderType.MALE.getGenderCode()) ? "M" : "V";
        }

        log.error("Error mapping data. Input is not of type GenderType.");
        return null;
    }

    public static Loan map(Application application, Boolean isSanction) {
        setRelatedPersons(application);

        final com.bnp.pf.transformation.commons.api.message.input.Loan applicationLoan = application.getLoan();
        final Customer customer = applicationLoan.getCustomers().stream().findFirst().orElse(null);

        return Loan.builder()
                .companies(getCompanies(applicationLoan))
                .applicants(getApplicants(isSanction, applicationLoan))
                .amount(applicationLoan.getAmount())
                .productType(applicationLoan.getProductCommercialName())
                .duration(applicationLoan.getDurationInMonths())
                .salesChannel(applicationLoan.getBroker().getBusinessKey())
                .dealerCoc(applicationLoan.getBroker().getLegalRegistrationNumber())
                .salesChannelSubbroker(Objects.nonNull(applicationLoan.getSubBroker()) ? applicationLoan.getSubBroker().getBusinessKey() : StringUtils.EMPTY)
                .totalAmountCurrency(applicationLoan.getCurrency())
                .supplier(application.getSupplier())
                .scalAvailability(Objects.nonNull(customer) && Objects.nonNull(customer.getHasSanction()) ? "ok" : "scal_unavailable")
                .build();
    }

    private static List<Company> getCompanies(com.bnp.pf.transformation.commons.api.message.input.Loan applicationLoan) {
        final List<Organisation> companies = applicationLoan.getCompanies();
        List<Company> companyList = new ArrayList<>();
        if (Objects.nonNull(companies)) {
            companies.forEach(organisation -> {
                Company company = new Company();
                company.setHasVatLiability(true);
                company.setApplicantType(organisation.getApplicantType());
                final List<Email> emails = organisation.getEmails();
                if (CollectionUtils.isNotEmpty(emails)) {
                    company.setEmail(emails.get(0).getAddress());
                }
                company.setCompanyId(organisation.getBusinessKey());
                company.setBranchSbi(organisation.getSbiCode());
                company.setLegalStructure(organisation.getLegalStructure());
                company.setLegalRegistrationNumber(organisation.getLegalRegistrationNumber());
                company.setStatutoryName(organisation.getStatutoryName());
                company.setEstablishmentDate(getDate(organisation.getEstablishmentDate()));
                company.setCommunicationHalted(organisation.getCommunicationHalted());
                company.setSectorOfActivity(organisation.getSectorOfActivity());
                company.setIban(getValue(organisation.getIban()));
                company.setCommunicationPreference(organisation.getPreferedCommunicationType());
                company.setCountryOfEstablishment(organisation.getCountryOfResidence());
                final List<TelecomDevice> telecomDevices = organisation.getTelecomDevices();
                checkAndSetPhoneNumber(telecomDevices, company);
                company.setHasVatLiability(organisation.getHasVatLiability());

                final List<Address> addresses = organisation.getAddresses();
                List<com.bnpp.pf.transformation.ratproxy.datasource.model.Address> addressList = new ArrayList<>();
                addresses.forEach(address -> {
                    com.bnpp.pf.transformation.ratproxy.datasource.model.Address address1 = new com.bnpp.pf.transformation.ratproxy.datasource.model.Address();
                    address1.setAddress1(address.getAddressLine1());
                    address1.setAddress2(getValue(address.getAddressLine2()));
                    address1.setCity(address.getCity());
                    address1.setZipCode(address.getZipCode());
                    address1.setCountry(address.getIsoCountryCode());
                    address1.setType(address.getAddressType());
                    addressList.add(address1);
                });

                company.setAddresses(addressList);
                companyList.add(company);
            });
        }
        return companyList;
    }

    private static void checkAndSetPhoneNumber(List<TelecomDevice> telecomDevices, Company company) {
        if (CollectionUtils.isNotEmpty(telecomDevices)) {
            company.setPhoneNumber1(Objects.nonNull(telecomDevices.get(0)) ? telecomDevices.get(0).getDeviceNumber() : null);
            if (telecomDevices.size() > 1) {
                company.setPhoneNumber2(Objects.nonNull(telecomDevices.get(1)) ? telecomDevices.get(1).getDeviceNumber() : null);
            }
        }
    }

    public static LocalDate getDate(LocalDateTime date) {
        return Objects.nonNull(date) ? date.toLocalDate() : null;
    }

    private static List<Applicant> getApplicants(Boolean isSanction, com.bnp.pf.transformation.commons.api.message.input.Loan applicationLoan) {
        final List<Customer> customers = applicationLoan.getCustomers();
        List<Applicant> applicants = new ArrayList<>();
        if (Objects.nonNull(customers)) {
            customers.forEach(customer -> {
                final Email email = customer.getEmails()
                        .stream()
                        .findFirst()
                        .orElse(null);

                Applicant applicant = ApplicantBuilder.createApplicant(customer, email, isSanction);

                final List<TelecomDevice> telecomDevices = customer.getTelecomDevices();
                checkAndSetApplicantPhoneNumber(telecomDevices, applicant);

                applicant.setAddresses(customer.getAddresses().stream().map(address ->
                                com.bnpp.pf.transformation.ratproxy.datasource.model.Address.builder()
                                        .address1(address.getAddressLine1())
                                        .address2(getValue(address.getAddressLine2()))
                                        .city(address.getCity())
                                        .zipCode(address.getZipCode())
                                        .country(address.getIsoCountryCode())
                                        .type(address.getAddressType())
                                        .build())
                        .toList());

                applicant.setProfessions(customer.getEmployments()
                        .stream()
                        .map(employment ->
                                Profession.builder()
                                        .employerZipCode(employment.getEmployerZipCode())
                                        .contractType(employment.getContractType())
                                        .nettIncome(employment.getNetIncomeAmount())
                                        //.sbiCode(getValue(employment.getSbiCode()))
                                        .grossIncome(employment.getGrossIncomeAmount())
                                        .employerCountry(employment.getIsoEmployerCountryCode())
                                        .isIndependentProfessional(employment.isFreelance())
                                        .startDate(getDate(employment.getEmploymentStartDate()))
                                        .endDate(getDate(employment.getEmploymentEndDate()))
                                        .isDirector(employment.isDirector())
                                        .isSmo(employment.isSmo())
                                        .isUbo(employment.isUbo())
                                        .build())
                        .toList());

                applicant.setHasProofOfAddress(true);
                applicant.setHasSufficientFinancialAssets(applicationLoan.isHasSufficientFinancialAssets());
                applicants.add(applicant);
            });
        }
        return applicants;
    }

    private static void checkAndSetApplicantPhoneNumber(List<TelecomDevice> telecomDevices, Applicant applicant) {
        telecomDevices.forEach(telecomDevice -> {
            if (Objects.isNull(applicant.getPhoneNumber1())) {
                applicant.setPhoneNumber1(telecomDevice.getDeviceNumber());
            } else if (Objects.isNull(applicant.getPhoneNumber2())) {
                applicant.setPhoneNumber2(telecomDevice.getDeviceNumber());
            }
        });
    }

    public static String getValue(String value) {
        return Objects.nonNull(value) ? value : StringUtils.EMPTY;
    }

    private static void setRelatedPersons(Application application) {
        var companies = application.getLoan().getCompanies();

        if (CollectionUtils.isNotEmpty(companies)) {
            var customers = application.getLoan().getCustomers();
            var mainApp = companies.stream()
                    .findFirst()
                    .filter(organisation -> ApplicantType.HOLDER.getApplicant().equals(organisation.getApplicantType()))
                    .orElse(null);

            if (Objects.nonNull(mainApp)) {
                setDirectorOnCustomer(customers, mainApp);

                var relatedCompanies = companies.stream()
                        .filter(organisation -> !ApplicantType.HOLDER.getApplicant().equals(organisation.getApplicantType())).toList();
                if (LegalStructureType.EENMANSZAAK.getValue().equals(mainApp.getLegalStructure())
                        || LegalStructureType.VOF.getValue().equals(mainApp.getLegalStructure())
                        || LegalStructureType.COOPERATIE.getValue().equals(mainApp.getLegalStructure())) {
                    relatedCompanies.forEach(relatedCompany ->
                            relatedCompany.setApplicantType(ApplicantType.CO_HOLDER.getApplicant()));
                    customers.forEach(customer ->
                            customer.setApplicantType(ApplicantType.CO_HOLDER.getApplicant()));
                } else {
                    relatedCompanies.forEach(relatedCompany ->
                            relatedCompany.setApplicantType(ApplicantType.UNKNOWN.getApplicant()));
                    customers.forEach(customer ->
                            customer.setApplicantType(ApplicantType.UNKNOWN.getApplicant()));
                }
            }
        }
    }

    private static void setDirectorOnCustomer(List<Customer> customers, Organisation mainApp) {
        if (!(LegalStructureType.EENMANSZAAK.getValue().equals(mainApp.getLegalStructure()) || LegalStructureType.VOF.getValue().equals(mainApp.getLegalStructure()))) {
            customers.forEach(customer -> {
                if (ApplicantType.CO_HOLDER.getApplicant().equals(customer.getApplicantType()) && CollectionUtils.isNotEmpty(customer.getEmployments())) {
                    customer.getEmployments().get(0).setDirector(true);
                }
            });
        }
    }
}
