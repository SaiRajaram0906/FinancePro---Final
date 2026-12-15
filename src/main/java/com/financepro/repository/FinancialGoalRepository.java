package com.financepro.repository;

import com.financepro.model.FinancialGoal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface FinancialGoalRepository extends JpaRepository<FinancialGoal, Integer> {

    List<FinancialGoal> findByUserIdOrderByPriorityDescDeadlineAsc(Integer userId);

    Optional<FinancialGoal> findByIdAndUserId(Integer id, Integer userId);

    @Modifying
    @Transactional
    @Query("delete from FinancialGoal g where g.id = :id and g.userId = :uid")
    int deleteOwned(@Param("id") int id, @Param("uid") int uid);
}
