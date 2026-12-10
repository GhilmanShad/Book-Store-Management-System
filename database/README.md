# Database scripts and sources
Flyway runs the canonical schema and sample data from source/src/main/resources/db/migration. The SQL files here are identical copies for the course submission. Prices and quantities in the seed represent demonstration stock. The catalogue uses real books. Empty edition labels mean the publisher supplied no edition number in the cited listing.

* Oxford University Press Pakistan, Hamida Khuhro's English and Urdu readers: https://oup.com.pk/a-children-s-history-of-khyber-pakhtunkhwa.html and https://oup.com.pk/children-sbooks/readers/a-children-s-history-of-punjab-urdu-version.html
* Oxford University Press Pakistan, Dotty the Unique Zebra by Batul Tunio: https://oup.com.pk/children-sbooks/picture-books.html?p=2
* Paramount Computer My Companion Book-1 (Affiliated) by Tania Mughees: https://paramountbooks.com.pk/products/paramount-computer-my-companion-book-1-affiliated
* Computer My Companion Book 6 by Tania Mughees: https://paramountbooks.com.pk/products/computer-my-companion-book-6

## Release 0.3.0 schema

V6 groups sale lines under invoices and assigns each pre-existing sale its own legacy invoice.
V7 adds return staff, timestamp and restock fields. The historical return workflow always
restocked accepted copies. V8 introduces per-edition thresholds with a default of five
and a shared availability view. V9 creates the movement ledger and records current
balances at activation. Earlier quantities, times and staff remain unavailable wherever
the original schema omitted them. The migration leaves existing stock and price data intact.
