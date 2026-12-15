package com.bnpp.pf.transformation.ratproxy.repository;

import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanComplianceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Neschimbat (cloud). */
@Repository
public interface CheckLoanComplianceRepository extends JpaRepository<CheckLoanComplianceEntity, Integer> {
}
