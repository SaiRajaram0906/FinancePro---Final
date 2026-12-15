package com.financepro.user.budget;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class BudgetForm {
    @NotNull(message = "Please select a category.")
    private Integer categoryId;

    @NotNull(message = "Budget amount is required.")
    @DecimalMin(value = "1", message = "Budget amount must be greater than 0.")
    private BigDecimal amount;

    @NotNull @Min(1) @Max(12)
    private Integer month;

    @NotNull
    private Integer year;
}
