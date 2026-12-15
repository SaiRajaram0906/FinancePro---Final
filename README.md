# FinancePro (Spring Boot version)

The PHP FinancePro app, rebuilt with **Spring Boot 4.2 + Thymeleaf + Spring Data JPA + Spring Security + Bootstrap 5**.
It uses the **same MySQL database** (`financepro`) as the PHP version, so nothing needs recreating, and the old
logins (admin@financepro.com / Admin@123, demo@financepro.com / Demo@123) still work.

## Run it (Windows, IntelliJ IDEA Community)

1. **Start MySQL** in the XAMPP Control Panel (Apache is not needed any more).
2. **Check the database** in phpMyAdmin. You need the `financepro` database with `database/financepro.sql` imported.
   For the Goals page you also need `database/migrations/erp_upgrade.sql` from the PHP project
   (it creates `financial_goals`). If `financial_goals` is already in the table list, skip this.
3. **Open the project**: IntelliJ → *File → Open* → pick this folder (the one with `pom.xml`) → *Trust project*.
   Wait for Maven to download everything (bottom-right progress bar, first time takes a few minutes).
4. **Set the JDK**: *File → Project Structure → Project → SDK* = **25** (your Temurin 25).
5. **Check the MySQL port** in `src/main/resources/application.properties`. It says `3306`.
   The PHP `config.php` used **3307**, so if XAMPP shows MySQL on 3307, change `localhost:3306` to `localhost:3307`.
   If your MySQL root user has a password, put it after `spring.datasource.password=`.
6. **Run**: open `src/main/java/com/financepro/FinanceProApplication.java` and click the green ▶ next to `main`.
   Wait for `Started FinanceProApplication` in the console.
7. Open **http://localhost:8080** and sign in.

No IntelliJ? In a terminal in this folder: `mvnw.cmd spring-boot:run` (Windows) or `./mvnw spring-boot:run`.

### If it does not start

| Message in the console | Fix |
|---|---|
| `Communications link failure` | MySQL is not running, or the port in step 5 is wrong. |
| `Access denied for user 'root'` | Set `spring.datasource.password` to your MySQL password. |
| `Schema-validation: missing table [financial_goals]` | Import `erp_upgrade.sql` (step 2). |
| `Schema-validation: missing column [accounting_group]` | The automatic patch did not run: check `spring.sql.init.mode=always` in application.properties. |
| `Schema-validation: wrong column type ...` | Tell us the exact line; as a quick workaround set `spring.jpa.hibernate.ddl-auto=none`. |
| `Port 8080 was already in use` | Stop the other app, or set `server.port=8081`. |

## Updating to version 3 (15 Dec 2026)

Version 3 fixes the error page you got when adding income, and everything was re-tested. Steps:

1. In IntelliJ, press the red square (Stop) at the top right, then close IntelliJ (*File → Exit*).
2. Open File Explorer and go to `C:\Projects`.
3. Right-click the `financepro` folder → *Rename* → call it `financepro-old`.
4. Right-click the new zip → *Extract All…* → choose `C:\Projects` → *Extract*.
   You should now have `C:\Projects\financepro` (with `pom.xml` directly inside it).
   If you get `C:\Projects\financepro\financepro`, move the inner folder up one level.
5. Only if you changed `application.properties` before (port 3307 or a MySQL password): open the old
   `financepro-old\src\main\resources\application.properties` in Notepad, and copy your changed lines into the
   same file in the new folder.
6. Make sure MySQL is running in the XAMPP Control Panel.
7. Open IntelliJ → *File → Open* → `C:\Projects\financepro` → *Trust Project*. Wait for the progress bar at the
   bottom right to finish.
8. Open `src/main/java/com/financepro/FinanceProApplication.java` and press the green ▶ next to `main`.
   Wait for `Started FinanceProApplication` in the console, then open http://localhost:8080.

**You do not need to import anything into phpMyAdmin.** The database fix runs by itself when the app starts.
When everything works, you can delete `financepro-old`.

