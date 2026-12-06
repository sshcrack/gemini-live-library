package me.sshcrack.gemini_live_lib;

import com.google.gson.JsonParser;
import me.sshcrack.gemini_live_lib.auth.EphemeralToken;
import me.sshcrack.gemini_live_lib.auth.EphemeralTokenOptions;
import me.sshcrack.gemini_live_lib.auth.EphemeralTokens;
import me.sshcrack.gemini_live_lib.auth.GeminiCredential;
import me.sshcrack.gemini_live_lib.auth.SecretRedactor;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup;
import me.sshcrack.gemini_live_lib.gson.ClientMessages;
import me.sshcrack.gemini_live_lib.gson.RealtimeInput;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in live smoke test: mints an ephemeral token with the real API key, then opens a Live session with only the
 * token, sends synthetic audio and waits for a spoken reply. Enable with {@code GEMINI_LIVE_TEST_CONFIG} (a JSON
 * config with {@code geminiApiKey}), {@code GEMINI_LIVE_TEST_KEY_FILE} or {@code GEMINI_API_KEY}. Never prints the
 * key or the token.
 */
class EphemeralTokenLiveTest {
    private static final String MODEL = System.getenv().getOrDefault("GEMINI_LIVE_TEST_MODEL", "gemini-3.1-flash-live-preview");

    @Test
    void mintedTokenOpensConstrainedLiveSession() throws Exception {
        String key = readKey();
        assumeTrue(key != null && !key.isBlank(), "Set GEMINI_LIVE_TEST_CONFIG, GEMINI_LIVE_TEST_KEY_FILE or GEMINI_API_KEY to enable live testing");

        var locked = setup();
        EphemeralToken token = EphemeralTokens.create(key, new EphemeralTokenOptions()
                .uses(1)
                .expireAfter(Duration.ofMinutes(5))
                .newSessionExpireAfter(Duration.ofMinutes(1))
                .lockSetup(locked));
        assertTrue(token.getToken().startsWith("auth_tokens/"), "unexpected token format");
        assertFalse(token.toString().contains(token.getToken()));

        var result = runSession(token.toCredential(), true);
        assertTrue(result.setup, () -> "Setup with ephemeral token failed: " + result.failure);
        assertTrue(result.turnComplete && result.audioBytes > 0, () -> "No audio turn with ephemeral token: " + result.failure);
        System.out.println("GEMINI_EPHEMERAL_TEST_SUCCESS:mint,setup,audio,turnComplete; model=" + MODEL + "; sessions=1");
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        String key = readKey();
        assumeTrue(key != null && !key.isBlank(), "Set GEMINI_LIVE_TEST_CONFIG, GEMINI_LIVE_TEST_KEY_FILE or GEMINI_API_KEY to enable live testing");
        var result = runSession(GeminiCredential.ephemeralToken("auth_tokens/definitely-not-a-valid-token"), false);
        assertFalse(result.setup, "A bogus token must not complete setup");
        System.out.println("GEMINI_EPHEMERAL_TEST_SUCCESS:invalidTokenRejected; " + result.failure);
    }

    @Test
    void apiKeyHeaderCompletesSetup() throws Exception {
        String key = readKey();
        assumeTrue(key != null && !key.isBlank(), "Set GEMINI_LIVE_TEST_CONFIG, GEMINI_LIVE_TEST_KEY_FILE or GEMINI_API_KEY to enable live testing");
        var result = runSession(GeminiCredential.apiKey(key), false);
        assertTrue(result.setup, () -> "Setup with x-goog-api-key header failed: " + result.failure);
        System.out.println("GEMINI_EPHEMERAL_TEST_SUCCESS:apiKeyHeaderSetup; model=" + MODEL);
    }

    private static BidiGenerateContentSetup setup() {
        var setup = new BidiGenerateContentSetup(GeminiLiveModels.resourceName(MODEL));
        setup.generationConfig.responseModalities = List.of("AUDIO");
        setup.systemInstruction = new BidiGenerateContentSetup.SystemInstruction();
        setup.systemInstruction.parts.add(new BidiGenerateContentSetup.SystemInstruction.Part(
                "This is a connection test. Whatever you hear, answer with only the word hello."));
        return setup;
    }

    private record Result(boolean setup, boolean turnComplete, int audioBytes, String failure) { }

    private static Result runSession(GeminiCredential credential, boolean audioTurn) throws Exception {
        CountDownLatch setupLatch = new CountDownLatch(1);
        CountDownLatch turn = new CountDownLatch(1);
        AtomicInteger audioBytes = new AtomicInteger();
        AtomicReference<String> failure = new AtomicReference<>("");
        var client = new GeminiLiveClient(credential) {
            @Override public BidiGenerateContentSetup getSetup() { return EphemeralTokenLiveTest.setup(); }
            @Override public void onSetupComplete() { setupLatch.countDown(); }
            @Override public void onGeneratedAudio(byte[] data, int sampleRate) { audioBytes.addAndGet(data.length); }
            @Override public void onTurnComplete() { turn.countDown(); }
            @Override public void addPromptAudio(short[] audio) { }
            @Override public void onError(Exception error) {
                failure.compareAndSet("", error.getClass().getSimpleName());
                setupLatch.countDown();
                turn.countDown();
            }
            @Override public void onClose(int code, String reason, boolean remote) {
                failure.compareAndSet("", "closed " + code + ": " + SecretRedactor.redact(reason));
                setupLatch.countDown();
                turn.countDown();
                super.onClose(code, reason, remote);
            }
        };
        client.setDaemon(true);
        try {
            client.connect();
            boolean setup = setupLatch.await(20, TimeUnit.SECONDS) && client.isSetupComplete();
            boolean done = false;
            if (setup && audioTurn) {
                // One second of a synthetic 440 Hz tone at 16 kHz, then end-of-stream so the turn is processed.
                var input = new RealtimeInput();
                input.audio = new RealtimeInput.Blob("audio/pcm;rate=16000", tone());
                client.send(ClientMessages.input(input));
                var end = new RealtimeInput();
                end.audioStreamEnd = true;
                client.send(ClientMessages.input(end));
                var text = new RealtimeInput();
                text.text = "Say hello.";
                client.send(ClientMessages.input(text));
                done = turn.await(30, TimeUnit.SECONDS) && failure.get().isEmpty();
            }
            return new Result(setup, done, audioBytes.get(), failure.get());
        } finally {
            if (client.getSocket() != null) client.getSocket().close();
            client.closeConnection(1000, "ephemeral token test finished");
            client.close();
        }
    }

    private static byte[] tone() {
        int samples = 16_000;
        var buffer = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < samples; i++) {
            buffer.putShort((short) (Math.sin(2 * Math.PI * 440 * i / 16_000.0) * 3000));
        }
        return buffer.array();
    }

    private static String readKey() throws Exception {
        String configPath = System.getenv("GEMINI_LIVE_TEST_CONFIG");
        String keyPath = System.getenv("GEMINI_LIVE_TEST_KEY_FILE");
        String key = System.getenv("GEMINI_API_KEY");
        if (keyPath != null) key = Files.readString(Path.of(keyPath)).strip();
        if (configPath != null) {
            try (var reader = Files.newBufferedReader(Path.of(configPath))) {
                key = JsonParser.parseReader(reader).getAsJsonObject().get("geminiApiKey").getAsString();
            }
        }
        return key;
    }
}
