package com.bnpp.pf.transformation.ckiproxy.repository;

import com.bnpp.pf.transformation.ckiproxy.entity.CheckCkiRequestAndResponseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CheckCkiRequestAndResponseRepository extends JpaRepository<CheckCkiRequestAndResponseEntity, Integer> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreationDesc. */
    List<CheckCkiRequestAndResponseEntity> findAllByBusinessKeyAndFlowIdOrderByCreationDesc(String businessKey, String flowId);
}
