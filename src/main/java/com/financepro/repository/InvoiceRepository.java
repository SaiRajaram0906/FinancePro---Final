package com.financepro.repository;

import com.financepro.model.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Integer> {
    List<Invoice> findByUserIdOrderByInvoiceDateDescIdDesc(Integer userId);
    Optional<Invoice> findByIdAndUserId(Integer id, Integer userId);
}
