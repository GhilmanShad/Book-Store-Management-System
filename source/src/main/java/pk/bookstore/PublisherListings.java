package pk.bookstore;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Service
class PublisherListings {
    static final int DISPLAY_LIMIT = 150;
    private static final Pattern AUTHOR = Pattern.compile("(?i)\\bAuthor:\\s*(.*?)\\s*(?:ISBN|Publisher|Category):");
    private static final Pattern ISBN = Pattern.compile("(?i)\\bISBN:\\s*([0-9X-]{10,17})(?![0-9X-])");
    private static final Pattern OXFORD_LISTING_ONLY = Pattern.compile(
        "https://oup\\.com\\.pk/catalog/product/view/id/[0-9]+/s/[a-z0-9-]+/category/[0-9]+/?");
    private static final int FRESH_SECONDS = 90;

    private static final Feed OXFORD_FEATURED = new Feed(true, "https://oup.com.pk/book-store", false);
    private static final Feed OXFORD_SCHOOL = new Feed(true, "https://oup.com.pk/school-textbooks.html", true);
    private static final Feed OXFORD_SCIENCE = new Feed(true, "https://oup.com.pk/school-textbooks/science.html", true);
    private static final Feed OXFORD_AMAZING_SCIENCE = new Feed(true,
        "https://oup.com.pk/school-textbooks/science/new-amazing-science.html", true);
    private static final Feed OXFORD_CHILDREN = new Feed(true, "https://oup.com.pk/children-sbooks.html", true);
    private static final Feed OXFORD_ACADEMIC = new Feed(true, "https://oup.com.pk/academic-generalbooks.html", true);
    private static final Feed OXFORD_READERS = new Feed(true, "https://oup.com.pk/children-sbooks/readers.html", true);
    private static final Feed OXFORD_MEDICINE = new Feed(true, "https://oup.com.pk/academic-generalbooks/medicine.html", true);
    private static final Feed PARAMOUNT_GENERAL = new Feed(false, "https://paramountbooks.com.pk/collections/all", true);
    private static final Feed PARAMOUNT_READERS = new Feed(false, "https://paramountbooks.com.pk/collections/readers", true);
    private static final Feed PARAMOUNT_COMPUTER = new Feed(false, "https://paramountbooks.com.pk/collections/computer-my-companion", true);
    private static final Feed PARAMOUNT_MEDICAL = new Feed(false, "https://paramountbooks.com.pk/collections/pathology", true);

    private static final List<Feed> OXFORD_CATEGORIES = categoryLines("oxford-categories.txt").stream()
        .map(path -> new Feed(true, "https://oup.com.pk/" + path, true)).toList();
    private static final List<String> PARAMOUNT_CATEGORIES = categoryLines("paramount-categories.txt");

