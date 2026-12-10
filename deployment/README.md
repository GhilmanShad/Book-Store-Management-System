# Deploy and recover
From the Bookstore directory, with Docker installed and BOOKSTORE_OWNER_PASSWORD exported:
```sh
docker build -f deployment/Dockerfile -t bookstore:0.3.0 .
docker run --name bookstore -p 127.0.0.1:8080:8080 -e BOOKSTORE_OWNER_PASSWORD -v bookstore-data:/app/data bookstore:0.3.0
```
Keep one instance and attach a persistent volume. Configure HTTPS through the hosting platform before enabling external access. The local browser address is http://localhost:8080. A public URL must be recorded after an actual deployment.

For a local file database, stop the application and run deployment/backup.sh source shop-backup.tgz from the Bookstore directory. Run deployment/restore.sh shop-backup.tgz restored-data to unpack into a new directory. With the application stopped, set BOOKSTORE_DB_URL to jdbc:h2:file:/absolute/path/to/restored-data/bookstore;DATABASE_TO_LOWER=TRUE (quote the whole value in a shell), use the original database password, and launch the application. Compare the catalogue and transaction history before using the restored database.

The coursework ZIP contains an offline Git bundle and the release tags. Recover its submission branch from the extracted Bookstore folder:

```sh
git clone -b submission deployment/bookstore-history.bundle bookstore-history
git -C bookstore-history log --all --oneline --decorate
```

## Verified local deployment and recovery

On 6 December 2026, Bookstore 0.2.0 ran on Ubuntu. Case D rehearsed a full H2 file backup and recovery on a disposable store. After a normal restart and a separate restore, the app showed 317 copies for the tested edition, a three-copy sale at PKR 225.00 each, and a purchase order for 400 with 300 received and 100 pending. The restore matched the source file byte-for-byte before the restored app started.

Public source and tests are maintained on GitHub.
https://github.com/GhilmanShad/Book-Store-Management-System

Public application deployment and its live URL are pending. The application needs a Java 17 container or server, one instance, and a persistent writable data directory.

## Upgrade to 0.3.0

Stop the old process and back up the actual database location. The backup script takes
the parent directory of `data/bookstore.mv.db`. For a custom database location, make
an offline copy of the active `.mv.db` file and store it securely. Use the prior URL
and database password when starting 0.3.0. Flyway applies V6 through V9 before serving
the store. Keep the backup and 0.2.0 artifact together for rollback. Restore into a
fresh directory and point the previous artifact there if rollback is needed.

```sh
cd source
./mvnw -B verify
java -jar target/bookstore-0.3.0.jar
```

This release was packaged with Java 17. Docker configuration was inspected for the
new artifact path and persistent volume. A Docker build and public hosting are pending.
