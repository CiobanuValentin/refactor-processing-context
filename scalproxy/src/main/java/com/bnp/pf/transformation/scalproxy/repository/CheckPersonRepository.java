package com.bnp.pf.transformation.scalproxy.repository;

import com.bnp.pf.transformation.scalproxy.entity.CheckPersonEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CheckPersonRepository extends JpaRepository<CheckPersonEntity, String> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc. */
    List<CheckPersonEntity> findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}
