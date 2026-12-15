package com.financepro.repository;

import com.financepro.model.Budget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface BudgetRepository extends JpaRepository<Budget, Integer> {

    @Query("select b from Budget b where b.userId = :uid and b.month = :month and b.year = :year order by b.category.name")
    List<Budget> findForMonth(@Param("uid") int uid, @Param("month") int month, @Param("year") int year);

    @Query("select b from Budget b where b.userId = :uid and b.category.id = :catId and b.month = :month and b.year = :year")
    Optional<Budget> findOne(@Param("uid") int uid, @Param("catId") int catId,
                             @Param("month") int month, @Param("year") int year);

    @Modifying
    @Transactional
    @Query("delete from Budget b where b.id = :id and b.userId = :uid")
    int deleteOwned(@Param("id") int id, @Param("uid") int uid);
}
