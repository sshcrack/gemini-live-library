package me.sshcrack.gemini_live_lib;

import me.sshcrack.gemini_live_lib.auth.GeminiCredential;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeminiLiveCredentialTest {
    private static final String FAKE_KEY = "AIzaFAKEfakeFAKEfakeFAKEfakeFAKEfake123";
    private static final String FAKE_TOKEN = "auth_tokens/abc123DEF456ghi789";

    @Test
    void apiKeyUsesPlainEndpointAndHeader() {
        var credential = GeminiCredential.apiKey(FAKE_KEY);
        assertEquals("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent",
                GeminiLiveClient.liveUri(credential).toString());
        var headers = GeminiLiveClient.liveHeaders(credential);
        assertEquals(1, headers.size());
        assertEquals(FAKE_KEY, headers.get("x-goog-api-key"));
    }

    @Test
    void ephemeralTokenUsesConstrainedEndpointAndTokenAuthorization() {
        var credential = GeminiCredential.ephemeralToken(FAKE_TOKEN);
        assertEquals("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained",
                GeminiLiveClient.liveUri(credential).toString());
        var headers = GeminiLiveClient.liveHeaders(credential);
        assertEquals(1, headers.size());
        assertEquals("Token " + FAKE_TOKEN, headers.get("Authorization"));
    }

    @Test
    void legacyStringConstructorKeepsTheKeyOutOfTheUri() {
        var client = new Client(FAKE_KEY);
        assertFalse(client.getURI().toString().contains(FAKE_KEY));
        assertNull(client.getURI().getQuery());
        assertEquals(GeminiCredential.apiKey(FAKE_KEY), client.getCredential());
    }

    @Test
    void credentialConstructorSelectsEndpoint() {
        var client = new Client(GeminiCredential.ephemeralToken(FAKE_TOKEN));
        assertTrue(client.getURI().getPath().endsWith("BidiGenerateContentConstrained"));
        assertNull(client.getURI().getQuery());
        assertTrue(client.getCredential().isEphemeralToken());
    }

    @Test
    void translateClientAcceptsCredential() {
        var client = new GeminiLiveTranslateClient(GeminiCredential.ephemeralToken(FAKE_TOKEN), "de") {
            @Override public void addPromptAudio(short[] audio) { }
            @Override public void onError(Exception ex) { }
        };
        assertTrue(client.getURI().getPath().endsWith("BidiGenerateContentConstrained"));
        assertEquals(GeminiLiveModels.resourceName(GeminiLiveTranslateClient.DEFAULT_MODEL), client.getModel());
    }

    private static final class Client extends GeminiLiveClient {
        Client(String apiKey) { super(apiKey); }
        Client(GeminiCredential credential) { super(credential); }
        @Override public BidiGenerateContentSetup getSetup() { return new BidiGenerateContentSetup("models/test"); }
        @Override public void addPromptAudio(short[] audio) { }
        @Override public void onError(Exception ex) { }
    }
}
