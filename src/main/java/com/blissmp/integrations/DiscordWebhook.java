package com.blissmp.integrations;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Native Discord webhook client replacing the webhook/embed addon syntax used by
 * {@code Main system/embed.sk} and {@code Events and Lore/revival.sk}
 * ({@code create a new embed:} / {@code create a new webhook message:}).
 *
 * <p>Requests are sent asynchronously (never on the server main thread), exactly
 * like the original addon's fire-and-forget behaviour.</p>
 */
public final class DiscordWebhook {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private DiscordWebhook() {
    }

    /** One embed field ({@code fields: {_field}, {_field2}}). */
    public record Field(String name, String value, boolean inline) {
    }

    /** A full embed payload mirroring the Skript {@code create a new embed} block. */
    public static final class Embed {
        private String title;
        private String description;
        private Integer color;
        private boolean timestamp;
        private String footer;
        private String thumbnail;
        private String author;
        private final java.util.List<Field> fields = new java.util.ArrayList<>();

        public Embed title(String value) {
            this.title = value;
            return this;
        }

        public Embed description(String value) {
            this.description = value;
            return this;
        }

        /** Accepts {@code "#rrggbb"} like the original scripts. */
        public Embed color(String hex) {
            if (hex != null && hex.startsWith("#") && hex.length() == 7) {
                try {
                    this.color = (int) Long.parseLong(hex.substring(1), 16);
                } catch (NumberFormatException ignored) {
                }
            }
            return this;
        }

        public Embed timestamp(boolean value) {
            this.timestamp = value;
            return this;
        }

        public Embed footer(String value) {
            this.footer = value;
            return this;
        }

        public Embed thumbnail(String value) {
            this.thumbnail = value;
            return this;
        }

        public Embed author(String value) {
            this.author = value;
            return this;
        }

        public Embed fields(Field... values) {
            for (Field field : values) {
                if (field != null && field.name() != null && !field.name().isEmpty()) {
                    fields.add(field);
                }
            }
            return this;
        }

        /** Fluent terminal (chain ender; payload is built on send). */
        public Embed build() {
            return this;
        }

        String toJson() {
            StringBuilder json = new StringBuilder("{");
            boolean first = true;
            first = append(json, first, "title", title);
            first = append(json, first, "description", description);
            if (color != null) {
                comma(json, first);
                json.append("\"color\":").append(color);
                first = false;
            }
            if (timestamp) {
                comma(json, first);
                json.append("\"timestamp\":").append(quote(Instant.now().toString()));
                first = false;
            }
            if (footer != null && !footer.isEmpty()) {
                comma(json, first);
                json.append("\"footer\":{\"text\":").append(quote(footer)).append('}');
                first = false;
            }
            if (thumbnail != null && !thumbnail.isEmpty()) {
                comma(json, first);
                json.append("\"thumbnail\":{\"url\":").append(quote(thumbnail)).append('}');
                first = false;
            }
            if (author != null && !author.isEmpty()) {
                comma(json, first);
                json.append("\"author\":{\"name\":").append(quote(author)).append('}');
                first = false;
            }
            if (!fields.isEmpty()) {
                comma(json, first);
                json.append("\"fields\":[");
                for (int i = 0; i < fields.size(); i++) {
                    Field field = fields.get(i);
                    if (i > 0) {
                        json.append(',');
                    }
                    json.append("{\"name\":").append(quote(field.name()))
                            .append(",\"value\":").append(quote(field.value() == null ? "" : field.value()))
                            .append(",\"inline\":").append(field.inline()).append('}');
                }
                json.append(']');
            }
            json.append('}');
            return json.toString();
        }
    }

    /**
     * Parses and validates an HTTP(S) webhook URL, returning {@code null} for
     * unset, placeholder (e.g. {@code "Your Discord Webhook Url"}), or malformed
     * values so gameplay commands never fail when Discord webhooks are unconfigured.
     */
    public static URI parseWebhookUri(String webhookUrl) {
        if (webhookUrl == null) {
            return null;
        }
        String trimmed = webhookUrl.trim();
        if (trimmed.isEmpty() || trimmed.contains("%{-webhook}%")) {
            return null;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank()) {
                return null;
            }
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                return null;
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Posts a webhook message ({@code create a new webhook message:}).
     *
     * @param content    {@code message:} value (may be {@code null})
     * @param username   {@code username:} value (may be {@code null})
     * @param avatarUrl  {@code avatar:} value (may be {@code null})
     * @param embed      the {@code embed:} value (may be {@code null})
     */
    public static void sendAsync(String webhookUrl, String content, String username,
                                 String avatarUrl, Embed embed) {
        URI uri = parseWebhookUri(webhookUrl);
        if (uri == null) {
            // Unset, placeholder, or invalid webhook URL — skip silently like the original addon.
            return;
        }
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        first = append(json, first, "content", content);
        first = append(json, first, "username", username);
        first = append(json, first, "avatar_url", avatarUrl);
        if (embed != null) {
            comma(json, first);
            json.append("\"embeds\":[").append(embed.toJson()).append(']');
        }
        json.append('}');

        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            json.toString(), StandardCharsets.UTF_8))
                    .build();
            CompletableFuture<HttpResponse<String>> future = CLIENT.sendAsync(request,
                    HttpResponse.BodyHandlers.ofString());
            future.exceptionally(ex -> {
                System.err.println("[BlissMP] Discord webhook failed: " + ex.getMessage());
                return null;
            });
        } catch (Exception ex) {
            System.err.println("[BlissMP] Discord webhook skipped: " + ex.getMessage());
        }
    }

    /** Builds an embed with no fields — convenience for simple payloads. */
    public static Embed embed() {
        return new Embed();
    }

    private static boolean append(StringBuilder json, boolean first,
                                  String key, String value) {
        if (value == null) {
            return first;
        }
        comma(json, first);
        json.append(quote(key)).append(':').append(quote(value));
        return false;
    }

    private static void comma(StringBuilder json, boolean first) {
        if (!first) {
            json.append(',');
        }
    }

    private static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
        return out.toString();
    }

    /** Field list helper for {@code fields: {_field}, {_field2}} with unset locals. */
    public static Field[] fields(Field... fields) {
        return List.of(fields).toArray(new Field[0]);
    }
}
