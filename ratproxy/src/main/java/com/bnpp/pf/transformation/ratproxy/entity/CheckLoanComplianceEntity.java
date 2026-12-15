package com.bnpp.pf.transformation.ratproxy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/** Neschimbat (cloud). */
@Getter
@Setter
@ToString
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "CHECK_LOAN_COMPLIANCE")
public class CheckLoanComplianceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "check_loan_compliance_gen")
    @SequenceGenerator(name = "check_loan_compliance_gen", sequenceName = "check_loan_compliance_seq")
    private Integer id;

    @Column(name = "FLOW_ID")
    private String flowId;
    @CreatedDate
    @Column(name = "CREATION")
    private LocalDateTime creation;
    @Column(name = "BUSINESS_KEY")
    private String businessKey;
    @Column(name = "REQUEST_LOAN_JSON", length = 100000)
    private String requestLoanJson;
    @Column(name = "RAT_RESPONSE")
    private Boolean ratResponse;
    @Column(name = "ERROR_HANDLER_JSON", length = 100000)
    private String errorHandlerJson;
}
