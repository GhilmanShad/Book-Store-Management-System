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
    private final PublisherListings listings = new PublisherListings(clock, new PublisherCatalogue(clock));
    private final LocalDateTime checked = LocalDateTime.of(2026, 12, 6, 9, 30);

    @AfterEach void stopRequests() { listings.stop(); }

    @Test void searchIncludesMatchesFromLaterPublisherListings() {
        var source = PublisherListings.Section.COMPUTER.feeds.get(0);
        var book = new PublisherCatalogue.Quote("Example Reader", "Test Author", "", "", "Paramount Books",
            "https://paramountbooks.com.pk/products/example-reader", new BigDecimal("100.00"), checked);
        var search = spy(listings);
        try {
            doReturn(new PublisherListings.Listing(List.of(), true, false, Instant.MAX)).when(search).load(source, 1);
            doReturn(new PublisherListings.Listing(List.of(book), false, false, Instant.MAX)).when(search).load(source, 2);
            assertEquals(List.of(book), search.find(PublisherListings.Section.COMPUTER, "Example Reader").books());
            verify(search, never()).load(source, 3);
        } finally {
            search.stop();
        }
    }

    @Test void extractsTitlesAndPkrFromOxfordCatalogueCards() {
        var url = "https://oup.com.pk/children-sbooks/readers.html";
        var page = Jsoup.parse("""
            <div class="product_card">
              <a class="product-item-photo" href="/readers/demo-book.html"></a>
              <div class="product_title"><a>Example Reader Third Edition</a></div>
              <div class="author_name">Demo Author</div>
              <span data-price-type="finalPrice" data-price-amount="1020"><span class="price">PKR 1,020</span></span>
            </div>
            <div class="page_nav"><a title="Next" href="?p=2">Next</a></div>
            """, url);
        var listing = listings.parse(new PublisherListings.Feed(true, url, true), page, checked);
        var book = listing.books().get(0);
        assertEquals("Third Edition", book.edition());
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
