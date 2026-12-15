package com.financepro.user.goal;

import com.financepro.model.GoalPriority;
import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class GoalForm {
    @NotBlank(message = "Goal name is required.")
    @Size(max = 100, message = "Goal name is too long.")
    private String name;

    @NotNull(message = "Target amount is required.")
    @DecimalMin(value = "1", message = "Target amount must be greater than 0.")
    private BigDecimal targetAmount;

    @DecimalMin(value = "0", message = "Saved amount cannot be negative.")
    private BigDecimal savedAmount = BigDecimal.ZERO;

    @NotNull(message = "Deadline is required.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate deadline;

    private GoalPriority priority = GoalPriority.Medium;
}
