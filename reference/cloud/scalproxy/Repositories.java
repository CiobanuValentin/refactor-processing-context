// Transcris din poze (04.12) - cloud scalproxy, doar referinta. Trei fisiere in proiect, puse impreuna aici.
package com.bnp.pf.transformation.scalproxy.repository;

// --- CheckEntityRepository.java
import com.bnp.pf.transformation.scalproxy.entity.CheckEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CheckEntityRepository extends JpaRepository<CheckEntity, String> {
    Optional<CheckEntity> findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}

// --- CheckPersonInitialRepository.java
@Repository
public interface CheckPersonInitialRepository extends JpaRepository<CheckPersonInitialEntity, String> {
    Optional<CheckPersonInitialEntity> findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}

// --- CheckPersonRepository.java
@Repository
public interface CheckPersonRepository extends JpaRepository<CheckPersonEntity, String> {
    Optional<CheckPersonEntity> findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}
