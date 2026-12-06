package me.sshcrack.gemini_live_lib.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import me.sshcrack.gemini_live_lib.gson.ClientMessages;
import me.sshcrack.gemini_live_lib.misc.UnexpectedResponseException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/**
 * Mints Gemini ephemeral tokens ({@code POST /v1beta/auth_tokens}) on a server that holds the real API key, so
 * clients can open Live sessions without receiving the key.
 *
 * <pre>{@code
 * // server
 * var setup = new BidiGenerateContentSetup("models/gemini-3.1-flash-live-preview");
 * setup.generationConfig.responseModalities = List.of("AUDIO");
 * EphemeralToken token = EphemeralTokens.create(apiKey, new EphemeralTokenOptions().lockSetup(setup));
 * // send token.getToken() to the client; on the client:
 * new MyLiveClient(GeminiCredential.ephemeralToken(tokenString)).connect();
 * }</pre>
 *
 * Tokens only work with the constrained Live endpoint, which {@link me.sshcrack.gemini_live_lib.GeminiLiveClient}
 * selects automatically for {@link GeminiCredential#ephemeralToken(String)}.
 */
public final class EphemeralTokens {
    public static final String DEFAULT_API_VERSION = "v1beta";
    static final String BASE_URL = "https://generativelanguage.googleapis.com/";

    private static volatile HttpClient sharedClient;

    private EphemeralTokens() {
    }

    /**
     * Mints a token with the default options (one use, 30 minute lifetime, 1 minute to start a session, no setup
     * constraints). Prefer {@link #create(String, EphemeralTokenOptions)} with {@link EphemeralTokenOptions#lockSetup}.
     */
    public static EphemeralToken create(String apiKey) throws IOException, InterruptedException, UnexpectedResponseException {
        return create(apiKey, new EphemeralTokenOptions());
    }

    /**
     * Mints a token. Blocks for the HTTP request.
     *
     * @param apiKey  the real Gemini API key; sent in the {@code x-goog-api-key} header, never in the URL
     * @param options uses, expiry and setup constraints
     * @throws UnexpectedResponseException if Gemini answers with a non-2xx status or without a token
     */
    public static EphemeralToken create(String apiKey, EphemeralTokenOptions options) throws IOException, InterruptedException, UnexpectedResponseException {
        return create(httpClient(), apiKey, options);
    }

    /** Same as {@link #create(String, EphemeralTokenOptions)} with a caller-supplied {@link HttpClient}. */
    public static EphemeralToken create(HttpClient httpClient, String apiKey, EphemeralTokenOptions options) throws IOException, InterruptedException, UnexpectedResponseException {
        Objects.requireNonNull(httpClient, "httpClient");
        Instant now = Instant.now();
        HttpRequest request = buildRequest(apiKey, options, now);
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // HttpClient messages do not contain headers, but keep the guarantee explicit.
            throw new IOException(SecretRedactor.redact("Ephemeral token request failed: " + e.getMessage()), e);
        }
        return parseResponse(response.statusCode(), response.body(), options, now);
    }

    static HttpRequest buildRequest(String apiKey, EphemeralTokenOptions options, Instant now) {
        Objects.requireNonNull(apiKey, "apiKey");
        Objects.requireNonNull(options, "options");
        if (apiKey.isBlank()) throw new IllegalArgumentException("apiKey must not be blank");
        return HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + options.getApiVersion() + "/auth_tokens"))
                .timeout(options.getRequestTimeout())
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey.strip())
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(options, now), StandardCharsets.UTF_8))
                .build();
    }

    /** The JSON body of the {@code auth_tokens.create} request. */
    static String requestBody(EphemeralTokenOptions options, Instant now) {
        Instant expire = options.resolveExpireTime(now);
        Instant newSession = options.resolveNewSessionExpireTime(now);
        if (!expire.isAfter(now)) throw new IllegalArgumentException("expireTime must be in the future");
        if (!newSession.isAfter(now)) throw new IllegalArgumentException("newSessionExpireTime must be in the future");
        if (!expire.isBefore(now.plus(EphemeralTokenOptions.MAX_LIFETIME)))
            throw new IllegalArgumentException("expireTime must be less than 20 hours in the future");
        if (newSession.isAfter(expire))
            throw new IllegalArgumentException("newSessionExpireTime must not be after expireTime");

        JsonObject body = new JsonObject();
        body.addProperty("uses", options.getUses());
        body.addProperty("expireTime", expire.toString());
        body.addProperty("newSessionExpireTime", newSession.toString());
        if (options.getLockedSetup() != null) {
            // Same serialization as the setup message the client sends.
            JsonObject message = JsonParser.parseString(ClientMessages.setup(options.getLockedSetup())).getAsJsonObject();
            body.add("bidiGenerateContentSetup", message.getAsJsonObject("setup"));
        }
        if (!options.getFieldMask().isEmpty()) {
            if (options.getLockedSetup() == null)
                throw new IllegalArgumentException("fieldMask requires lockSetup");
            body.addProperty("fieldMask", String.join(",", options.getFieldMask()));
        }
        return body.toString();
    }

    static EphemeralToken parseResponse(int status, String body, EphemeralTokenOptions options, Instant now) throws UnexpectedResponseException {
        String safeBody = SecretRedactor.redact(body);
        if (status < 200 || status >= 300) {
            throw new UnexpectedResponseException("Ephemeral token request failed with HTTP " + status + ": " + safeBody, status, safeBody);
        }
        JsonObject json;
        try {
            json = JsonParser.parseString(body == null ? "" : body).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new UnexpectedResponseException("Ephemeral token response is not a JSON object", status, safeBody);
        }
        if (!json.has("name") || !json.get("name").isJsonPrimitive() || json.get("name").getAsString().isBlank()) {
            throw new UnexpectedResponseException("Ephemeral token response has no name: " + safeBody, status, safeBody);
        }
        // The API currently returns only the name; prefer any echoed values over the requested ones.
        Instant expire = instantOr(json, "expireTime", options.resolveExpireTime(now));
        Instant newSession = instantOr(json, "newSessionExpireTime", options.resolveNewSessionExpireTime(now));
        int uses = json.has("uses") && json.get("uses").isJsonPrimitive() ? json.get("uses").getAsInt() : options.getUses();
        return new EphemeralToken(json.get("name").getAsString(), expire, newSession, uses);
    }

    private static Instant instantOr(JsonObject json, String key, Instant fallback) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive()) return fallback;
        try {
            return Instant.parse(json.get(key).getAsString());
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    private static HttpClient httpClient() {
        HttpClient client = sharedClient;
        if (client == null) {
            synchronized (EphemeralTokens.class) {
                client = sharedClient;
                if (client == null) {
                    client = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(10)).build();
                    sharedClient = client;
                }
            }
        }
        return client;
    }
}