### What version 3 fixes

- **Adding income or expenses failed with a Whitelabel error page** for any account registered in the new app
  (and for the new Sales / Purchases categories). The cause was in the database, not the Java code: `erp_upgrade.sql`
  adds triggers that copy every new entry into the old PHP journal tables, and they only work for users and
  categories that existed when the SQL file was imported. The start-up patch (`db/patch.sql`) now removes those
  four triggers. The app's own journal, ledger and statements do not need them.
- **Friendly error page.** Instead of the Whitelabel page you now get a clear "Page not found" or
  "Sorry, something went wrong" page with *Go back* and *My dashboard* buttons (`templates/error.html`).
  The exact technical reason is still printed in red in the IntelliJ console.
- **Invoices** no longer fail if the invoice date box is left empty (today is used) or a quantity like `2.5` is typed.
- **Goals:** saving progress with the amount box empty now shows a message instead of an error page.

### How it was tested

On a fresh database made from `financepro.sql` + `erp_upgrade.sql`, on both MariaDB 10.4 (the version in XAMPP)
and MariaDB 10.11, with Java 25: signed in as the admin, the demo user and a newly registered user, opened every
link (about 1,600 page loads, including every filter option), and sent every form both empty and filled in
(240 form posts: income and expenses with every category and payment mode, budget, goals, invoices,
profile, settings, password, notifications, Ask FinancePro questions, admin users and categories, deletes).
Result: no error pages and no errors in the log.

## What works now (every PHP page is converted)

| Area | URLs | Was (PHP) |
|---|---|---|
| Login, logout, register, forgot / reset password | `/login`, `/register`, `/forgot-password`, `/reset-password` | login.php, register.php, forgot_password.php, reset_password.php |
| Dashboard, income, expenses, budget, goals | `/user/dashboard`, `/user/income`, `/user/expenses`, `/user/budget`, `/user/goals` | same names |
| Profile (with photo), settings, change password, notifications (bell in the top bar) | `/user/profile`, `/user/settings`, `/user/change-password`, `/user/notifications` | profile.php, settings.php, change_password.php, notifications.php |
| Reports (financial + GST, monthly / yearly) and CSV export | `/user/reports`, `/user/export` | reports.php, export.php |
| Savings tracker, comparisons (month, year, financial year, custom) | `/user/savings`, `/user/comparisons` | savings.php, comparisons.php |
| Invoices with CGST / SGST / UTGST / IGST, invoice view and print, GST calculator | `/user/invoices`, `/user/invoices/{id}`, `/user/gst-calculator` | invoices.php, invoice_view.php, gst_calculator.php |
| Accounting: journal, ledger, trial balance, trading account, profit and loss, balance sheet, fund flow | `/user/journal`, `/user/ledger`, `/user/trial-balance`, `/user/trading-account`, `/user/profit-loss`, `/user/balance-sheet`, `/user/fund-flow` | same names with `_` |
| What-if Simulator | `/user/what-if` | what_if.php |
| Ask FinancePro (plain-English questions, no API key) | `/user/ask` | ask.php + includes/ask_engine.php |
| Admin dashboard (stats, 6-month chart, recent users) | `/admin/dashboard` | admin/dashboard.php |
| Admin: manage users (search, filter, block, delete) | `/admin/users` | admin/users.php |
| Admin: categories with accounting group (new) | `/admin/categories` | patch_accounting_groups.php |
| Admin: audit log (search, 20 per page) | `/admin/audit-log` | admin/audit_log.php |

### Changes from the PHP version (on purpose)

- **Deletes and logout are POST, not GET links**, because Spring Security's CSRF protection needs it.
  The shared confirm box sends the POST for you: give a button `th:attr="data-confirm-action=@{...}"`.
- **The database is patched automatically** (`db/patch.sql`). It uses MariaDB's `ADD COLUMN IF NOT EXISTS`,
  which XAMPP's MySQL (really MariaDB) supports. On a real MySQL 8 server those lines are skipped harmlessly.
