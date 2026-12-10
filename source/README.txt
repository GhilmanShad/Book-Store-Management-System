Bookstore Inventory and Staff Management System | Development build 0.2.0

Ubuntu quick start (JDK 17 and an internet connection for the first build)
  # Run the commands below from this source directory.
  java -version
  chmod +x mvnw
  read -rsp "Choose the initial owner password (at least 12 characters): " BOOKSTORE_OWNER_PASSWORD
  echo
  export BOOKSTORE_OWNER_PASSWORD
  ./mvnw test
  ./mvnw spring-boot:run

Open http://localhost:8080. Login name: owner. Password: the one supplied at first launch.
Open Owner desk > Employees to create an employee demo login. Sign in using a second browser or private window to try the employee sales desk and read-only book and publisher catalogues. There are no shared default passwords. Existing owner credentials are kept across restarts. Set BOOKSTORE_DB_PASSWORD before the first launch if you want a nonempty embedded database password and reuse its value on later launches.

Use Ctrl+C to stop the local server. Run again from the same source directory to reopen the same data/bookstore.mv.db. Maven or the wrapper requires access to Maven Central. Maven packaging produces target/bookstore-0.2.0.jar.

Features: title/author search, per-edition prices and stock, staff management, sales, linked returns, suppliers, manual ordering, and partial receiving. One transaction form handles one edition. Dates use Asia/Karachi. Owner entries record in-store transactions at the current shop date. Sale and supplier receipt histories are separate. Sample prices and opening quantities are demonstration values.

Source and tests: source/src. Seed sources: database/README.md. Deployment and backup: deployment/README.md. Course notes: report/. Sole student member: Ghilman Shad Ali. Contribution: selection of the bookstore and definition of its business requirements.

Publisher catalogue: Bookstore loads supported publisher listings automatically at startup and continues in the background. Open Publisher catalogue from the sidebar to search the saved titles. Search stored titles by title, author or ISBN. Prices show the last check time, and Book details can check supported pages live. Sync requires internet access. The index covers public listings and never edits shop stock.

Verification on 6 December 2026: all seven Spring/H2 integration tests and browser cases A–E passed. Automation used isolated H2 databases. Case D verified a file-backed store restart and recovery to a separate directory. See tests/Acceptance-results.md and tests/evidence from the project root. The report and independent review records are part of the coursework package.

Public source and tests: https://github.com/GhilmanShad/Book-Store-Management-System
Public deployment and review sign-offs remain pending.
