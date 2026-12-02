// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.repository;

@Repository
public interface CheckEvaCompanyRepository extends JpaRepository<CheckEvaCompanyEntity, String> {
    Optional<CheckEvaCompanyEntity> findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}

@Repository
public interface CheckEvaRepository extends JpaRepository<CheckEvaEntity, String> {
    Optional<CheckEvaEntity> findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}
