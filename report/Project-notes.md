# Bookstore Inventory and Staff Management System
## Working notes for chapters 1–5

A bookseller needs to distinguish editions while answering a customer's price and availability question. The owner records the physical events that change sellable stock. An employee can search by title or author and read the selling price and quantity. All stock belongs to a particular edition. The application covers one physical shop using Pakistan calendar dates and PKR.

### Process
The proposed life cycle is incremental development. The catalogue and account permissions provide a usable first workflow. Sales and returns build on that stock record. Supplier orders add the third workflow, including deliveries received in instalments. Each increment has a behavioural check against a user requirement. The initial requirements came from the project discussion. Store interviews, individual logs and peer reviews require actual participant evidence.

### Requirements and traceability
| ID | Requirement | Implementation | Verification |
| --- | --- | --- | --- |
| FR1 | Search actual published titles by title or author and see edition, publisher, stock and price. | ShopController.catalogue, catalogue.html, V2 seed | BookstoreTest.accessAndTemplateRendering |
| FR2 | Owner maintains employee accounts. Deleting an employee removes their record and revokes access. | ShopController staff handlers and Access | Manual system case A below |
| FR3 | A completed sale subtracts the requested copies and preserves the unit price paid. | Inventory.sell | saleReturnAndDuplicateProtection |
| FR4 | Owner accepts returns up to purchase date plus seven calendar days inclusive, up to the purchased quantity left to return. Each valid return replenishes stock. | Rules.returnDate, Inventory.acceptReturn | RulesCheck, ineligibleReturnDoesNotChangeStock, saleReturnAndDuplicateProtection |
| FR5 | Owner orders an arbitrary positive quantity and may receive it in parts. Each receipt is dated. | Inventory.order, Inventory.receive | partialDeliveries |
| FR6 | Owner can enter a real edition with opening stock and maintain its metadata and current price. | ShopController.book/edit | Manual system case B below |
| NFR1 | A failure writing a stock event rolls back the transaction. Reposting the same request cannot apply it twice. | Inventory transaction boundary, posted_action primary key | saleReturnAndDuplicateProtection and fault test |
| NFR2 | Employee access to management routes is denied on the server. | Access.security | accessAndTemplateRendering |

### Architecture evaluation
| Candidate | Deployment | Testability | Stock consistency |
| --- | --- | --- | --- |
| Layered monolith | One application and one persistent database | Stock rules can be tested independently and the HTTP layer exercised with MockMvc | One local transaction covers each stock change and its record |
| Separate catalogue, sales and purchasing services | Several processes and service contracts | Each service can be isolated, but cross-service tests require coordination | Separate databases would require reservation or reconciliation on failures |

The implementation uses the layered monolith because each sale or receipt must update stock and its transaction record together. Spring MVC controllers receive requests, Thymeleaf renders the interface, Inventory owns the stock transactions, and JDBC provides parameterized database access. Spring injects Inventory, JdbcTemplate and the shop clock through constructors. Flyway versions the schema and seed data. H2 stores data on disk for a single application instance.

### Maintaining existing behaviour
A proposed future change, subject to owner approval, is to vary the return window for a seasonal promotion. It would affect the eligibility rule, store policy text and date-boundary tests. Record a real request, impact assessment and review before implementing it. No claim of stakeholder approval or empirical observation of Lehman's Laws is made here.

### Work still requiring evidence
The final academic report requires the team's actual contributions, process improvements, peer reviews, test execution on the target system, legacy/refactoring evidence, release history, live deployment URL and evaluation. These notes are a starting point for the Word and PDF report.
