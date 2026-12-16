package com.bnpp.pf.transformation.sedproxy.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bnpp.pf.transformation.sedproxy.entity.CheckExpertiseEntity;

@Repository
public interface CheckExpertiseRepository extends JpaRepository<CheckExpertiseEntity, Integer> {

    /** Nou: randurile pentru businessKey si flowId, cel mai nou primul (pentru "data" trimisa catre Arval). */
    List<CheckExpertiseEntity> findAllByBusinessKeyAndFlowIdOrderByCreationDesc(String businessKey, String flowId);
}
