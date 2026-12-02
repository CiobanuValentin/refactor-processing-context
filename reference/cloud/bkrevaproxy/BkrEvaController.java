// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.controller;

/**
 * Controller used in RAT proxy for fetching data
 */
@RestController
@RequiredArgsConstructor
public class BkrEvaController {
    private final MappingService mappingService;

    @GetMapping("/getEvaPerson")
    public GeneralProxyObsDto getEvaPerson(String businessKey, String flowId) {
        return mappingService.fetchCheckEvaPerson(businessKey, flowId);
    }

    @GetMapping("/getEvaCompany")
    public GeneralProxyObsDto getEvaCompany(String businessKey, String flowId) {
        return mappingService.fetchCheckEvaCompany(businessKey, flowId);
    }
}