- **Journal, ledger and trial balance are built from your income and expenses** every time you open them
  (Cash for cash payments, Card for card payments, Bank for UPI / bank transfer). Nothing extra is stored,
  so they can never get out of step with your entries.
- **The balance sheet balances without the made-up Rs. 50,000 opening capital** the PHP page used:
  capital = profit to date + credit sales (unpaid invoices), and a negative cash or bank balance shows as a liability.
- **Forgot password shows the reset link on the page** instead of emailing it, because there is no mail server.
  The link works once and expires after 30 minutes.
- **Which categories are "direct"** (Trading Account) or "indirect" (P&L) is set on the Admin → Categories page.
- New passwords are saved as bcrypt `$2y$`, the same format PHP uses, so both versions can read them.
- The currency symbol in Settings is used on invoices; the rest of the app shows `Rs.`.

## Project layout and who owns what

```
src/main/java/com/financepro/
├── FinanceProApplication.java      ← start here (shared)
├── config/SecurityConfig.java      ← ADMIN teammate: URL rules, login, logout, password hashing
├── security/                       ← ADMIN teammate: loads users from the users table
├── auth/                           ← ADMIN teammate: login, register, forgot / reset password
├── admin/                          ← ADMIN teammate: /admin/** pages (dashboard, users, categories, audit log)
├── model/                          ← ADMIN teammate: one class per database table (@Entity)
├── repository/                     ← ADMIN teammate: database queries (Spring Data JPA)
├── common/                         ← ADMIN teammate: Fmt (money/date format), current user, audit log, notifications, uploads
└── user/                           ← USER teammate: everything a normal user sees
    ├── EntryForm.java              (the add income / add expense form)
    ├── dashboard/  income/  expense/  budget/  goal/
    ├── account/     profile, settings, change password, notifications
    ├── reports/     reports, export, savings, comparisons
    ├── invoice/     invoices, invoice view, GST calculator
    ├── accounting/  journal, ledger, trial balance, trading, P&L, balance sheet, fund flow
    └── smart/       What-if Simulator, Ask FinancePro (AskParser = understands the question, AskService = answers it)

src/main/resources/
├── application.properties          ← ADMIN teammate (each person may change the port/password locally, see below)
├── db/patch.sql                    ← ADMIN teammate: adds missing columns/tables on start-up
├── templates/layout/base.html      ← ADMIN teammate: sidebar, topbar, alerts, confirm box
├── templates/auth/, admin/, error/ ← ADMIN teammate
├── templates/user/                 ← USER teammate
└── static/assets/                  ← ADMIN teammate: CSS and JS copied from the PHP app
```

If the USER teammate needs a new query or entity, they ask in their PR or add it in the same PR and tag the
admin teammate as reviewer. Adding a sidebar link means editing `layout/base.html` (admin-owned), which is a
good small PR to practise review on.

**Local settings tip:** if your MySQL port or password is different from your teammate's, don't commit it.
Create `src/main/resources/application-local.properties` (already in `.gitignore`) with just your lines, and in
IntelliJ set *Run → Edit Configurations → Active profiles* = `local`.

## How a page works (for learning)

`GET /user/income` → `IncomeController.list()` reads from `IncomeRepository` → puts data in the `Model` →
Thymeleaf fills `templates/user/income.html` → the browser gets HTML.
`POST /user/income` → Spring fills an `EntryForm` and checks its `@NotNull/@DecimalMin` rules → if wrong, the same
page shows the messages; if fine, it saves and **redirects** (so refreshing the page doesn't add it twice).

## Ideas for next stages

- Write unit tests for `AskParser` (it has no database, so it is easy: `AskParser.parse("food in June", cats, LocalDate.of(2026,12,13))`).
- Swap `AskParser` for an LLM that returns the same `AskPlan`, keeping `AskService` (and its security rules) unchanged.
- ML spending warnings, old vs new tax regime comparator, GSTR-1 export, UPI SMS import, financial health score.
