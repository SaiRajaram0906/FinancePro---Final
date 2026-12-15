package com.financepro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Maps `invoices` (GST columns are added by db/patch.sql if missing). */
@Entity
@Table(name = "invoices")
@Getter @Setter @NoArgsConstructor
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "invoice_id")
    private Integer id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "invoice_number", nullable = false, unique = true, length = 30)
    private String number;

    @Column(name = "customer_name", nullable = false, length = 100)
    private String customerName;

    @Column(name = "customer_email", length = 150)
    private String customerEmail;

    @Column(name = "customer_phone", length = 15)
    private String customerPhone;

    @Column(name = "customer_address")
    private String customerAddress;

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    /** intra_state (CGST+SGST), union_territory (CGST+UTGST) or inter_state (IGST) */
    @Enumerated(EnumType.STRING)
    @Column(name = "gst_type")
    private GstType gstType = GstType.intra_state;

    @Column(name = "cgst_percent", precision = 5, scale = 2) private BigDecimal cgstPercent = BigDecimal.ZERO;
    @Column(name = "sgst_percent", precision = 5, scale = 2) private BigDecimal sgstPercent = BigDecimal.ZERO;
    @Column(name = "utgst_percent", precision = 5, scale = 2) private BigDecimal utgstPercent = BigDecimal.ZERO;
    @Column(name = "igst_percent", precision = 5, scale = 2) private BigDecimal igstPercent = BigDecimal.ZERO;

    @Column(name = "cgst_amount", nullable = false, precision = 12, scale = 2) private BigDecimal cgstAmount = BigDecimal.ZERO;
    @Column(name = "sgst_amount", nullable = false, precision = 12, scale = 2) private BigDecimal sgstAmount = BigDecimal.ZERO;
    @Column(name = "utgst_amount", nullable = false, precision = 12, scale = 2) private BigDecimal utgstAmount = BigDecimal.ZERO;
    @Column(name = "igst_amount", nullable = false, precision = 12, scale = 2) private BigDecimal igstAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal subtotal = BigDecimal.ZERO;
    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2) private BigDecimal taxAmount = BigDecimal.ZERO;
    @Column(name = "grand_total", nullable = false, precision = 12, scale = 2) private BigDecimal grandTotal = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvoiceStatus status = InvoiceStatus.unpaid;

    @Column(length = 255)
    private String notes;

    /** Items are saved and deleted together with the invoice. */
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id")
    private List<InvoiceItem> items = new ArrayList<>();

    public enum GstType { intra_state, union_territory, inter_state }

    public enum InvoiceStatus { paid, unpaid, partial }
}
