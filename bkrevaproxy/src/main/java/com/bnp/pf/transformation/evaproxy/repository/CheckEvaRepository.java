package com.bnp.pf.transformation.evaproxy.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bnp.pf.transformation.evaproxy.entity.CheckEvaEntity;

@Repository
public interface CheckEvaRepository extends JpaRepository<CheckEvaEntity, String> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc. */
    List<CheckEvaEntity> findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}
