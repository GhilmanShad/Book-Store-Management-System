package pk.bookstore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "bookstore.publisher.auto-sync", havingValue = "true", matchIfMissing = true)
class PublisherImport implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(PublisherImport.class);
    private final PublisherListings listings;

    PublisherImport(PublisherListings listings) {
        this.listings = listings;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!listings.isEmpty()) return;
        try {
            continueImport();
        } catch (RuntimeException problem) {
            LOG.warn("Initial publisher import failed. Bookstore will retry.", problem);
        }
    }

    @Scheduled(initialDelay = 30_000, fixedDelay = 30_000)
    synchronized void continueImport() {
        if (!listings.isComplete(PublisherListings.Section.ALL)) {
            listings.sync(PublisherListings.Section.ALL);
        }
    }
}