    private static List<String> categoryLines(String file) {
        try (var input = PublisherListings.class.getResourceAsStream("/" + file);
             var reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                 java.util.Objects.requireNonNull(input), java.nio.charset.StandardCharsets.UTF_8))) {
            return reader.lines().filter(path -> !path.isBlank() && !path.startsWith("#")).toList();
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read publisher categories from " + file, error);
        }
    }

    private static List<Feed> oxfordGroup(String prefix, Feed... first) {
        return combine(List.of(first), OXFORD_CATEGORIES.stream()
            .filter(feed -> feed.url().startsWith("https://oup.com.pk/" + prefix)).toList());
    }

    private static List<Feed> paramountGroup(String category) {
        return PARAMOUNT_CATEGORIES.stream().filter(line -> line.startsWith(category))
            .map(line -> new Feed(false, "https://paramountbooks.com.pk" + line.substring(line.indexOf(' ') + 1), true))
            .toList();
    }

    private static List<Feed> combine(List<Feed> first, List<Feed> second) {
        return java.util.stream.Stream.concat(first.stream(), second.stream()).distinct().toList();
    }

    private static List<Feed> allCategories() {
        var paramount = paramountGroup("");
        var extra = new ArrayList<Feed>();
        // Alternate publishers while bringing additional categories into the index.
        for (int index = 0; index < OXFORD_CATEGORIES.size(); index++) {
            if (index < paramount.size()) extra.add(paramount.get(index));
            extra.add(OXFORD_CATEGORIES.get(index));
        }
        return combine(List.of(OXFORD_AMAZING_SCIENCE, OXFORD_SCIENCE, OXFORD_FEATURED, OXFORD_SCHOOL,
            OXFORD_CHILDREN, OXFORD_ACADEMIC, OXFORD_READERS, OXFORD_MEDICINE, PARAMOUNT_GENERAL,
            PARAMOUNT_READERS, PARAMOUNT_COMPUTER, PARAMOUNT_MEDICAL), extra);
    }

    enum Section {
        ALL("All categories", allCategories()),
        GENERAL("Featured and general", combine(List.of(OXFORD_FEATURED, OXFORD_ACADEMIC, PARAMOUNT_GENERAL),
            paramountGroup("GENERAL"))),
        SCHOOL("School textbooks", combine(oxfordGroup("school-textbooks", OXFORD_AMAZING_SCIENCE),
            paramountGroup("SCHOOL"))),
        READERS("Children’s books", combine(oxfordGroup("children-sbooks", PARAMOUNT_READERS),
            paramountGroup("READERS"))),
        ACADEMIC("Higher education and academic", oxfordGroup("academic-generalbooks")),
        REFERENCES("Dictionaries and references", oxfordGroup("dictionaries-references")),
        AQA("OxfordAQA", oxfordGroup("oxfordaqa")),
        COMPUTER("Computer books", oxfordGroup("school-textbooks/computer-studies", PARAMOUNT_COMPUTER,
            new Feed(false, "https://paramountbooks.com.pk/collections/computer", true))),
        MEDICINE("Medical books", combine(List.of(OXFORD_MEDICINE, PARAMOUNT_MEDICAL), paramountGroup("MEDICINE")));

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

    record Result(List<PublisherCatalogue.Quote> books, int total) {}
    record SyncSummary(int pages, int failures, boolean complete) {}
    record Listing(List<PublisherCatalogue.Quote> books, boolean next, boolean unavailable, Instant expires) {}

    private final Clock clock;
    private final JdbcTemplate db;
    private final PublisherCatalogue catalogue;
    private int nextFeed;
    private final Map<String, Listing> cache = new ConcurrentHashMap<>();
    private final ExecutorService requests = Executors.newFixedThreadPool(4);

    PublisherListings(Clock clock, PublisherCatalogue catalogue, JdbcTemplate db) {
        this.db = db;
        this.clock = clock;
        this.catalogue = catalogue;
    }

    @PreDestroy
    void stop() { requests.shutdownNow(); }

    Result find(Section section, String query) {
        var args = new ArrayList<Object>();
        var placeholders = java.util.Collections.nCopies(section.feeds.size(), "?");
        section.feeds.forEach(feed -> args.add(feed.url()));
        String filter = " WHERE feed IN (" + String.join(",", placeholders) + ")";
        String words = PublisherCatalogue.normalize(query);
        if (!words.isEmpty()) {
            String isbn = query.replaceAll("[^0-9xX]", "");
            if (query.matches("[0-9xX -]+")) {
                filter += " AND (LOCATE(LOWER(?), LOWER(REPLACE(isbn, '-', ''))) > 0 OR LOCATE(LOWER(?), LOWER(title)) > 0)";
                args.add(isbn);
                args.add(words);
            } else {
                for (String word : words.split(" ")) {
                    filter += " AND LOCATE(?, LOWER(title || ' ' || author || ' ' || publisher || ' ' || edition_label)) > 0";
                    args.add(word);
                }
            }
        }
        String matches = """
            FROM (SELECT publisher_listing.*, ROW_NUMBER() OVER (
                PARTITION BY CASE WHEN isbn <> '' THEN publisher || ':' || REPLACE(isbn, '-', '') ELSE source_url END
                ORDER BY checked_at DESC, CASE WHEN price IS NULL THEN 1 ELSE 0 END, source_url, feed
            ) AS match_rank
            FROM publisher_listing
            """ + filter + ") matches WHERE match_rank=1";
        int count = db.queryForObject("SELECT COUNT(*) " + matches, Integer.class, args.toArray());
        var rows = db.query("SELECT * " + matches + " ORDER BY LOWER(title), source_url LIMIT " + DISPLAY_LIMIT,
            (row, index) -> new PublisherCatalogue.Quote(row.getString("title"), row.getString("author"),
                row.getString("isbn"), row.getString("edition_label"), row.getString("publisher"),
                row.getString("source_url"), row.getBigDecimal("price"), row.getObject("checked_at", LocalDateTime.class)),
            args.toArray());
        return new Result(rows, count);
    }

    @Transactional
    SyncSummary sync(Section section) {
        var cursors = new LinkedHashMap<Feed, Integer>();
        int size = section.feeds.size();
        int start = section == Section.ALL ? nextFeed : 0;
        int visited = 0;
        for (; visited < size && cursors.size() < 12; visited++) {
            Feed feed = section.feeds.get((start + visited) % size);
            var saved = db.queryForList("SELECT next_page FROM publisher_import WHERE feed=?", Integer.class, feed.url());
            int page = saved.isEmpty() ? 1 : saved.get(0);
            if (page > 0) cursors.put(feed, page);
        }
        if (section == Section.ALL) nextFeed = (start + visited) % size;
        var pending = new LinkedHashMap<Feed, CompletableFuture<Listing>>();
        cursors.forEach((feed, page) ->
            pending.put(feed, CompletableFuture.supplyAsync(() -> load(feed, page), requests)));

        int pages = 0;
        int failures = 0;
        for (var entry : pending.entrySet()) {
            Feed feed = entry.getKey();
            Listing listing = entry.getValue().join();
            if (listing.unavailable()) {
                failures++;
                continue;
            }
            for (var book : listing.books()) {
                db.update("""
                    MERGE INTO publisher_listing(feed,source_url,title,author,isbn,edition_label,publisher,price,checked_at)
                    KEY(feed,source_url) VALUES(?,?,?,?,?,?,?,?,?)
                    """, feed.url(), book.source(), book.title(), book.author(), book.isbn(), book.edition(),
                    book.publisher(), book.price(), book.checkedAt());
            }
            db.update("MERGE INTO publisher_import(feed,next_page) KEY(feed) VALUES(?,?)",
                feed.url(), listing.next() ? cursors.get(feed) + 1 : 0);
            pages++;
        }
        return new SyncSummary(pages, failures, isComplete(section));
    }

    boolean isComplete(Section section) {
        return section.feeds.stream().allMatch(feed -> db.queryForObject(
            "SELECT COUNT(*) FROM publisher_import WHERE feed=? AND next_page=0", Integer.class, feed.url()) == 1);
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
            Element sku = card.selectFirst("[data-product-sku]");
            String isbn = extract(ISBN, description);
            if (feed.oxford() && sku != null && sku.attr("data-product-sku").matches("(?:978|979)[0-9]{10}")) {
                isbn = sku.attr("data-product-sku");
            }
            BigDecimal price = listingPrice(feed, card);
            books.add(new PublisherCatalogue.Quote(title, author, isbn, PublisherCatalogue.editionIn(title),
                feed.oxford() ? PublisherCatalogue.OXFORD : PublisherCatalogue.PARAMOUNT, source, price, checkedAt));
        }
        boolean next = feed.paginated() && page.selectFirst(feed.oxford()
            ? ".page_nav a[title=Next]" : "link[rel=next], a.pagination__item--next") != null;
        boolean unavailable = books.isEmpty() && cards.isEmpty() && page.selectFirst(".message.empty, #main-collection-products") == null;
        return new Listing(List.copyOf(books), next, unavailable, clock.instant().plusSeconds(FRESH_SECONDS));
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
