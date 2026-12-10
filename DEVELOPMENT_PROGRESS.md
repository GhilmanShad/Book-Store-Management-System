# Development progress

## 11 December 2026

The baseline passed 18 tests. Source and local database archives were verified before implementation and kept outside the submission tree. The Git baseline was `8264573`. Existing employee sales and return permissions were retained. The student opted to leave public deployment pending.

| Phase | Verified result | Files and schema | Git |
| --- | --- | --- | --- |
| POS and billing | 19 tests passed. The new test verifies atomic rollback, duplicate rejection, recorded price and invoice rendering. | Inventory, BillingRepository, BillingController, ShopController, Access, sales and invoice templates, cart script, V6. V6 links existing sale rows to legacy invoices with unknown time and operator. | `4f07ec7` |

Implementation checkpoints count the five requested retail areas. Academic readiness counts current source package, automated verification, system evidence, updated report, signed student review, signed peer review and live deployment as seven deliverables. At the POS checkpoint, one of five retail areas was verified (20%). Two of seven academic deliverables were current (29%). Returns, alerts, reporting, stock ledger, updated submission materials and release verification remained. The remaining implementation was estimated in hours, subject to test and migration results.

| Additional phase | Verified result | Files and schema | Git |
| --- | --- | --- | --- |
| Invoice returns | 20 tests passed. Historical refund and stock restoration assertions cover resellable and damaged copies. | Inventory, BillingRepository, BillingController, invoice template, V7. | `cbc2a46` |
| Stock alerts | 21 tests passed. Covers equality, zero precedence and a return increasing stock. | Inventory, ShopController, owner view, V8. | `70df890` |
| Dashboard | 22 tests passed. Invoice count and gross, refund and net amounts use database fixtures. | DashboardRepository, ShopController, owner view and stylesheet. | `2c92c2a` |
| Ledger | 24 tests passed. Concurrent checkouts cannot oversell. Deliveries, sales, returns and count adjustments are traceable. | StockLedger, StockController, Inventory, sidebar, stock view, V9. | `169e5fd` |
| Fault handling and release regressions | 25 tests passed after complete-invoice returns, live cart stock checks and publisher startup isolation. A separate 26th test verifies the V5 to V9 migration. | BillingController, BillingRepository, PublisherImport, sales script and migration fixture. | `a96e920` covers the returns and availability update. |

All five retail implementation checkpoints passed automated verification (5/5). Standalone
rules, migration and backup checks complement Maven. A Chrome test found that the PKR
locale defaults to whole rupees in the cart. The cart now explicitly formats two decimal
places. The release needs browser re-verification, documentation packaging and genuine
review signatures. No authorized public host was selected.

## Release verification

| Phase | Result | Files and Git |
| --- | --- | --- |
| Migration | V5 fixture passed and a copied V5 store started after applying four migrations. | BillingMigrationTest, `c05701e` |
| Portable regression | All standalone SQL, Java and backup checks passed. | check_inventory_sql.py, `7336148` |
| Browser and print | Chrome verified a two-edition invoice, a linked refund and a stock movement. Invoice print uses one page. | sales.js and style.css, `fe83848` |
| Recovery | Chrome confirmed history after a normal restart and after archive restore. | tests/evidence/v0.3.0 |
| Course and release | Report, updated diagrams, results, review forms and deployment instructions accompany 0.3.0. | report, diagrams, tests and deployment |

Five of five retail implementation checkpoints are verified. Four of seven academic
deliverables have current evidence (57%). The three open deliverables are the signed
student review, signed peer review and live deployment. A Docker runtime check also
remains outstanding because Docker was unavailable in the verification environment.
No reliable completion estimate is available for the external items.
