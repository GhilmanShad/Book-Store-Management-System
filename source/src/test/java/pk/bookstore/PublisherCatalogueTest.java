package pk.bookstore;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

class PublisherCatalogueTest {
    private final PublisherCatalogue catalogue = new PublisherCatalogue(Clock.systemUTC());

    @Test void searchesTitleAuthorAndIsbn() {
        assertEquals(2, catalogue.search("hamida khuhro").size());
        assertEquals("9780198816751", catalogue.search("ophthalmology").get(0).isbn());
        assertEquals("9789692109888", catalogue.search("978-969-210988-8").get(0).isbn());
        assertTrue(catalogue.search("no indexed match").isEmpty());
    }

    @Test void acceptsOnlySupportedProductLinks() {
        assertEquals("https://paramountbooks.com.pk/products/book",
            catalogue.productUrl("https://paramountbooks.com.pk/collections/school/products/book?ref=demo"));
        assertEquals("https://oup.com.pk/readers/book.html",
            catalogue.productUrl("https://oup.com.pk/readers/book.html#description"));
        assertThrows(IllegalArgumentException.class, () -> catalogue.productUrl("https://example.org/book.html"));
        assertThrows(IllegalArgumentException.class, () -> catalogue.productUrl("https://oup.com.pk/catalogsearch/book.html"));
        assertThrows(IllegalArgumentException.class, () -> catalogue.productUrl("https://paramountbooks.com.pk/search"));
        assertThrows(IllegalArgumentException.class, () -> catalogue.productUrl("https://paramountbooks.com.pk/products/book?variant=1"));
    }

    @Test void parsesOxfordTitleEditionAndCurrency() throws Exception {
        var page = Jsoup.parse("""
            <meta property="og:type" content="product">
            <meta property="product:price:amount" content="1250">
            <meta property="product:price:currency" content="PKR">
            <h1>Demo Handbook Fourth Edition</h1>
            <span class="author_title">Demo Author</span>
            <span class="variant_price isbn">9780198816751</span>
            """);
        var checked = LocalDateTime.of(2026, 12, 6, 10, 30);
        var quote = catalogue.parse("https://oup.com.pk/demo.html", page, checked);
        assertEquals("Demo Handbook Fourth Edition", quote.title());
        assertEquals("Demo Author", quote.author());
        assertEquals("Fourth Edition", quote.edition());
        assertEquals("9780198816751", quote.isbn());
        assertEquals(new BigDecimal("1250.00"), quote.price());
        assertEquals(checked, quote.checkedAt());
    }

    @Test void parsesParamountEditionAndOmitsNonPkrPrices() throws Exception {
        var page = Jsoup.parse("""
            <meta property="og:type" content="product">
            <meta property="og:price:amount" content="350.25">
            <meta property="og:price:currency" content="PKR">
            <h1>Demo book</h1>
            <table><tr><td>Author:</td><td>Demo Author</td></tr>
            <tr><td>ISBN:</td><td>9789692105361</td></tr>
            <tr><td>Publisher:</td><td>Paramount Books</td></tr>
            <tr><td>Edition No:</td><td>2</td></tr></table>
            """);
        var checked = LocalDateTime.of(2026, 12, 6, 10, 30);
        var source = "https://paramountbooks.com.pk/products/demo";
        var quote = catalogue.parse(source, page, checked);
        assertEquals("2", quote.edition());
        assertEquals("9789692105361", quote.isbn());
        assertEquals(new BigDecimal("350.25"), quote.price());

        page.selectFirst("meta[property='og:price:currency']").attr("content", "USD");
        assertNull(catalogue.parse(source, page, checked).price());
        page.selectFirst("meta[property='og:price:amount']").remove();
        assertNull(catalogue.parse(source, page, checked).price());
    }
}
