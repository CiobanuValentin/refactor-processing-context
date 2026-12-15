package com.bnpp.pf.transformation.ratproxy.repository;

import com.bnpp.pf.transformation.ratproxy.entity.CheckLoanSanctionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Neschimbat (cloud). */
@Repository
public interface CheckLoanSanctionRepository extends JpaRepository<CheckLoanSanctionEntity, Integer> {
}
