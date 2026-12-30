package com.blissmp.features;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One pending offer per recipient; identity tokens prevent old timers expiring replacements. */
final class SwapOfferBook<T> {
    record Offer<T>(UUID id, UUID sender, UUID recipient, T senderGem, T recipientGem, boolean requiresTrader) {}
    private final Map<UUID, Offer<T>> pending = new HashMap<>();

    Offer<T> put(UUID sender, UUID recipient, T senderGem, T recipientGem, boolean requiresTrader) {
        Offer<T> offer = new Offer<>(UUID.randomUUID(), sender, recipient, senderGem, recipientGem, requiresTrader);
        pending.put(recipient, offer);
        return offer;
    }

    Offer<T> peek(UUID recipient) { return pending.get(recipient); }

    Offer<T> take(UUID recipient, UUID sender, String token) {
        Offer<T> offer = pending.get(recipient);
        if (offer == null || !offer.sender().equals(sender)
                || (token != null && !offer.id().toString().equals(token))) return null;
        pending.remove(recipient);
        return offer;
    }

    boolean expire(Offer<T> offer) {
        if (pending.get(offer.recipient()) != offer) return false;
        pending.remove(offer.recipient());
        return true;
    }

    void removePlayer(UUID player) {
        pending.values().removeIf(offer -> offer.sender().equals(player) || offer.recipient().equals(player));
    }

    void clear() { pending.clear(); }
}
