package pk.bookstore;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import jakarta.annotation.PreDestroy;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

@Service
class PublisherListings {
    private static final int PAGES_PER_LISTING = 3;
    private static final Pattern AUTHOR = Pattern.compile("(?i)\\bAuthor:\\s*(.*?)\\s*(?:ISBN|Publisher|Category):");
    private static final Pattern ISBN = Pattern.compile("(?i)\\bISBN:\\s*([0-9X-]{10,17})(?![0-9X-])");
    private static final Pattern OXFORD_LISTING_ONLY = Pattern.compile(
        "https://oup\\.com\\.pk/catalog/product/view/id/[0-9]+/s/[a-z0-9-]+/category/[0-9]+/?");
    private static final int FRESH_SECONDS = 90;

    private static final Feed OXFORD_FEATURED = new Feed(true, "https://oup.com.pk/book-store", false);
    private static final Feed OXFORD_READERS = new Feed(true, "https://oup.com.pk/children-sbooks/readers.html", true);
    private static final Feed OXFORD_MEDICINE = new Feed(true, "https://oup.com.pk/academic-generalbooks/medicine.html", true);
    private static final Feed PARAMOUNT_GENERAL = new Feed(false, "https://paramountbooks.com.pk/collections/all", true);
    private static final Feed PARAMOUNT_READERS = new Feed(false, "https://paramountbooks.com.pk/collections/readers", true);
    private static final Feed PARAMOUNT_COMPUTER = new Feed(false, "https://paramountbooks.com.pk/collections/computer-my-companion", true);
    private static final Feed PARAMOUNT_MEDICAL = new Feed(false, "https://paramountbooks.com.pk/collections/pathology", true);

    enum Section {
        ALL("All categories", List.of(OXFORD_FEATURED, OXFORD_READERS, OXFORD_MEDICINE,
            PARAMOUNT_GENERAL, PARAMOUNT_READERS, PARAMOUNT_COMPUTER, PARAMOUNT_MEDICAL)),
        GENERAL("Featured and general", List.of(OXFORD_FEATURED, PARAMOUNT_GENERAL)),
        READERS("Children’s readers", List.of(OXFORD_READERS, PARAMOUNT_READERS)),
        COMPUTER("Computer books", List.of(PARAMOUNT_COMPUTER)),
        MEDICINE("Medical books", List.of(OXFORD_MEDICINE, PARAMOUNT_MEDICAL));

        final String label;
        final List<Feed> feeds;

        Section(String label, List<Feed> feeds) {
            this.label = label;
            this.feeds = feeds;
        }

        public String getLabel() { return label; }
    }

    record Feed(boolean oxford, String url, boolean paginated) {
        String pageUrl(int page) {
            String query = oxford ? (page == 1 ? "" : "?p=" + page)
                : "?view=mode-list" + (page == 1 ? "" : "&page=" + page);
            return url + query;
        }
    }

    record Result(List<PublisherCatalogue.Quote> books, boolean partial) {}
    record Listing(List<PublisherCatalogue.Quote> books, boolean next, boolean unavailable, Instant expires) {}

    private final Clock clock;
    private final PublisherCatalogue catalogue;
    private final Map<String, Listing> cache = new ConcurrentHashMap<>();
    private final ExecutorService requests = Executors.newFixedThreadPool(4);

    PublisherListings(Clock clock, PublisherCatalogue catalogue) {
        this.clock = clock;
        this.catalogue = catalogue;
    }

    @PreDestroy
    void stop() { requests.shutdownNow(); }

    Result find(Section section, String query) {
        List<Feed> feeds = section == Section.ALL && query.isBlank()
            ? Section.GENERAL.feeds : section.feeds;
        var pending = feeds.stream()
            .map(feed -> CompletableFuture.supplyAsync(() -> searchFeed(feed, query), requests)).toList();

        Map<String, PublisherCatalogue.Quote> results = new LinkedHashMap<>();
        boolean partial = false;
        for (var task : pending) {
            Result listing = task.join();
            partial |= listing.partial();
            for (var book : listing.books()) {
                String key = book.isbn().isBlank() ? book.source() : book.publisher() + ":" + book.isbn();
                results.merge(key, book, (first, other) -> first.price() == null ? other : first);
            }
        }

        if (section == Section.ALL && !query.isBlank() && results.isEmpty()) {
            for (var book : catalogue.search(query).stream().limit(2).toList()) {
                try {
                    var quote = catalogue.fetch(book.url());
                    results.put(quote.source(), quote);
                } catch (IOException unavailable) {
                    partial = true;
                }
            }
        }
        return new Result(List.copyOf(results.values()), partial);
    }

