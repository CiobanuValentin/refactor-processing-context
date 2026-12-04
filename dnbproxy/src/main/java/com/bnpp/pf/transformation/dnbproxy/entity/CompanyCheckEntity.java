package com.bnpp.pf.transformation.dnbproxy.entity;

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

// Neschimbat. Inlocuieste documentul Elasticsearch "dnb_data_companycheck" (CompanyCheckDto) din legacy.
@Getter
@Setter
@ToString
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "COMPANY_CHECK")
public class CompanyCheckEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "company_check_gen")
    @SequenceGenerator(name = "company_check_gen", sequenceName = "company_check_seq")
    private Integer id;

    @Column(name = "FLOW_ID")
    private String flowId;
    @CreatedDate
    @Column(name = "CREATION")
    private LocalDateTime creation;
    @Column(name = "BUSINESS_KEY")
    private String businessKey;
    @Column(name = "REQUEST_COMPANY_JSON", length = 100000)
    private String requestCompanyJson;
    @Column(name = "RESPONSE_ROOT_JSON", length = 100000)
    private String responseRootJson;
    @Column(name = "ERROR_HANDLER_JSON", length = 100000)
    private String errorHandlerJson;
}
