package com.financepro.repository;

import com.financepro.model.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

public interface ExpenseRepository extends JpaRepository<Expense, Integer> {

    /** Filtered list. Any filter left null is ignored (same as "All" in the PHP page). */
    @Query("""
            select i from Expense i join i.category c
            where i.userId = :uid
              and (:month is null or extract(month from i.date) = :month)
              and (:year is null or extract(year from i.date) = :year)
              and (:catId is null or c.id = :catId)
              and (:search is null or lower(i.description) like lower(concat('%', :search, '%'))
                                   or lower(c.name) like lower(concat('%', :search, '%')))
            order by i.date desc, i.id desc""")
    Page<Expense> search(@Param("uid") int uid, @Param("month") Integer month, @Param("year") Integer year,
                        @Param("catId") Integer catId, @Param("search") String search, Pageable pageable);

    @Query("""
            select coalesce(sum(i.amount), 0) from Expense i join i.category c
            where i.userId = :uid
              and (:month is null or extract(month from i.date) = :month)
              and (:year is null or extract(year from i.date) = :year)
              and (:catId is null or c.id = :catId)
              and (:search is null or lower(i.description) like lower(concat('%', :search, '%'))
                                   or lower(c.name) like lower(concat('%', :search, '%')))""")
    BigDecimal searchTotal(@Param("uid") int uid, @Param("month") Integer month, @Param("year") Integer year,
                           @Param("catId") Integer catId, @Param("search") String search);

    /** Deletes only if the row belongs to this user. Returns rows deleted (0 or 1). */
    @Modifying
    @Transactional
    @Query("delete from Expense i where i.id = :id and i.userId = :uid")
    int deleteOwned(@Param("id") int id, @Param("uid") int uid);
}
