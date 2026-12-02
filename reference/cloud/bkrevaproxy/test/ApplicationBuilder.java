// REFERINTA - test existent (cloud, bkrevaproxy), transcris partial din pozele din 02.12 (liniile 1-54, 91-132, 150-186).
// Neschimbat la migrare. Ce conteaza pentru teste: businessKey "777", un client cu data de nastere, o companie.
package com.bnp.pf.transformation.evaproxy.builder;

@UtilityClass
public class ApplicationBuilder {

    public Application createApplication() {
        /* ...classificationResults, errorMessages, riskAssessment */
        Organisation organisation = Organisation.builder()
                .website("website")
                .statutoryName("statutoryName")
                .countryOfResidence("ROMANIA")
                .legalRegistrationNumber("678")
                /* ...restul campurilor */
                .build();
        /* ...riskProfile, ckiParameters, sedParameters */

        Address address = new Address();
        address.setAddressLine1("addressLine1");
        address.setAddressType("addressType");
        address.setCity("Bucharest");
        address.setZipCode("123456");
        address.setIsoCountryCode("isoCountryCode");
        address.setStreetName("streetName");

        Customer customer = new Customer();
        customer.setBusinessKey("456");
        customer.setBirthDate(LocalDateTime.of(1986, 3, 29, 1, 1, 1));
        customer.setFirstName("Ahmed-Amine");
        customer.setLastName("BOULIFA");
        customer.setBirthCity("Safi");
        customer.setGenderType(GenderType.MALE.getGender());
        customer.setChildrenNumber(0);
        customer.setAddresses(List.of(address));

        return Application.builder()
                .hasPartner(true)
                .hasCosigner(false)
                .businessKey("777")
                .skipCommand(Collections.singletonList("skipCommand"))
                /* ... */
                .loan(Loan.builder()
                        /* ... */
                        .applicantType("applicantType")
                        .broker(organisation)
                        .subBroker(organisation)
                        .customers(List.of(customer))
                        .companies(List.of(organisation))
                        .cumulativeOtherIncome(4)
                        .build())
                .scoringResult(ScoringResult.builder()/* ... */.build())
                .mainDriver(true)
                .ckiParameters(ckiParameters)
                .sedParameters(sedParameters)
                .build();
    }
}
