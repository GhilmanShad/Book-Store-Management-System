CREATE TABLE publisher_listing (
 feed VARCHAR(500) NOT NULL, source_url VARCHAR(500) NOT NULL,
 title VARCHAR(600) NOT NULL, author VARCHAR(600) NOT NULL, isbn VARCHAR(40) NOT NULL,
 edition_label VARCHAR(100) NOT NULL, publisher VARCHAR(160) NOT NULL,
 price DECIMAL(12,2), checked_at TIMESTAMP NOT NULL,
 PRIMARY KEY (feed, source_url)
);
CREATE TABLE publisher_import (
 feed VARCHAR(500) PRIMARY KEY, next_page INT NOT NULL
);
