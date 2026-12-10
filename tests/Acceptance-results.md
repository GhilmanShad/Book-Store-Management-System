# Bookstore 0.2.0 verification results

On 6 December 2026, the Java 17 Maven build completed and all seven Spring/H2 integration tests passed against an in-memory database. The standalone Java, SQL, migration and archive checks also passed.

| Browser case | Result |
| --- | --- |
| A · Employee access | Both Hamida editions appeared with the expected prices and stock. An employee received HTTP 403 on the owner route. Deletion revoked access, and re-creating the username did not revive a second original session. |
| B · Catalogue editions | Editing the paperback from PKR 350.00 to 375.00 preserved its stock and the hardcover’s PKR 650.00 price and stock. |
| C · Sale, return and partial receipt | Stock changed from 20 to 17 after a sale and rose to 18 after the linked return. Ordering ten left stock at 18. Receiving six raised stock to 24 and left four pending. An attempted receipt of five was rejected. |
| D · Restart and recovery | A file-backed demo store retained its catalogue, sale, order and receipt across restart. Restoring a stopped-store archive to a fresh directory reproduced the database file and opened with the same records. |
| E · Supplier listing and bulk order | Linking the supplier and ordering 400 left stock at 17. A linked receipt for 300 brought stock to 317 and left 100 pending. |

All browser cases used disposable data. Case D used the production H2 file format and the repository backup and restore scripts. See [Maven verification output](evidence/maven-verified.txt) and [case procedures](System-cases.md).

## Release 0.3.0 results on 11 December 2026

Java 17 Maven verify passed 26 tests. The portable inventory SQL, Java rules and
credential checks, supplier migration, and archive checks passed. The runnable
system used a distinct H2 database with publisher sync disabled so the checkout
demonstration did not depend on an external site. Publisher integration tests used
recorded HTML and simulated feed failure.

Chrome selected two editions, removed an extra cart row, changed the copies and
checked out at PKR 700.00. The invoice printed on one page. One resellable copy of
Paramount refunded PKR 225.00. This isolated test began with 20 Paramount copies.
The sale reduced them to 18 and the return restored them to 19. The filtered ledger
showed the same movement. The existing historical three-copy sale and one-copy
return are unchanged.

On normal restart and on restore to a fresh directory, Chrome found the invoice,
the refund and the ledger row. The restored file matched its backup source before
startup. Flyway independently upgraded a private copy of the previous V5 store to
V9. A regression fixture asserts the historical stock, line price and return link.

| Defect observed | Correction and retest |
| --- | --- |
| The locale omitted cart fractions. | Explicitly format two PKR decimal places. Chrome verified the total. |
| Invoice printing added a blank second page. | Clear viewport minimum height in the print stylesheet. Chrome generated a one-page PDF. |
| The portable SQL harness expected obsolete SQL literals. | Exercise the current checkout and stock SQL, including rollback of the invoice and form token. The full harness passed. |

The browser run covers owner checkout, invoice, return, stock history, restart,
and restore. Automated tests also verify employee permissions, expired or excessive
returns, concurrent sales, low-stock boundaries, metrics and deliveries. Docker
runtime verification, public deployment and signed reviews remain pending.
