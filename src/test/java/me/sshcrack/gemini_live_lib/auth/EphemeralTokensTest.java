package me.sshcrack.gemini_live_lib.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup;
import me.sshcrack.gemini_live_lib.misc.UnexpectedResponseException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EphemeralTokensTest {
    // Built at runtime so the source holds no key-shaped literal; the redactor must still treat it as a Google API key.
    private static final String FAKE_KEY = String.join("", "AI", "za", "_test_fixture_not_a_real_key");
    private static final String FAKE_TOKEN = "auth_tokens/abc123DEF456ghi789";
    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    @Test
    void requestUsesHeaderAuthAndV1betaEndpoint() {
        var request = EphemeralTokens.buildRequest(FAKE_KEY, new EphemeralTokenOptions(), NOW);
        assertEquals("POST", request.method());
        assertEquals("https://generativelanguage.googleapis.com/v1beta/auth_tokens", request.uri().toString());
        assertEquals(FAKE_KEY, request.headers().firstValue("x-goog-api-key").orElseThrow());
        assertFalse(request.uri().toString().contains(FAKE_KEY));
        assertEquals("application/json", request.headers().firstValue("Content-Type").orElseThrow());
    }

    @Test
    void apiVersionIsConfigurable() {
        var request = EphemeralTokens.buildRequest(FAKE_KEY, new EphemeralTokenOptions().apiVersion("v1alpha"), NOW);
        assertEquals("https://generativelanguage.googleapis.com/v1alpha/auth_tokens", request.uri().toString());
        assertThrows(IllegalArgumentException.class, () -> new EphemeralTokenOptions().apiVersion("../x"));
    }

    @Test
    void defaultBodyHasOneUseAndDefaultExpiries() {
        JsonObject body = parse(EphemeralTokens.requestBody(new EphemeralTokenOptions(), NOW));
        assertEquals(1, body.get("uses").getAsInt());
        assertEquals("2026-12-06T10:30:00Z", body.get("expireTime").getAsString());
        assertEquals("2026-12-06T10:01:00Z", body.get("newSessionExpireTime").getAsString());
        assertFalse(body.has("bidiGenerateContentSetup"));
        assertFalse(body.has("fieldMask"));
    }

    @Test
    void lockedSetupIsSerializedLikeTheSetupMessage() {
        var setup = new BidiGenerateContentSetup("models/gemini-4-live");
        setup.generationConfig.responseModalities = List.of("AUDIO");
        setup.generationConfig.temperature = "0.7";
        var options = new EphemeralTokenOptions()
                .uses(2)
                .expireAfter(Duration.ofMinutes(10))
                .newSessionExpireAfter(Duration.ofSeconds(30))
                .lockSetup(setup)
                .fieldMask("generationConfig.temperature", " model ");
        JsonObject body = parse(EphemeralTokens.requestBody(options, NOW));
        assertEquals(2, body.get("uses").getAsInt());
        assertEquals("2026-12-06T10:10:00Z", body.get("expireTime").getAsString());
        assertEquals("2026-12-06T10:00:30Z", body.get("newSessionExpireTime").getAsString());
        JsonObject locked = body.getAsJsonObject("bidiGenerateContentSetup");
        assertEquals("models/gemini-4-live", locked.get("model").getAsString());
        assertEquals("AUDIO", locked.getAsJsonObject("generationConfig").getAsJsonArray("responseModalities").get(0).getAsString());
        assertEquals("generationConfig.temperature,model", body.get("fieldMask").getAsString());
    }

    @Test
    void absoluteExpiryTimesAreUsed() {
        var options = new EphemeralTokenOptions()
                .expireTime(Instant.parse("2026-12-06T12:00:00Z"))
                .newSessionExpireTime(Instant.parse("2026-12-06T10:05:00Z"))
                .uses(0);
        JsonObject body = parse(EphemeralTokens.requestBody(options, NOW));
        assertEquals("2026-12-06T12:00:00Z", body.get("expireTime").getAsString());
        assertEquals("2026-12-06T10:05:00Z", body.get("newSessionExpireTime").getAsString());
        assertEquals(0, body.get("uses").getAsInt());
    }

    @Test
    void invalidOptionsAreRejectedBeforeSending() {
        assertThrows(IllegalArgumentException.class, () -> new EphemeralTokenOptions().uses(-1));
        assertThrows(IllegalArgumentException.class, () -> new EphemeralTokenOptions().expireAfter(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> EphemeralTokens.requestBody(
                new EphemeralTokenOptions().expireAfter(Duration.ofHours(20)), NOW));
        assertThrows(IllegalArgumentException.class, () -> EphemeralTokens.requestBody(
                new EphemeralTokenOptions().expireAfter(Duration.ofMinutes(1)).newSessionExpireAfter(Duration.ofMinutes(5)), NOW));
        assertThrows(IllegalArgumentException.class, () -> EphemeralTokens.requestBody(
                new EphemeralTokenOptions().fieldMask("model"), NOW));
        assertThrows(IllegalArgumentException.class, () -> EphemeralTokens.buildRequest(" ", new EphemeralTokenOptions(), NOW));
    }

    @Test
    void parsesTokenAndFallsBackToRequestedExpiry() throws Exception {
        var token = EphemeralTokens.parseResponse(200, "{\"name\":\"" + FAKE_TOKEN + "\"}", new EphemeralTokenOptions(), NOW);
        assertEquals(FAKE_TOKEN, token.getToken());
        assertEquals(Instant.parse("2026-12-06T10:30:00Z"), token.getExpireTime());
        assertEquals(Instant.parse("2026-12-06T10:01:00Z"), token.getNewSessionExpireTime());
        assertEquals(1, token.getUses());
        assertEquals(GeminiCredential.ephemeralToken(FAKE_TOKEN), token.toCredential());
        assertFalse(token.toString().contains("abc123"));
    }

    @Test
    void prefersEchoedExpiry() throws Exception {
        var token = EphemeralTokens.parseResponse(200,
                "{\"name\":\"" + FAKE_TOKEN + "\",\"expireTime\":\"2026-12-06T11:00:00Z\",\"uses\":3}",
                new EphemeralTokenOptions(), NOW);
        assertEquals(Instant.parse("2026-12-06T11:00:00Z"), token.getExpireTime());
        assertEquals(3, token.getUses());
    }

    @Test
    void errorResponsesCarryStatusAndAreRedacted() {
        var error = assertThrows(UnexpectedResponseException.class, () -> EphemeralTokens.parseResponse(400,
                "{\"error\":{\"message\":\"bad key " + FAKE_KEY + "\"}}", new EphemeralTokenOptions(), NOW));
        assertEquals(400, error.getStatusCode());
        assertFalse(error.getMessage().contains(FAKE_KEY));
        assertFalse(error.getResponseBody().contains(FAKE_KEY));
        assertThrows(UnexpectedResponseException.class, () -> EphemeralTokens.parseResponse(200, "{}", new EphemeralTokenOptions(), NOW));
        assertThrows(UnexpectedResponseException.class, () -> EphemeralTokens.parseResponse(200, "not json", new EphemeralTokenOptions(), NOW));
    }

    @Test
    void credentialToStringHidesSecret() {
        assertFalse(GeminiCredential.apiKey(FAKE_KEY).toString().contains("fixture"));
        assertFalse(GeminiCredential.ephemeralToken(FAKE_TOKEN).toString().contains("abc123"));
        assertThrows(IllegalArgumentException.class, () -> GeminiCredential.apiKey(""));
        assertThrows(NullPointerException.class, () -> GeminiCredential.ephemeralToken(null));
    }

    @Test
    void redactorScrubsQueryParamsHeadersTokensAndKeys() {
        String handshake = "GET /ws/x?key=" + FAKE_KEY + "&alt=json HTTP/1.1\r\n"
                + "Host: generativelanguage.googleapis.com\r\n"
                + "x-goog-api-key: secret-one\r\n"
                + "Authorization: Token " + FAKE_TOKEN + "\r\n"
                + "Upgrade: websocket\r\n\r\n";
        String redacted = SecretRedactor.redact(handshake);
        assertFalse(redacted.contains(FAKE_KEY), redacted);
        assertFalse(redacted.contains("secret-one"), redacted);
        assertFalse(redacted.contains("abc123"), redacted);
        assertTrue(redacted.contains("&alt=json"), redacted);
        assertTrue(redacted.contains("Host: generativelanguage.googleapis.com\r\n"), redacted);
        assertTrue(redacted.contains("Upgrade: websocket\r\n"), redacted);

        assertEquals("wss://h/p?access_token=[REDACTED]", SecretRedactor.redact("wss://h/p?access_token=" + FAKE_TOKEN));
        assertEquals("token auth_tokens/[REDACTED] expired", SecretRedactor.redact("token " + FAKE_TOKEN + " expired"));
        assertEquals("key [REDACTED].", SecretRedactor.redact("key " + FAKE_KEY + "."));
        assertNull(SecretRedactor.redact(null));
        assertEquals("nothing secret", SecretRedactor.redact("nothing secret"));
    }

    private static JsonObject parse(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
