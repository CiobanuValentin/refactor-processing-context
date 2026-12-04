package com.bnpp.pf.transformation.dnbproxy.repository;

import com.bnpp.pf.transformation.dnbproxy.entity.CompanyCheckEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CompanyCheckRepository extends JpaRepository<CompanyCheckEntity, Integer> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreationDesc. */
    List<CompanyCheckEntity> findAllByBusinessKeyAndFlowIdOrderByCreationDesc(String businessKey, String flowId);
}
