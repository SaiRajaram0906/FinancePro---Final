# What changed in version 2 (13 Dec 2026)

Easiest: replace the whole folder (see README, "Updating from the first version"). This list is for reference and for splitting the work into commits.

## New files
- src/main/java/com/financepro/admin/AuditLogController.java
- src/main/java/com/financepro/admin/CategoryAdminController.java
- src/main/java/com/financepro/auth/PasswordResetController.java
- src/main/java/com/financepro/common/AccountingGroups.java
- src/main/java/com/financepro/common/AuditService.java
- src/main/java/com/financepro/common/DbInfo.java
- src/main/java/com/financepro/common/NotificationService.java
- src/main/java/com/financepro/common/UploadService.java
- src/main/java/com/financepro/config/WebConfig.java
- src/main/java/com/financepro/model/Invoice.java
- src/main/java/com/financepro/model/InvoiceItem.java
- src/main/java/com/financepro/repository/InvoiceRepository.java
- src/main/java/com/financepro/user/account/ (whole new folder)
- src/main/java/com/financepro/user/accounting/ (whole new folder)
- src/main/java/com/financepro/user/invoice/ (whole new folder)
- src/main/java/com/financepro/user/reports/ (whole new folder)
- src/main/java/com/financepro/user/smart/ (whole new folder)
- src/main/resources/db/ (whole new folder)
- src/main/resources/templates/admin/audit-log.html
- src/main/resources/templates/admin/categories.html
- src/main/resources/templates/admin/users.html
- src/main/resources/templates/auth/forgot-password.html
- src/main/resources/templates/auth/reset-password.html
- src/main/resources/templates/user/ask.html
- src/main/resources/templates/user/balance-sheet.html
- src/main/resources/templates/user/change-password.html
- src/main/resources/templates/user/comparisons.html
- src/main/resources/templates/user/fragments.html
- src/main/resources/templates/user/fund-flow.html
- src/main/resources/templates/user/gst-calculator.html
- src/main/resources/templates/user/invoice-view.html
- src/main/resources/templates/user/invoices.html
- src/main/resources/templates/user/journal.html
- src/main/resources/templates/user/ledger.html
- src/main/resources/templates/user/notifications.html
- src/main/resources/templates/user/profile.html
- src/main/resources/templates/user/profit-loss.html
- src/main/resources/templates/user/reports.html
- src/main/resources/templates/user/savings.html
- src/main/resources/templates/user/settings.html
- src/main/resources/templates/user/trading-account.html
- src/main/resources/templates/user/trial-balance.html
- src/main/resources/templates/user/what-if.html

## Changed files
- .gitignore
- README.md
- src/main/java/com/financepro/admin/AdminController.java
- src/main/java/com/financepro/common/CurrentUserAdvice.java
- src/main/java/com/financepro/common/Fmt.java
- src/main/java/com/financepro/config/SecurityConfig.java
- src/main/java/com/financepro/model/Category.java
- src/main/java/com/financepro/model/User.java
- src/main/java/com/financepro/repository/UserRepository.java
- src/main/java/com/financepro/user/expense/ExpenseController.java
- src/main/java/com/financepro/user/income/IncomeController.java
- src/main/resources/application.properties
- src/main/resources/static/assets/css/spring-extra.css
- src/main/resources/templates/admin/dashboard.html
- src/main/resources/templates/auth/login.html
- src/main/resources/templates/layout/base.html

## Removed files
