# Bookstore 0.3.0 course evidence

## Change request and impact analysis

CR-03 came from the 11 December request to upgrade single-edition sales into a
multi-book point of sale. Accept one or more editions, validate all quantities from
locked records, preserve charged prices, and either commit all lines or leave the
stock unchanged. Produce one invoice and keep past sale, return and staff records.

Affected modules are the sales form, service, invoices, per-line returns, permissions,
analytics and migration. V6 wraps original sale rows in legacy invoices so existing
return references survive. V7 stores staff, time and resellable status for returns.
V9 relies on transaction boundaries already exercised by the stock tests. Test impact
includes old-data migration, concurrent oversell, duplicates and failed-line rollback.
Release impact includes a stopped-store backup and upgrade rehearsal on an isolated copy.

## Requirements traceability

| ID | Requirement | Implementation | Evidence |
| --- | --- | --- | --- |
| R31 | Atomic POS and invoice | BillingController, Inventory, BillingRepository, V6 | Multi-book checkout, insufficient stock, original prices, duplicate, Chrome print |
| R32 | Linked partial and complete returns | Inventory, Rules, V7 | Historical refunds, excessive copies, resellability, day seven and day eight |
| R33 | Edition alerts and restocking | ShopController, edition_availability, V8 | Threshold equality, zero precedence, recovery after return |
| R34 | Operational and financial monitoring | DashboardRepository and owner template | Revenue, refund, invoice count assertions |
| R35 | Inventory audit and corrections | StockController, StockLedger, V9 | Movement types, roles, mandatory reason, concurrent transactions |
| R36 | Existing staff and purchasing | Access, Inventory, supplier forms | Employee restrictions, partial receiving and rollback |
| R37 | Publisher isolation | PublisherImport, PublisherListings | Feed failure and retry, local search, external price parsing fixtures |
| R38 | Deployment and safe upgrade | Flyway and deployment guides | V3 and V5 migrations, file copy, normal restart and restore |
| R39 | Authentic review and evidence | Reviews forms, progress log and Git | Student and peer sign-offs remain open |

## Process and evolution

Development moved through baseline tests, transactional implementation, migration
testing, then a Chrome rehearsal. This follows iterative and incremental development
and maps to Unified Process inception, elaboration, construction and transition.
Project direction came from the bookstore requirements. Construction and transition
outputs are auditable through the commits and test records. The individual uses PSP
for planning and defect recording. TSP concepts apply as role and handoff checklists
for review and release, with no claim of team participation.

The older Rules module was retained and exercised with the existing RulesCheck.
Application roles and existing stock and receipt rules were preserved. Moving grouped
invoice reads and dashboard queries into repositories reduced SQL ownership in
controllers. Service transactions and low-stock calculations remain reusable without
duplicating rules in templates.

Lehman’s continuing change is visible as sales evolved from recording one edition to
issuing an invoice. Increasing complexity is managed with separate repositories and
versioned migrations. Conservation of familiarity is visible in the retained catalogue,
permissions and purchasing workflows. These are observations about this release.

## Architecture decision

| Criterion | Layered monolith retained | Service-based alternative considered |
| --- | --- | --- |
| Consistency | One database transaction spans invoice, stock and ledger | Separate data stores need distributed consistency and retry designs |
| Deployment | One JVM and existing embedded database | Multiple deployment and observability surfaces |
| Maintainability | Controller, domain service and repository boundaries in one repository | Isolates changes and scaling but adds network and schema contracts |
| Failure isolation | Publisher sync runs independently of request handling with the local index | Process separation provides stronger isolation at increased operational cost |
| Fit | Appropriate to one store and a semester release | Scale and ownership split exceed this project's needs |

## Refactoring example

Before 0.3.0, the owner controller queried the sale list directly and exposed individual
sale rows for recording a return. In 0.3.0, `BillingController.invoice` delegates invoice
and line queries to `BillingRepository`. `Inventory` validates stock and updates
balances within an explicit transaction. `StockLedger` inserts the corresponding
movement in that transaction. This is Extract Class with dependency injection. The old
sale entry point remains covered for backward compatibility.

## Verification and release

See the acceptance results for the observed results and defect record. Docker image
execution and a live public deployment remain open. Use the provided review forms
for the student's walkthrough and an independent peer review. No reviewer sign-off
is asserted in this package.
