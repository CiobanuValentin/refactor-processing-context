package com.bnpp.pf.transformation.ratproxy.datasource;

import com.bnpp.pf.transformation.ratproxy.datasource.model.Loan;
import com.bnpp.pf.transformation.ratproxy.datasource.model.Risk;

/**
 * Schimbat: metodele nu mai primesc CollectError / index / Signal / ProcessingContext.
 * La eroare arunca; RatMappingService pune eroarea in ProxyContext, o singura data.
 */
public interface BNPParibasCloverLeafAPI {

    Risk getScoreWithHttpMessages(String applicationId);

    Boolean putSanctionWithHttpMessages(String applicationId, Loan loan);

    Boolean putComplianceCompanyWithHttpMessages(String applicationId, Loan loan);

    Boolean putComplianceWithHttpMessages(String applicationId, Loan loan);

    String ping();
}
