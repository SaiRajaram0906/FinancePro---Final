# What changed in version 3 (15 Dec 2026)

Easiest: replace the whole folder (README, "Updating to version 3"). Version 2 changes are in CHANGES-v2.md.

## New files
- src/main/resources/templates/error.html (friendly error page instead of the Whitelabel page)

## Changed files
- src/main/resources/db/patch.sql (removes the old erp_upgrade.sql triggers that broke adding income / expenses)
- src/main/java/com/financepro/user/invoice/InvoiceController.java (empty invoice date, decimal quantity)
- src/main/java/com/financepro/user/goal/GoalController.java (empty "amount saved" box)
- README.md
