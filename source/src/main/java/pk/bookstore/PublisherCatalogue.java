package pk.bookstore;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jsoup.HttpStatusException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

@Service
class PublisherCatalogue {
    private static final Pattern OXFORD_PRODUCT = Pattern.compile(
        "/(?:[a-z0-9-]+/)*[a-z0-9][a-z0-9-]*\\.html");
    private static final Pattern OXFORD_RESERVED = Pattern.compile(
        "/(?:catalog|catalogsearch|checkout|customer|index|review|wishlist|media|control|newsletter|tag|sales|onestepcheckout|poll|sendfriend|customize|downloadable|searchautocomplete)/");
    private static final Pattern PARAMOUNT_PRODUCT = Pattern.compile(
        "/(?:collections/[a-z0-9-]+/)?products/[a-z0-9][a-z0-9-]*/?");
    private static final Pattern PARAMOUNT_VARIANT = Pattern.compile("(?i)(?:^|&)variant=");
    private static final Pattern EDITION_IN_TITLE = Pattern.compile(
        "(?i)\\b((?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|[1-9]\\d*(?:st|nd|rd|th)) edition)\\b");
    static final String OXFORD = "Oxford University Press Pakistan";
    static final String PARAMOUNT = "Paramount Books";
    private static final List<Reference> REFERENCES = List.of(
        new Reference("A Children's History of Khyber Pakhtunkhwa (English Version)", "Hamida Khuhro", "9780199066810", OXFORD,
            "https://oup.com.pk/a-children-s-history-of-khyber-pakhtunkhwa.html"),
        new Reference("A Children's History of Punjab (Urdu Version)", "Hamida Khuhro", "9780199069828", OXFORD,
            "https://oup.com.pk/children-sbooks/readers/a-children-s-history-of-punjab-urdu-version.html"),
        new Reference("Oxford Handbook of Ophthalmology Fourth Edition", "Alastair K. O. Denniston and Philip I. Murray", "9780198816751", OXFORD,
            "https://oup.com.pk/oxford-handbook-of-ophthalmology-fourth-edition.html"),
        new Reference("Oxford Handbook of Urology Fourth Edition", "John Reynard, Simon Brewster, Suzanne Biers and Naomi Laura Neal", "9780198783480", OXFORD,
            "https://oup.com.pk/oxford-handbook-of-urology-fourth-edition.html"),
        new Reference("Paramount Computer My Companion Book 1 (Affiliated)", "Tania Mughees", "9789692105361", PARAMOUNT,
            "https://paramountbooks.com.pk/products/paramount-computer-my-companion-book-1-affiliated"),
        new Reference("Paramount Computer My Companion Book 2 (Affiliated)", "Tania Mughees", "9789692105378", PARAMOUNT,
            "https://paramountbooks.com.pk/products/paramount-computer-my-companion-book-2-affiliated"),
        new Reference("Computer My Companion Book 4", "Tania Mughees", "9789696373506", PARAMOUNT,
            "https://paramountbooks.com.pk/products/computer-my-companion-book-4"),
        new Reference("Computer My Companion Book 6 (PCTB)", "Syed Hassan Abbas Rizvi", "9789692109888", PARAMOUNT,
            "https://paramountbooks.com.pk/products/paramount-computer-my-companion-book-6-pctb"),
        new Reference("Computer My Companion Book 8 (PCTB)", "Syed Hassan Abbas Rizvi", "9789692109901", PARAMOUNT,
            "https://paramountbooks.com.pk/products/paramount-computer-my-companion-book-8-pctb"));

    record Reference(String title, String author, String isbn, String publisher, String url) {}
    record Quote(String title, String author, String isbn, String edition, String publisher, String source,
                 BigDecimal price, LocalDateTime checkedAt) {
        public boolean isProductPageCheckable() {
            return !source.startsWith("https://oup.com.pk/catalog/product/view/");
        }
    }

    private final Clock clock;

    PublisherCatalogue(Clock clock) {
        this.clock = clock;
    }

    List<Reference> search(String query) {
        if (query.length() > 100) return List.of();
        String key = normalize(query);
        String isbn = query.replaceAll("[\\s-]+", "");
        return REFERENCES.stream().filter(book -> isbn.equalsIgnoreCase(book.isbn())
            || normalize(book.title() + " " + book.author() + " " + book.publisher()).contains(key)).toList();
    }

