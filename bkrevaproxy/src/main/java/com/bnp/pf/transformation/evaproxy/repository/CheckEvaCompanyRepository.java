package com.bnp.pf.transformation.evaproxy.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bnp.pf.transformation.evaproxy.entity.CheckEvaCompanyEntity;

@Repository
public interface CheckEvaCompanyRepository extends JpaRepository<CheckEvaCompanyEntity, String> {
    /** Toate randurile, cel mai nou primul; inlocuieste findTopByBusinessKeyAndFlowIdOrderByCreatedDateDesc. */
    List<CheckEvaCompanyEntity> findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(String businessKey, String flowId);
}
