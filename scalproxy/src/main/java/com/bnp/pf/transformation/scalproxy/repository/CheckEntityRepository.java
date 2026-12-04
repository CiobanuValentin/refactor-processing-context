package com.bnp.pf.transformation.scalproxy.repository;

import com.bnp.pf.transformation.scalproxy.entity.CheckEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CheckEntityRepository extends JpaRepository<CheckEntity, String> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc. */
    List<CheckEntity> findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}
