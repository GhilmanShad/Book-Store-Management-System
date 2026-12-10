Bookstore Inventory and Staff Management System | Release 0.3.0

Ubuntu quick start (JDK 17 and an internet connection for the first build)
  cd source  # from the Bookstore project root
  java -version
  chmod +x mvnw
  read -rsp "Choose the initial owner password (at least 12 characters): " BOOKSTORE_OWNER_PASSWORD
  echo
  export BOOKSTORE_OWNER_PASSWORD
  ./mvnw test
  ./mvnw spring-boot:run

Open http://localhost:8080. Login name: owner. Password: the one supplied at first launch.
Open Owner desk > Employees to create an employee demo login. Sign in using a second browser or private window to try the employee sales desk and read-only book and publisher catalogues. There are no shared default passwords. Existing owner credentials are kept across restarts. Set BOOKSTORE_DB_PASSWORD before the first launch if you want a nonempty embedded database password and reuse its value on later launches.

Use Ctrl+C to stop the local server. Run again from the same source directory to reopen the same data/bookstore.mv.db. Maven or the wrapper requires access to Maven Central. Maven packaging produces target/bookstore-0.3.0.jar.

Features: title/author search, per-edition prices and stock, staff management, sales, linked returns, suppliers, manual ordering, and partial receiving. Use Sales & returns for a multi-edition cart, printed invoices and invoice-based returns. Dates use Asia/Karachi. The owner dashboard shows financial totals, stock alerts, and a filtered movement history. Owner entries record in-store transactions at the current shop date. Sale and supplier receipt histories are separate. Sample prices and opening quantities are demonstration values.

Source and tests: source/src. Seed sources: database/README.md. Deployment and backup: deployment/README.md. Course notes: report/. Sole student member: Ghilman Shad Ali. Contribution: selection of the bookstore and definition of its business requirements.

Publisher catalogue: Bookstore loads supported publisher listings automatically at startup and continues in the background. Open Publisher catalogue from the sidebar to search the saved titles. Search stored titles by title, author or ISBN. Prices show the last check time, and Book details can check supported pages live. Sync requires internet access. The index covers public listings and never edits shop stock.

Release verification and browser evidence are in tests/Acceptance-results.md and tests/evidence. Tests use isolated H2 databases. The Word and PDF report and review forms are included in the local coursework package.

Public source and tests: https://github.com/GhilmanShad/Book-Store-Management-System
Public deployment and review sign-offs remain pending.
