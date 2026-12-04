package com.bnp.pf.transformation.scalproxy.repository;

import com.bnp.pf.transformation.scalproxy.entity.CheckPersonInitialEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CheckPersonInitialRepository extends JpaRepository<CheckPersonInitialEntity, String> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc. */
    List<CheckPersonInitialEntity> findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}