    String productUrl(String input) {
        URI url;
        try {
            url = URI.create(input.strip());
        } catch (IllegalArgumentException malformed) {
            throw new IllegalArgumentException("Enter a product link from one of the supported publishers.");
        }
        String host = url.getHost();
        String path = url.getRawPath();
        if (!"https".equalsIgnoreCase(url.getScheme()) || host == null || path == null
            || url.getRawUserInfo() != null || url.getPort() != -1) {
            throw new IllegalArgumentException("Enter a secure publisher product link beginning with https://.");
        }
        if (host.equalsIgnoreCase("oup.com.pk") && OXFORD_PRODUCT.matcher(path).matches()
            && !OXFORD_RESERVED.matcher(path).find()) {
            return "https://oup.com.pk" + path;
        }
        if (host.equalsIgnoreCase("paramountbooks.com.pk") && PARAMOUNT_PRODUCT.matcher(path).matches()) {
            if (url.getQuery() != null && PARAMOUNT_VARIANT.matcher(url.getQuery()).find()) {
                throw new IllegalArgumentException("Check this variant’s price on the publisher page directly.");
            }
            return "https://paramountbooks.com.pk" + path.substring(path.lastIndexOf("/products/")).replaceFirst("/$", "");
        }
        throw new IllegalArgumentException("Use a book’s product page from Oxford University Press Pakistan or Paramount Books.");
    }

    Quote fetch(String source) throws IOException {
        String verifiedSource = productUrl(source);
        try {
            Document page = readPage(verifiedSource);
            return parse(verifiedSource, page, LocalDateTime.now(clock));
        } catch (HttpStatusException upstream) {
            if (upstream.getStatusCode() == 429) {
                throw new IOException("The publisher is limiting requests. Try again later or open the publisher page.");
            }
            throw new IOException("The publisher page could not be checked. Open the publisher page to verify the price.");
        } catch (IOException unavailable) {
            throw new IOException("The publisher page could not be checked. Open the publisher page to verify the price.");
        }
    }

    Quote parse(String source, Document page, LocalDateTime checkedAt) throws IOException {
        Element heading = page.selectFirst("h1");
        String title = heading == null ? meta(page, "og:title") : heading.text();
        if (title.isBlank() || !meta(page, "og:type").equalsIgnoreCase("product")) {
            throw new IOException("The publisher did not return a book product page.");
        }
        boolean oxford = URI.create(source).getHost().equals("oup.com.pk");
        String priceProperty = oxford ? "product:price:" : "og:price:";
        String amount = meta(page, priceProperty + "amount");
        String currency = meta(page, priceProperty + "currency");
        BigDecimal price = price(amount, currency);

        String author = oxford ? text(page.selectFirst(".author_title")) : field(page, "Author");
        String isbn = oxford ? text(page.selectFirst(".variant_price.isbn")) : field(page, "ISBN");
        String edition = oxford ? "" : field(page, "Edition No");
        if (edition.matches("0+")) edition = "";
        if (edition.isBlank()) edition = editionIn(title);
        String publisher = oxford ? OXFORD : field(page, "Publisher");
        return new Quote(title, author, isbn, edition, publisher.isBlank() ? PARAMOUNT : publisher,
            source, price, checkedAt);
    }

    static Document readPage(String source) throws IOException {
        return Jsoup.connect(source)
            .userAgent("BookstoreCatalogue/1.0")
            .followRedirects(false)
            .timeout(5000)
            .maxBodySize(2 * 1024 * 1024)
            .get();
    }

    static BigDecimal price(String amount, String currency) {
        return amount.matches("[0-9]{1,10}(?:\\.[0-9]{1,2})?") && currency.equalsIgnoreCase("PKR")
            ? new BigDecimal(amount).setScale(2) : null;
    }

    static String editionIn(String title) {
        var inTitle = EDITION_IN_TITLE.matcher(title);
        return inTitle.find() ? inTitle.group(1) : "";
    }

    static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static String meta(Document page, String property) {
        Element element = page.selectFirst("meta[property='" + property + "']");
        return element == null ? "" : element.attr("content").strip();
    }

    private static String field(Document page, String label) {
        for (Element cell : page.select("td, th")) {
            if (cell.text().replaceFirst(":$", "").strip().equalsIgnoreCase(label)) {
                return text(cell.nextElementSibling());
            }
        }
        return "";
    }

    static String text(Element element) {
        return element == null ? "" : element.text();
    }
}
