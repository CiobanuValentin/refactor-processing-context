package com.bnpp.pf.transformation.dnbproxy.repository;

import com.bnpp.pf.transformation.dnbproxy.entity.CompanyEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CompanyEventRepository extends JpaRepository<CompanyEventEntity, Integer> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreationDesc. */
    List<CompanyEventEntity> findAllByBusinessKeyAndFlowIdOrderByCreationDesc(String businessKey, String flowId);
}
