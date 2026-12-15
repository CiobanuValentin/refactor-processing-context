package com.bnpp.pf.transformation.ratproxy.builder;

import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.message.input.Address;
import com.bnp.pf.transformation.commons.api.message.input.ApplicantType;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.Broker;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Email;
import com.bnp.pf.transformation.commons.api.message.input.Employment;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnp.pf.transformation.orchestrator.avro.OrchestrationMessage;
import com.bnp.pf.transformation.orchestrator.avro.Signal;
import com.bnpp.pf.pfeventstreamsplatform.Metadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Construieste ProxyContext din mesaj, ca in listener, si o aplicatie minima pe care LoanMapping o poate mapa.
 * TODO: importurile pentru Broker, Email, Employment, Address sunt presupuse (message.input, ca Customer).
 */
public final class ContextBuilder {
    public static final String CORRELATION = "corr-123";
    public static final String PROXY_NAME = "RAT";
    public static final String FLOW_ID = "FLOW-1";
    public static final String PRODUCER = "producer";
    public static final String COMMAND = "rat";
    public static final String BUSINESS_KEY = "123456";
    public static final String CUSTOMER_KEY = "C-1";
    public static final String COMPANY_KEY = "O-1";

    private ContextBuilder() {
    }

    public static OrchestrationMessage message(String flowId, String command, Map<CharSequence, CharSequence> properties) {
        Signal signal = new Signal();
        signal.setFlowId(flowId);
        signal.setCommand(command);
        signal.setProperties(properties);
        Metadata metadata = new Metadata();
        metadata.setProducer(PRODUCER);
        return OrchestrationMessage.newBuilder()
                .setData(signal)
                .setMetadata(metadata)
                .build();
    }

    /** Context dupa validare: aplicatia e deja pusa in context. */
    public static ProxyContext context(Application application) {
        ProxyContext ctx = ProxyContext.of(message(FLOW_ID, COMMAND, Map.of()), CORRELATION, PROXY_NAME);
        ctx.setApplication(application);
        return ctx;
    }

    /** Aplicatie cu un client (CUSTOMER_KEY, co-holder, cu un loc de munca) si, optional, o companie HOLDER. */
    public static Application application(String holderLegalStructure) {
        Customer customer = customer(CUSTOMER_KEY);

        Loan loan = new Loan();
        loan.setCurrency("EUR");
        loan.setAmount(10000);
        loan.setDurationInMonths(24);
        Broker broker = new Broker();
        broker.setBusinessKey("BROKER-1");
        broker.setLegalRegistrationNumber("COC-1");
        loan.setBroker(broker);
        loan.setCustomers(new ArrayList<>(List.of(customer)));
        if (java.util.Objects.nonNull(holderLegalStructure)) {
            loan.setCompanies(new ArrayList<>(List.of(company(COMPANY_KEY, holderLegalStructure))));
        }

        Application application = new Application();
        application.setBusinessKey(BUSINESS_KEY);
        application.setLoan(loan);
        return application;
    }

    public static Customer customer(String businessKey) {
        Customer customer = new Customer();
        customer.setBusinessKey(businessKey);
        customer.setApplicantType(ApplicantType.CO_HOLDER.getApplicant());
        customer.setEmails(new ArrayList<Email>());
        customer.setTelecomDevices(new ArrayList<>());
        customer.setAddresses(new ArrayList<Address>());
        customer.setEmployments(new ArrayList<>(List.of(new Employment())));
        return customer;
    }

    public static Organisation company(String businessKey, String legalStructure) {
        Organisation organisation = new Organisation();
        organisation.setBusinessKey(businessKey);
        organisation.setApplicantType(ApplicantType.HOLDER.getApplicant());
        organisation.setLegalStructure(legalStructure);
        organisation.setAddresses(new ArrayList<>());
        return organisation;
    }
}
