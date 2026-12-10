# Release 0.3.0 design

## Architecture and implementation classes

```mermaid
flowchart LR
    UI["Thymeleaf and sales.js"] --> A["Spring MVC and Access"]
    A --> B["BillingController"]
    A --> S["StockController"]
    A --> O["ShopController"]
    B --> I["Inventory service"]
    S --> I
    O --> I
    B --> BR["BillingRepository"]
    I --> BR
    S --> L["StockLedger"]
    I --> L
    O --> D["DashboardRepository"]
    I --> DB[("H2 and Flyway")]
    BR --> DB
    L --> DB
    D --> DB
    P["PublisherImport and PublisherListings"] --> DB
    P --> F["Publisher sites"]
```

## Checkout sequence

```mermaid
sequenceDiagram
    actor Clerk
    participant C as BillingController
    participant I as Inventory
    participant DB as H2 via JDBC
    Clerk->>C: Submit checkout with form token
    C->>I: Validate and process lines
    I->>DB: Start transaction, claim token, lock editions in ID order
    alt All quantities are available
        I->>DB: Insert invoice and priced lines
        I->>DB: Update balances and insert movements
        I->>DB: Commit transaction
        C-->>Clerk: Redirect to printable invoice
    else Rejected checkout
        I->>DB: Roll back token, lines and changes
        C-->>Clerk: Show actionable error
    end
```

## Return activity

```mermaid
flowchart TD
    A[Select invoice and lines] --> B{Within seven shop days and quantity eligible?}
    B -->|No| C[Reject and roll back]
    B -->|Yes| D[Calculate refund from stored prices]
    D --> E{Resellable copies?}
    E -->|Yes| F[Restore stock and record movement]
    E -->|No| G[Record financial return]
    F --> H[Commit return]
    G --> H
```

## Entity relationships

```mermaid
erDiagram
    INVOICE ||--o{ SALE : groups
    EDITION ||--o{ SALE : priced_as
    SALE ||--o{ CUSTOMER_RETURN : returned_against
    EDITION ||--o{ STOCK_MOVEMENT : tracked_by
    EDITION ||--o{ PURCHASE_ORDER : requested_as
    SUPPLIER ||--o{ PURCHASE_ORDER : fulfils
    PURCHASE_ORDER ||--o{ RECEIPT : received_in
```

An invoice committed by checkout has at least one sale line. Movement references are
type-specific. The responsible username is a snapshot so deleting an employee account
preserves audit information. Legacy sale identifiers and dates persist after migration.

## Interface layout

| Page | Navigation | Main content |
| --- | --- | --- |
| Sales and returns | Owner and employee sidebar | Cart with edition, copies, stock and subtotal. Invoice, sales and return histories below. |
| Invoice | Sales sidebar and print action | Invoice date and operator, item prices, line-level and whole-invoice returns and refund history. |
| Owner desk | Owner sidebar | Operational totals, revenue, alerts, trends, recent invoices, best sellers, and restocking links. |
| Stock movements | Owner sidebar | Edition, movement type and date filters. Reasoned stock adjustment and ledger rows. |
