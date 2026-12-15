package com.financepro.user;

import com.financepro.model.PaymentMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The "Add Income" / "Add Expense" form. Both pages use the same fields. */
@Data
public class EntryForm {

    @NotNull(message = "Amount is required.")
    @DecimalMin(value = "0.01", message = "Amount must be greater than 0.")
    private BigDecimal amount;

    @NotNull(message = "Please select a category.")
    private Integer categoryId;

    @NotNull(message = "Please select a date.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date = LocalDate.now();

    private PaymentMode paymentMode = PaymentMode.cash;

    @Size(max = 255, message = "Description is too long.")
    private String description;
}
