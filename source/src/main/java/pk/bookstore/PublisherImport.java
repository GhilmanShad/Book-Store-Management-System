package pk.bookstore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "bookstore.publisher.auto-sync", havingValue = "true", matchIfMissing = true)
class PublisherImport {
    private static final Logger LOG = LoggerFactory.getLogger(PublisherImport.class);
    private final PublisherListings listings;

    PublisherImport(PublisherListings listings) {
        this.listings = listings;
    }

    @Scheduled(initialDelay = 1_000, fixedDelay = 30_000)
    void continueImport() {
        try {
            if (!listings.isComplete(PublisherListings.Section.ALL)) {
                listings.sync(PublisherListings.Section.ALL);
            }
        } catch (RuntimeException problem) {
            LOG.warn("Publisher import batch failed. Saved listings remain available.", problem);
        }
    }
}
