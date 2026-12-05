# Deploy and recover
From the Bookstore directory, with Docker installed and BOOKSTORE_OWNER_PASSWORD exported:
```sh
docker build -f deployment/Dockerfile -t bookstore:0.2.0 .
docker run --name bookstore -p 127.0.0.1:8080:8080 -e BOOKSTORE_OWNER_PASSWORD -v bookstore-data:/app/data bookstore:0.2.0
```
Keep one instance and attach a persistent volume. Configure HTTPS through the hosting platform before enabling external access. The local browser address is http://localhost:8080. A public URL must be recorded after an actual deployment.

For a local file database, stop the application and run deployment/backup.sh source shop-backup.tgz from the Bookstore directory. Run deployment/restore.sh shop-backup.tgz restored-data to unpack into a new directory. With the application stopped, set BOOKSTORE_DB_URL to jdbc:h2:file:/absolute/path/to/restored-data/bookstore;DATABASE_TO_LOWER=TRUE (quote the whole value in a shell), use the original database password, and launch the application. Compare the catalogue and transaction history before using the restored database.
