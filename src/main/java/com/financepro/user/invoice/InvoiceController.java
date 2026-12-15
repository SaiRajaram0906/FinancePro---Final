package com.financepro.user.invoice;

import com.financepro.common.AuditService;
import com.financepro.common.NotificationService;
import com.financepro.model.Invoice;
import com.financepro.model.InvoiceItem;
import com.financepro.repository.InvoiceRepository;
import com.financepro.repository.UserRepository;
import com.financepro.security.FpUserDetails;
import com.financepro.user.account.UserSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Invoices list, create, view/print, status, delete (was user/invoices.php + invoice_view.php). */
@Controller
@RequestMapping("/user/invoices")
@RequiredArgsConstructor
public class InvoiceController {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final InvoiceRepository invoices;
    private final UserRepository users;
    private final UserSettingsService settings;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final NotificationService notifications;

    @GetMapping
    public String list(@AuthenticationPrincipal FpUserDetails me, Model model) {
        List<Invoice> list = invoices.findByUserIdOrderByInvoiceDateDescIdDesc(me.getUserId());
        model.addAttribute("invoices", list);
        model.addAttribute("totalBilled", list.stream().map(Invoice::getGrandTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        model.addAttribute("totalUnpaid", list.stream().filter(i -> i.getStatus() != Invoice.InvoiceStatus.paid)
                .map(Invoice::getGrandTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        model.addAttribute("s", settings.get(me.getUserId()));
        model.addAttribute("today", LocalDate.now());
        page(model, "Invoices", "Create and manage GST invoices");
        return "user/invoices";
    }

    /** The item rows arrive as parallel lists: productName[], quantity[], unitPrice[]. */
    @PostMapping
    @Transactional
    public String create(@AuthenticationPrincipal FpUserDetails me,
                         @RequestParam(defaultValue = "") String customerName, @RequestParam(required = false) String customerEmail,
                         @RequestParam(required = false) String customerPhone, @RequestParam(required = false) String customerAddress,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate invoiceDate,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueDate,
                         @RequestParam(defaultValue = "intra_state") Invoice.GstType gstType,
                         @RequestParam(defaultValue = "0") BigDecimal cgstPercent, @RequestParam(defaultValue = "0") BigDecimal sgstPercent,
                         @RequestParam(defaultValue = "0") BigDecimal utgstPercent, @RequestParam(defaultValue = "0") BigDecimal igstPercent,
                         @RequestParam(defaultValue = "unpaid") Invoice.InvoiceStatus status,
                         @RequestParam(required = false) String notes,
                         @RequestParam(name = "productName", required = false) List<String> names,
                         @RequestParam(name = "quantity", required = false) List<String> qtys,
                         @RequestParam(name = "unitPrice", required = false) List<String> prices,
                         RedirectAttributes flash) {
        List<String> errors = new ArrayList<>();
        if (invoiceDate == null) invoiceDate = LocalDate.now();
        if (customerName == null || customerName.isBlank()) errors.add("Customer name is required.");
        for (BigDecimal p : List.of(cgstPercent, sgstPercent, utgstPercent, igstPercent)) {
            if (p.signum() < 0 || p.compareTo(BigDecimal.valueOf(50)) > 0) { errors.add("GST rates must be between 0 and 50."); break; }
        }
        Invoice inv = new Invoice();
        BigDecimal subtotal = BigDecimal.ZERO;
        if (names != null) {
            for (int i = 0; i < names.size(); i++) {
                String n = names.get(i) == null ? "" : names.get(i).trim();
                if (n.isEmpty()) continue;
                // Read quantity and price leniently, so "2.0" or an empty box never crashes the page
                int qty = Math.max(1, number(qtys, i, BigDecimal.ONE).intValue());
                BigDecimal price = number(prices, i, BigDecimal.ZERO).max(BigDecimal.ZERO);
                InvoiceItem it = new InvoiceItem();
                it.setInvoice(inv);
                it.setProductName(n.length() > 150 ? n.substring(0, 150) : n);
                it.setQuantity(qty);
                it.setUnitPrice(price);
                it.setLineTotal(price.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP));
                inv.getItems().add(it);
                subtotal = subtotal.add(it.getLineTotal());
            }
        }
        if (inv.getItems().isEmpty()) errors.add("Add at least one item.");
        if (!errors.isEmpty()) {
            flash.addFlashAttribute("error", String.join(" ", errors));
            return "redirect:/user/invoices";
        }

        // Only the taxes that apply to this GST type are kept (same rules as invoices.php)
        switch (gstType) {
            case intra_state -> { utgstPercent = BigDecimal.ZERO; igstPercent = BigDecimal.ZERO; }
            case union_territory -> { sgstPercent = BigDecimal.ZERO; igstPercent = BigDecimal.ZERO; }
            case inter_state -> { cgstPercent = BigDecimal.ZERO; sgstPercent = BigDecimal.ZERO; utgstPercent = BigDecimal.ZERO; }
        }
        inv.setUserId(me.getUserId());
        inv.setNumber(nextNumber(invoiceDate.getYear()));
        inv.setCustomerName(customerName.trim());
        inv.setCustomerEmail(blankToNull(customerEmail));
        inv.setCustomerPhone(blankToNull(customerPhone));
        inv.setCustomerAddress(blankToNull(customerAddress));
        inv.setInvoiceDate(invoiceDate);
        inv.setDueDate(dueDate);
        inv.setGstType(gstType);
        inv.setCgstPercent(cgstPercent); inv.setSgstPercent(sgstPercent);
        inv.setUtgstPercent(utgstPercent); inv.setIgstPercent(igstPercent);
        inv.setCgstAmount(tax(subtotal, cgstPercent)); inv.setSgstAmount(tax(subtotal, sgstPercent));
        inv.setUtgstAmount(tax(subtotal, utgstPercent)); inv.setIgstAmount(tax(subtotal, igstPercent));
        inv.setSubtotal(subtotal);
        inv.setTaxAmount(inv.getCgstAmount().add(inv.getSgstAmount()).add(inv.getUtgstAmount()).add(inv.getIgstAmount()));
        inv.setGrandTotal(subtotal.add(inv.getTaxAmount()));
        inv.setStatus(status);
        inv.setNotes(blankToNull(notes));
        invoices.save(inv);

        audit.log(me.getUserId(), "create", "invoices", inv.getId(), "Created invoice " + inv.getNumber());
        notifications.add(me.getUserId(), "success", "Invoice Generated", "Invoice " + inv.getNumber() + " was created for " + inv.getCustomerName() + ".");
        flash.addFlashAttribute("success", "Invoice " + inv.getNumber() + " created!");
        return "redirect:/user/invoices/" + inv.getId();
    }

    @GetMapping("/{id}")
    public String view(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, Model model, RedirectAttributes flash) {
        var inv = invoices.findByIdAndUserId(id, me.getUserId());
        if (inv.isEmpty()) {
            flash.addFlashAttribute("error", "Invoice not found.");
            return "redirect:/user/invoices";
        }
        model.addAttribute("inv", inv.get());
        model.addAttribute("owner", users.findById(me.getUserId()).orElseThrow());
        model.addAttribute("s", settings.get(me.getUserId()));
        page(model, inv.get().getNumber(), "Invoice");
        return "user/invoice-view";
    }

    @PostMapping("/{id}/status")
    public String status(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id,
                         @RequestParam Invoice.InvoiceStatus status, RedirectAttributes flash) {
        invoices.findByIdAndUserId(id, me.getUserId()).ifPresent(inv -> {
            inv.setStatus(status);
            invoices.save(inv);
            audit.log(me.getUserId(), "update", "invoices", id, "Marked " + inv.getNumber() + " as " + status);
            flash.addFlashAttribute("success", inv.getNumber() + " marked as " + status + ".");
        });
        return "redirect:/user/invoices";
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, RedirectAttributes flash) {
        invoices.findByIdAndUserId(id, me.getUserId()).ifPresent(inv -> {
            invoices.delete(inv);
            audit.log(me.getUserId(), "delete", "invoices", id, "Deleted invoice " + inv.getNumber());
            flash.addFlashAttribute("success", "Invoice " + inv.getNumber() + " deleted.");
        });
        return "redirect:/user/invoices";
    }

    /** INV-2026-0007: the highest number used this year + 1 (invoice numbers are unique across all users). */
    private String nextNumber(int year) {
        Integer max = jdbc.queryForObject(
                "SELECT COALESCE(MAX(CAST(SUBSTRING_INDEX(invoice_number, '-', -1) AS UNSIGNED)), 0) FROM invoices WHERE invoice_number LIKE ?",
                Integer.class, "INV-" + year + "-%");
        return String.format("INV-%d-%04d", year, (max == null ? 0 : max) + 1);
    }

    private static BigDecimal tax(BigDecimal base, BigDecimal pct) {
        return base.multiply(pct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private static void page(Model model, String title, String subtitle) {
        model.addAttribute("activePage", "invoices");
        model.addAttribute("pageTitle", title);
        model.addAttribute("pageSubtitle", subtitle);
    }

    /** The i-th number of a list of form values, or the fallback when it is missing or not a number. */
    private static BigDecimal number(List<String> values, int i, BigDecimal fallback) {
        if (values == null || i >= values.size() || values.get(i) == null || values.get(i).isBlank()) return fallback;
        try {
            return new BigDecimal(values.get(i).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