    private Result searchFeed(Feed feed, String query) {
        var books = new ArrayList<PublisherCatalogue.Quote>();
        boolean unavailable = false;
        for (int page = 1; page <= PAGES_PER_LISTING; page++) {
            Listing listing = load(feed, page);
            unavailable |= listing.unavailable();
            listing.books().stream().filter(book -> matches(book, query)).forEach(books::add);
            if (!listing.next()) break;
        }
        return new Result(List.copyOf(books), unavailable);
    }

    Listing load(Feed feed, int page) {
        String url = feed.pageUrl(page);
        return cache.compute(url, (source, saved) -> {
            if (saved != null && saved.expires().isAfter(clock.instant())) return saved;
            try {
                return parse(feed, PublisherCatalogue.readPage(source), LocalDateTime.now(clock));
            } catch (IOException unavailable) {
                return new Listing(List.of(), false, true, clock.instant().plusSeconds(20));
            }
        });
    }

    Listing parse(Feed feed, Document page, LocalDateTime checkedAt) {
        var books = new ArrayList<PublisherCatalogue.Quote>();
        var cards = page.select(feed.oxford() ? ".product_card" : "#main-collection-products li[data-product-id]");
        for (Element card : cards) {
            Element link = card.selectFirst(feed.oxford() ? "a.product-item-photo" : "a.item-link");
            String title = PublisherCatalogue.text(card.selectFirst(feed.oxford() ? ".product_title a" : ".item-title"));
            if (link == null || title.isBlank()) continue;
            String source = link.absUrl("href");
            try {
                source = catalogue.productUrl(source);
            } catch (IllegalArgumentException invalid) {
                if (!feed.oxford() || !OXFORD_LISTING_ONLY.matcher(source).matches()) continue;
            }

            String description = PublisherCatalogue.text(card.selectFirst(".item-description"));
            String author = feed.oxford() ? PublisherCatalogue.text(card.selectFirst(".author_name")) : extract(AUTHOR, description);
            String isbn = extract(ISBN, description);
            BigDecimal price = listingPrice(feed, card);
            books.add(new PublisherCatalogue.Quote(title, author, isbn, PublisherCatalogue.editionIn(title),
                feed.oxford() ? PublisherCatalogue.OXFORD : PublisherCatalogue.PARAMOUNT, source, price, checkedAt));
        }
        boolean next = feed.paginated() && page.selectFirst(feed.oxford()
            ? ".page_nav a[title=Next]" : "link[rel=next], a.pagination__item--next") != null;
        boolean unavailable = books.isEmpty() && cards.isEmpty() && page.selectFirst(".message.empty, #main-collection-products") == null;
        return new Listing(List.copyOf(books), next, unavailable, clock.instant().plusSeconds(FRESH_SECONDS));
    }

    private static boolean matches(PublisherCatalogue.Quote book, String query) {
        String isbn = query.replaceAll("[\\s-]+", "");
        String words = PublisherCatalogue.normalize(query);
        String text = PublisherCatalogue.normalize(book.title() + " " + book.author() + " " + book.publisher());
        return words.isEmpty() || (!book.isbn().isBlank() && book.isbn().replace("-", "").equalsIgnoreCase(isbn))
            || Arrays.stream(words.split(" ")).allMatch(text::contains);
    }

    private static BigDecimal listingPrice(Feed feed, Element card) {
        Element price = card.selectFirst(feed.oxford()
            ? "[data-price-type=finalPrice] .price" : ".item-price .price--final[data-amount]");
        if (price == null) return null;
        if (feed.oxford()) {
            return price.text().startsWith("PKR")
                ? PublisherCatalogue.price(price.parent().attr("data-price-amount"), "PKR") : null;
        }
        String currency = price.attr("data-currency");
        return PublisherCatalogue.price(price.attr("data-amount"), currency.equals("Rs.") ? "PKR" : currency);
    }

    private static String extract(Pattern pattern, String description) {
        var match = pattern.matcher(description);
        return match.find() ? match.group(1).strip() : "";
    }
}
