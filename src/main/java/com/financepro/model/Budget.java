package com.financepro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;

/** Maps `budget`: one row per user, category, month and year (unique key uniq_budget). */
@Entity
@Table(name = "budget")
@Getter @Setter @NoArgsConstructor
public class Budget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "budget_id")
    private Integer id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "budget_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** TINYINT in MySQL, 1 to 12 */
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "budget_month", nullable = false)
    private Integer month;

    /** SMALLINT in MySQL */
    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "budget_year", nullable = false)
    private Integer year;
}
