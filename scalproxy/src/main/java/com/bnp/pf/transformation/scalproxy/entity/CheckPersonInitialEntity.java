package com.bnp.pf.transformation.scalproxy.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

// Neschimbat.
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "CHECK_PERSON_INITIAL")
public class CheckPersonInitialEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "check_person_initial_gen")
    @SequenceGenerator(name = "check_person_initial_gen", sequenceName = "check_person_initial_seq")
    private Integer id;

    @Column(name = "FLOW_ID")
    private String flowId;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    private LocalDateTime createdDate;

    @Column(name = "BUSINESS_KEY")
    private String businessKey;

    @Column(name = "REQUEST_PERSON_INITIAL_JSON", length = 100000)
    private String requestPersonInitialJson;

    @Column(name = "RESPONSE_PERSON_INITIAL_JSON", length = 100000)
    private String responsePersonInitialJson;

    @Column(name = "ERROR_HANDLER_JSON", length = 100000)
    private String errorHandlerJson;
}
