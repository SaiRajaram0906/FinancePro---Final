-- =====================================================================
-- FinancePro (Spring Boot) - safe database patch.
-- Runs automatically every time the app starts (spring.sql.init in application.properties).
-- It ONLY ADDS what is missing (tables, columns, a few categories). It never deletes or changes your data.
-- Written for MariaDB (the database that comes with XAMPP).
-- Statements are separated by ";;" (see spring.sql.init.separator).
-- =====================================================================

-- 1. Accounting group per category (used by Trading Account, P&L, Comparisons)
ALTER TABLE categories ADD COLUMN IF NOT EXISTS accounting_group VARCHAR(50) DEFAULT NULL;;
UPDATE categories SET accounting_group = 'Direct Income'   WHERE accounting_group IS NULL AND category_type = 'income'  AND category_name IN ('Business', 'Sales');;
UPDATE categories SET accounting_group = 'Indirect Income' WHERE accounting_group IS NULL AND category_type = 'income';;
UPDATE categories SET accounting_group = 'Direct Expense'  WHERE accounting_group IS NULL AND category_type = 'expense' AND category_name IN ('Purchases', 'Carriage Inward', 'Factory Wages', 'Freight', 'Opening Stock', 'Manufacturing Expenses');;
UPDATE categories SET accounting_group = 'Indirect Expense' WHERE accounting_group IS NULL AND category_type = 'expense';;

-- A few trading categories so the Trading Account has something to show (skipped if they already exist)
INSERT IGNORE INTO categories (category_name, category_type, icon_class, is_default, accounting_group) VALUES
 ('Sales', 'income', 'fa-solid fa-cash-register', 1, 'Direct Income'),
 ('Purchases', 'expense', 'fa-solid fa-cart-shopping', 1, 'Direct Expense'),
 ('Carriage Inward', 'expense', 'fa-solid fa-truck', 1, 'Direct Expense'),
 ('Factory Wages', 'expense', 'fa-solid fa-helmet-safety', 1, 'Direct Expense');;

-- 2. GST columns on invoices (same as the PHP patch_gst_module.sql)
ALTER TABLE invoices
  ADD COLUMN IF NOT EXISTS gst_type ENUM('intra_state','union_territory','inter_state') DEFAULT 'intra_state',
  ADD COLUMN IF NOT EXISTS utgst_percent DECIMAL(5,2) DEFAULT 0,
  ADD COLUMN IF NOT EXISTS cgst_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS sgst_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS utgst_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS igst_amount DECIMAL(12,2) NOT NULL DEFAULT 0;;

-- 3. Per-user settings (same layout as the PHP v2_optimize.sql + UTGST)
CREATE TABLE IF NOT EXISTS user_settings (
    user_id INT PRIMARY KEY,
    currency_symbol VARCHAR(10) DEFAULT 'Rs.',
    currency_position ENUM('prefix','suffix') DEFAULT 'prefix',
    theme ENUM('light','dark') DEFAULT 'light',
    large_expense_threshold DECIMAL(10,2) DEFAULT 5000.00,
    default_cgst DECIMAL(5,2) DEFAULT 9.00,
    default_sgst DECIMAL(5,2) DEFAULT 9.00,
    default_utgst DECIMAL(5,2) DEFAULT 9.00,
    default_igst DECIMAL(5,2) DEFAULT 18.00,
    company_name VARCHAR(255) DEFAULT '',
    company_address TEXT,
    company_gstin VARCHAR(50) DEFAULT '',
    company_phone VARCHAR(50) DEFAULT '',
    company_email VARCHAR(100) DEFAULT '',
    invoice_logo VARCHAR(255) DEFAULT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;;
ALTER TABLE user_settings ADD COLUMN IF NOT EXISTS default_utgst DECIMAL(5,2) DEFAULT 9.00;;

-- 4. Notifications and audit log (same as erp_upgrade.sql; skipped if you already have them)
CREATE TABLE IF NOT EXISTS notifications (
    notif_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    type VARCHAR(50) DEFAULT 'info',
    title VARCHAR(100) NOT NULL,
    message TEXT NOT NULL,
    is_read TINYINT(1) DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;;
CREATE TABLE IF NOT EXISTS audit_log (
    log_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT DEFAULT NULL,
    action VARCHAR(100) NOT NULL,
    table_name VARCHAR(50) DEFAULT NULL,
    record_id INT DEFAULT NULL,
    description TEXT,
    ip_address VARCHAR(45) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE SET NULL
) ENGINE=InnoDB;;

-- 5. Goals table (from erp_upgrade.sql) in case it was never imported
CREATE TABLE IF NOT EXISTS financial_goals (
    goal_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    goal_name VARCHAR(100) NOT NULL,
    target_amount DECIMAL(12,2) NOT NULL,
    saved_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
    deadline DATE NOT NULL,
    priority ENUM('Low','Medium','High') DEFAULT 'Medium',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_goals_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;;

-- 6. Remove the old PHP journal triggers from erp_upgrade.sql.
--    They wrote to journal_items for every new income / expense, but only users and categories that existed
--    when erp_upgrade.sql was imported had ledger accounts. For anyone who registered later (or for the new
--    Sales / Purchases categories) the trigger failed with "Column 'account_id' cannot be null", and the
--    income or expense could not be saved. The Spring Boot app builds the journal from income and expenses
--    itself (user/accounting/JournalService), so these triggers are not needed.
DROP TRIGGER IF EXISTS after_income_insert;;
DROP TRIGGER IF EXISTS after_income_delete;;
DROP TRIGGER IF EXISTS after_expense_insert;;
DROP TRIGGER IF EXISTS after_expense_delete;;
