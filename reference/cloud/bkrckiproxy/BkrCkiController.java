// REFERINTA - cod existent (cloud, bkrckiproxy, branch arval), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile; liniile taiate: /* ...taiat */.
package com.bnpp.pf.transformation.ckiproxy.controller;

/**
 * Controller used in RAT proxy for fetching data
 */
@RestController
@RequiredArgsConstructor
public class BkrCkiController {

    private final MappingService mappingService;

    @GetMapping("/checkCki")
    public GeneralProxyObsDto getCheckCkiRequestAndResponse(@RequestParam String businessKey, @RequestParam String flowId) {
        return mappingService.fetchCheckCkiRequestAndResponse(businessKey, flowId);
    }
}

// repository/CheckCkiRequestAndResponseRepository:
// @Repository
// public interface CheckCkiRequestAndResponseRepository extends JpaRepository<CheckCkiRequestAndResponseEntity, Integer> {
//     Optional<CheckCkiRequestAndResponseEntity> findTopByBusinessKeyAndFlowIdOrderByCreationDesc(String businessKey, String flowId);
// }
//
// kafka/KafkaPublisher: identic cu cel din celelalte proxy-uri (publishToKafka + arvalPublishToKafka cu
// ArvalOrchestrationMessage si OrchestrationMetaDataHandler.arvalAddMetaData); se sterge, exista in common.
