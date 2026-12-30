package com.blissmp.features;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SwapOfferBookTest {
    @Test void oldTimerCannotExpireReplacementEvenWhenOffersHaveIdenticalValues() {
        var book = new SwapOfferBook<String>();
        UUID sender = UUID.randomUUID(), recipient = UUID.randomUUID();
        var first = book.put(sender, recipient, "fire", "life", true);
        var second = book.put(sender, recipient, "fire", "life", true);
        assertFalse(book.expire(first));
        assertNull(book.take(recipient, sender, first.id().toString()));
        assertSame(second, book.take(recipient, sender, second.id().toString()));
        assertFalse(book.expire(second));
    }

    @Test void oneOfferPerRecipientAndOnlySenderCanBeAccepted() {
        var book = new SwapOfferBook<String>();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), recipient = UUID.randomUUID();
        book.put(first, recipient, "fire", "life", true);
        var offer = book.put(second, recipient, "speed", "life", true);
        assertSame(offer, book.peek(recipient));
        assertTrue(offer.requiresTrader());
        assertNull(book.take(recipient, first, null));
        assertSame(offer, book.take(recipient, second, null));
        assertNull(book.peek(recipient));
        assertNull(book.take(recipient, second, null));
    }

    @Test void leavingInvalidatesBothIncomingAndOutgoingOffers() {
        var book = new SwapOfferBook<String>();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), third = UUID.randomUUID();
        var outgoing = book.put(first, second, "fire", "life", true);
        var incoming = book.put(third, first, "speed", "fire", false);
        book.removePlayer(first);
        assertFalse(book.expire(outgoing));
        assertFalse(book.expire(incoming));
    }
}
