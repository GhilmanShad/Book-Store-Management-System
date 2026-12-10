# Bookstore 0.3.0

Release date 11 December 2026.

- Multi-edition checkout groups price snapshots and inventory updates in one transaction. Invoices identify the staff account and shop time and support printing.
- Invoice returns enforce the inclusive seven-day Karachi policy. Refunds use the original unit price and only resellable copies restore stock.
- The owner can set edition thresholds, review live stock alerts, filter inventory movements and enter a reasoned count adjustment.
- The dashboard reports invoice counts, revenue, refunds, stock levels and trends from stored records.
- The local publisher index and existing staff, catalogue, supplier and purchase order workflows remain available.

Back up the H2 file before upgrading. V6–V9 migrate existing records, retaining available
dates, staff and sales history. Older sales receive legacy invoice references. The ledger
begins with the known balance on its activation date.

The owner and employee permissions are unchanged from the previous implementation.
Public application hosting, a Docker runtime check and signed student and peer review
remain open. See the deployment guide and acceptance results for the tested environments.
