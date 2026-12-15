package com.financepro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Maps `categories`: the shared category list for income and expenses. */
@Entity
@Table(name = "categories")
@Getter @Setter @NoArgsConstructor
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "category_id")
    private Integer id;

    @Column(name = "category_name", nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category_type", nullable = false)
    private CategoryType type;

    @Column(name = "icon_class", length = 50)
    private String iconClass;

    /** Direct Income / Indirect Income / Direct Expense / Indirect Expense (column added by db/patch.sql). */
    @Column(name = "accounting_group", length = 50)
    private String accountingGroup;

    /** 1 = one of the built-in categories. */
    @Column(name = "is_default", nullable = false)
    private boolean isDefault;
}
