package pk.bookstore;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Instant;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PublisherListingsTest {
    private final Clock clock = Clock.systemUTC();
    private final PublisherListings listings = new PublisherListings(clock, new PublisherCatalogue(clock), null);
    private final LocalDateTime checked = LocalDateTime.of(2026, 12, 6, 9, 30);

    @AfterEach void stopRequests() { listings.stop(); }

    @Test void syncResumesAndLocalSearchIncludesLaterPages() {
        var data = new org.springframework.jdbc.datasource.DriverManagerDataSource(
            "jdbc:h2:mem:publisher-index-test;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        org.flywaydb.core.Flyway.configure().dataSource(data).load().migrate();
        var db = new org.springframework.jdbc.core.JdbcTemplate(data);
        var importer = spy(new PublisherListings(clock, new PublisherCatalogue(clock), db));
        var search = new PublisherListings(clock, new PublisherCatalogue(clock), db);
        var section = PublisherListings.Section.COMPUTER;
        var source = section.feeds.get(0);
        var book = new PublisherCatalogue.Quote("Example Reader", "Test Author", "9789692105361", "", "Paramount Books",
            "https://paramountbooks.com.pk/products/example-reader", null, checked);
        try {
            for (var other : section.feeds.subList(1, section.feeds.size())) {
                doReturn(new PublisherListings.Listing(List.of(), false, false, Instant.MAX)).when(importer).load(other, 1);
            }
            doReturn(new PublisherListings.Listing(List.of(), true, false, Instant.MAX)).when(importer).load(source, 1);
            doReturn(new PublisherListings.Listing(List.of(book), false, false, Instant.MAX)).when(importer).load(source, 2);
            assertFalse(importer.sync(section).complete());
            assertTrue(search.find(section, "Example Reader").books().isEmpty());
            assertTrue(importer.sync(section).complete());
            assertEquals(List.of(book), search.find(section, "Example Reader").books());
            assertEquals(1, search.find(section, "978-9692105361").total());
            assertEquals(0, importer.sync(section).pages());
            assertEquals(20, db.queryForObject("SELECT stock FROM edition WHERE title LIKE 'Paramount Computer%'", Integer.class));
        } finally {
            importer.stop();
            search.stop();
        }
    }

    @Test void includesThePublicOxfordBookCategories() {
        var all = PublisherListings.Section.ALL.feeds;
        assertEquals(73, all.stream().map(PublisherListings.Feed::url)
            .filter(url -> url.matches("https://oup\\.com\\.pk/(school-textbooks|children-sbooks|academic-generalbooks|dictionaries-references|oxfordaqa)(/[a-z0-9-]+)?\\.html"))
            .count());
        for (var section : List.of(PublisherListings.Section.SCHOOL, PublisherListings.Section.READERS,
            PublisherListings.Section.ACADEMIC, PublisherListings.Section.REFERENCES, PublisherListings.Section.AQA)) {
            assertFalse(section.feeds.isEmpty());
            assertTrue(all.containsAll(section.feeds));
        }
    }

    @Test void includesEveryParamountCategoryInItsMatchingSearchFilter() {
        var all = PublisherListings.Section.ALL.feeds;
        for (var section : List.of(PublisherListings.Section.GENERAL, PublisherListings.Section.SCHOOL,
            PublisherListings.Section.READERS, PublisherListings.Section.MEDICINE)) {
            var categories = section.feeds.stream().filter(feed -> !feed.oxford())
                .filter(feed -> !feed.url().endsWith("/all")).toList();
            assertEquals(10, categories.size(), section.name());
            assertTrue(all.containsAll(categories), section.name());
        }
    }

    @Test void extractsTitlesAndPkrFromOxfordCatalogueCards() {
        var url = "https://oup.com.pk/children-sbooks/readers.html";
        var page = Jsoup.parse("""
            <div class="product_card">
              <a class="product-item-photo" href="/readers/demo-book.html"></a>
              <div class="product_title"><a>Example Reader Third Edition</a></div>
              <div class="author_name">Demo Author</div>
              <form data-product-sku="9789697342952"></form>
              <span data-price-type="finalPrice" data-price-amount="1020"><span class="price">PKR 1,020</span></span>
            </div>
            <div class="page_nav"><a title="Next" href="?p=2">Next</a></div>
            """, url);
        var listing = listings.parse(new PublisherListings.Feed(true, url, true), page, checked);
        var book = listing.books().get(0);
        assertEquals("Third Edition", book.edition());
        assertEquals("9789697342952", book.isbn());
        assertEquals("https://oup.com.pk/readers/demo-book.html", book.source());
        assertEquals(new BigDecimal("1020.00"), book.price());
        assertTrue(listing.next());

        page.selectFirst("a.product-item-photo").attr("href", "/catalog/product/view/id/1/s/demo-book/category/2/");
        var listingOnly = listings.parse(new PublisherListings.Feed(true, url, true), page, checked).books().get(0);
        assertEquals(new BigDecimal("1020.00"), listingOnly.price());
        assertFalse(listingOnly.isProductPageCheckable());
    }

    @Test void extractsParamountIsbnAndOmitsNonPkrPrices() {
        var url = "https://paramountbooks.com.pk/collections/readers";
        var page = Jsoup.parse("""
            <ul id="main-collection-products"><li data-product-id="1">
              <a class="item-link" href="/collections/readers/products/demo">
                <p class="item-title">Example Reader</p>
                <div class="item-description">Author: Demo Author ISBN: 9789692105361 Publisher: Example</div>
                <div class="item-price"><span class="price--final" data-amount="995.50" data-currency="Rs.">Rs. 995.50</span></div>
              </a>
            </li></ul>
            """, url);
        var feed = new PublisherListings.Feed(false, url, true);
        var book = listings.parse(feed, page, checked).books().get(0);
        assertEquals("Demo Author", book.author());
        assertEquals("9789692105361", book.isbn());
        assertEquals("https://paramountbooks.com.pk/products/demo", book.source());
        assertEquals(new BigDecimal("995.50"), book.price());

        page.selectFirst("[data-currency]").attr("data-currency", "USD");
        assertNull(listings.parse(feed, page, checked).books().get(0).price());
    }
}
