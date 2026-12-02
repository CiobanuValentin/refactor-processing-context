// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// ATENTIE: FLOW_ID are unique = true, dar se salveaza un rand pentru fiecare client de pe acelasi flow.
package com.bnp.pf.transformation.evaproxy.entity;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "CHECK_EVA_ENTITY")
public class CheckEvaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "check_eva_entity_gen")
    @SequenceGenerator(name = "check_eva_entity_gen", sequenceName = "check_eva_entity_seq")
    private Integer id;

    @Column(name = "FLOW_ID", unique = true)
    private String flowId;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    private LocalDateTime createdDate;

    @Column(name = "BUSINESS_KEY")
    private String businessKey;

    @Column(name = "REQUEST_CHECK_EVA_JSON", length = 100000)
    private String requestCheckEvaJson;

    @Column(name = "RESPONSE_CHECK_EVA_JSON", length = 100000)
    private String responseCheckEvaJson;

    @Column(name = "ERROR_HANDLER_JSON", length = 100000)
    private String errorHandlerJson;
}
