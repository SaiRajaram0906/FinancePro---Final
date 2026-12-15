package com.financepro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Maps `financial_goals` (created by database/migrations/erp_upgrade.sql in the PHP project). */
@Entity
@Table(name = "financial_goals")
@Getter @Setter @NoArgsConstructor
public class FinancialGoal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "goal_id")
    private Integer id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "goal_name", nullable = false, length = 100)
    private String name;

    @Column(name = "target_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal targetAmount;

    @Column(name = "saved_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal savedAmount = BigDecimal.ZERO;

    @Column(nullable = false)
    private LocalDate deadline;

    @Enumerated(EnumType.STRING)
    private GoalPriority priority = GoalPriority.Medium;

    /** Percent saved, 0 to 100. */
    public int getPercent() {
        if (targetAmount == null || targetAmount.signum() <= 0) return 0;
        int pct = savedAmount.multiply(BigDecimal.valueOf(100))
                .divide(targetAmount, 0, RoundingMode.HALF_UP).intValue();
        return Math.max(0, Math.min(100, pct));
    }

    public BigDecimal getRemaining() {
        return targetAmount.subtract(savedAmount).max(BigDecimal.ZERO);
    }

    public long getDaysLeft() {
        return ChronoUnit.DAYS.between(LocalDate.now(), deadline);
    }
}
