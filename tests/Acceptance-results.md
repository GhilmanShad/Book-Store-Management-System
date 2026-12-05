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
