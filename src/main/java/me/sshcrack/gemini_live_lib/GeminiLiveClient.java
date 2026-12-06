package me.sshcrack.gemini_live_lib;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.sshcrack.gemini_live_lib.auth.GeminiCredential;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentClientContent;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentContextUpdate;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentToolResponse;
import me.sshcrack.gemini_live_lib.gson.ClientMessages;
import me.sshcrack.gemini_live_lib.websocket.client.WebSocketClient;
import me.sshcrack.gemini_live_lib.websocket.drafts.Draft_6455;
import me.sshcrack.gemini_live_lib.websocket.handshake.ServerHandshake;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

public abstract class GeminiLiveClient extends WebSocketClient {
    protected final long batchTimeout; // 100ms batch window
    protected final int maxBatchSize; // Maximum number of audio packets in a batch

    private volatile Timer batchTimer;
    private volatile TimerTask currentBatchTask;


    private volatile boolean setupComplete = false;
    private final int startupTimeoutMillis;
    private final Object startupLock = new Object();
    private Timer startupTimer;
    private boolean startupCancelled;

    static final String LIVE_BASE_URL = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.";
    static final String LIVE_API_VERSION = "v1beta";

    private final GeminiCredential credential;

    /**
     * Live endpoint for a credential: {@code BidiGenerateContent} for API keys, {@code BidiGenerateContentConstrained}
     * for ephemeral tokens. The secret is never part of the URI; see {@link #liveHeaders(GeminiCredential)}.
     */
    static URI liveUri(GeminiCredential credential) {
        Objects.requireNonNull(credential, "credential");
        String method = credential.isEphemeralToken() ? "BidiGenerateContentConstrained" : "BidiGenerateContent";
        return URI.create(LIVE_BASE_URL + LIVE_API_VERSION + ".GenerativeService." + method);
    }

    /** Handshake headers carrying the secret: {@code x-goog-api-key} or {@code Authorization: Token ...}. */
    static Map<String, String> liveHeaders(GeminiCredential credential) {
        Objects.requireNonNull(credential, "credential");
        return credential.isEphemeralToken()
                ? Map.of("Authorization", "Token " + credential.getSecret())
                : Map.of("x-goog-api-key", credential.getSecret());
    }

    /** Connects with a Gemini API key. Same as {@code GeminiLiveClient(GeminiCredential.apiKey(apiKey))}. */
    public GeminiLiveClient(String apiKey) {
        this(apiKey, 15_000);
    }

    /**
     * Connects with an API key or an ephemeral token minted by
     * {@link me.sshcrack.gemini_live_lib.auth.EphemeralTokens#create}.
     */
    public GeminiLiveClient(GeminiCredential credential) {
        this(credential, 15_000);
    }

    /** Deadline covers TCP, TLS, WebSocket upgrade and the Gemini setup acknowledgement. */
    protected GeminiLiveClient(String apiKey, int startupTimeoutMillis) {
        this(GeminiCredential.apiKey(apiKey), startupTimeoutMillis);
    }

    /** Deadline covers TCP, TLS, WebSocket upgrade and the Gemini setup acknowledgement. */
    protected GeminiLiveClient(GeminiCredential credential, int startupTimeoutMillis) {
        super(liveUri(credential), new Draft_6455(), liveHeaders(credential), startupTimeoutMillis);
        if (startupTimeoutMillis <= 0) throw new IllegalArgumentException("startup timeout must be positive");
        this.startupTimeoutMillis = startupTimeoutMillis;
        this.credential = credential;

        this.batchTimeout = 100;
        this.maxBatchSize = 5;
    }

    @Override
    public void connect() {
        synchronized (startupLock) {
            cancelStartupTimer();
            setupComplete = false;
            startupCancelled = false;
            var connection = getConnection();
            startupTimer = new Timer("gemini-live-startup", true);
            startupTimer.schedule(new TimerTask() {
                @Override public void run() {
                    synchronized (startupLock) {
                        if (startupCancelled || setupComplete || getConnection() != connection) return;
                        startupCancelled = true;
                    }
                    // Closing the physical socket interrupts a blocked TLS/HTTP read as well.
                    try {
                        var socket = getSocket();
                        if (getConnection() == connection && socket != null) socket.close();
                    } catch (java.io.IOException ignored) { }
                    connection.closeConnection(1006, "Gemini startup deadline exceeded");
                }
            }, startupTimeoutMillis);
            try {
                super.connect();
            } catch (RuntimeException error) {
                cancelStartupTimer();
                throw error;
            }
        }
    }

    private void cancelStartupTimer() {
        startupCancelled = true;
        if (startupTimer != null) {
            startupTimer.cancel();
            startupTimer = null;
        }
    }


    /** @return the credential this client authenticates with */
    public GeminiCredential getCredential() {
        return credential;
    }

    public boolean isSetupComplete() {
        return setupComplete;
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        synchronized (startupLock) {
            setupComplete = false;
            cancelStartupTimer();
        }
        if (reason != null && reason.contains("You exceeded your current quota, please")) {
            onQuotaExceeded();
        }
    }

    public void onQuotaExceeded() {
    }

    public abstract BidiGenerateContentSetup getSetup();

    @Override
    public void onOpen(ServerHandshake data) {
        setupComplete = false;
        try {
            send(ClientMessages.setup(getSetup()));
        } catch (RuntimeException error) {
            // A half-configured open socket cannot carry a conversation. Do not leave it
            // alive merely because application setup construction failed.
            try { closeConnection(1007, "Failed to construct or send Gemini setup"); }
            finally { onError(error); }
        }
    }

    public void onSetupComplete() {
    }

    @Override
    public void onMessage(ByteBuffer bytes) {
        String newContent = StandardCharsets.UTF_8.decode(bytes.asReadOnlyBuffer()).toString();
        onMessage(newContent);
    }

    @Override
    public void onMessage(String message) {
        var p = JsonParser.parseString(message);
        if (!p.isJsonObject())
            return;
        var outer = p.getAsJsonObject();
        if (outer.has("setupComplete")) {
            synchronized (startupLock) {
                if (startupCancelled || setupComplete) return;
                setupComplete = true;
                cancelStartupTimer();
            }
            onSetupComplete();
            return;
        }


        if (!setupComplete)
            return;

        if (outer.has("usageMetadata") && outer.get("usageMetadata").isJsonObject()) {
            onUsageMetadata(outer.getAsJsonObject("usageMetadata"));
        }

        if (outer.has("voiceActivity") && outer.get("voiceActivity").isJsonObject()) {
            onVoiceActivity(outer.getAsJsonObject("voiceActivity"));
        }

        if (outer.has("goAway") && outer.get("goAway").isJsonObject()) {
            var goAway = outer.getAsJsonObject("goAway");
            onGoAway(stringOrNull(goAway, "timeLeft"));
        }

        if (outer.has("toolCallCancellation") && outer.get("toolCallCancellation").isJsonObject()) {
            var cancellation = outer.getAsJsonObject("toolCallCancellation");
            var ids = new ArrayList<String>();
            if (cancellation.has("ids") && cancellation.get("ids").isJsonArray()) {
                for (JsonElement id : cancellation.getAsJsonArray("ids")) {
                    if (id.isJsonPrimitive()) ids.add(id.getAsString());
                }
            }
            onToolCallCancellation(Collections.unmodifiableList(ids));
        }

        if (outer.has("toolCall") && outer.get("toolCall").isJsonObject()) {
            var obj = outer.getAsJsonObject("toolCall");
            if (obj.has("functionCalls") && obj.get("functionCalls").isJsonArray()) {
                handleFunctionCalls(obj.getAsJsonArray("functionCalls"));
            }
        }

        if (outer.has("sessionResumptionUpdate") && outer.get("sessionResumptionUpdate").isJsonObject()) {
            var obj = outer.getAsJsonObject("sessionResumptionUpdate");
            if (obj.has("newHandle") && obj.get("newHandle").isJsonPrimitive() && obj.has("resumable")) {
                onSessionResumptionUpdate(obj.get("newHandle").getAsString(), obj.get("resumable").getAsBoolean());
            }
        }

        if (outer.has("serverContent") && outer.get("serverContent").isJsonObject()) {
            handleServerContent(outer, outer.getAsJsonObject("serverContent"));
        }
    }

    private void handleFunctionCalls(JsonArray functionCalls) {
        for (JsonElement fnCall : functionCalls) {
            if (!fnCall.isJsonObject())
                continue;

            var objFnCall = fnCall.getAsJsonObject();
            if (!objFnCall.has("name") || !objFnCall.get("name").isJsonPrimitive())
                continue;

            var name = objFnCall.get("name").getAsString();
            JsonObject args = null;
            if (objFnCall.has("args") && objFnCall.get("args").isJsonObject()) {
                args = objFnCall.getAsJsonObject("args");
            }

            var output = onFunctionCall(name, args);
            if (output == null) {
                System.err.println("Function call " + name + " returned null output, using empty object instead.");
                output = new JsonObject();
                output.addProperty("error", "Function call returned null output");
            }

            var scheduling = getFunctionResponseScheduling(name, output);
            if (scheduling != null && !output.has("scheduling")) {
                scheduling.applyTo(output);
            }

            var id = objFnCall.has("id") && objFnCall.get("id").isJsonPrimitive() ? objFnCall.get("id").getAsString() : "";
            var res = new BidiGenerateContentToolResponse();
            res.functionResponses.add(new BidiGenerateContentToolResponse.FunctionResponse(
                    id,
                    name,
                    output
            ));

            send(ClientMessages.response(res));
            onToolResponseSent(name, output);
        }
    }

    private void handleServerContent(JsonObject outer, JsonObject obj) {
        boolean known = false;
        if (obj.has("outputTranscription") && obj.get("outputTranscription").isJsonObject()) {
            known = true;
            var text = stringOrNull(obj.getAsJsonObject("outputTranscription"), "text");
            if (text != null) onOutputTranscription(text);
        }

        if (obj.has("inputTranscription") && obj.get("inputTranscription").isJsonObject()) {
            known = true;
            var text = stringOrNull(obj.getAsJsonObject("inputTranscription"), "text");
            if (text != null) onInputTranscription(text);
        }

        if (obj.has("interimInputTranscription") && obj.get("interimInputTranscription").isJsonObject()) {
            known = true;
            var text = stringOrNull(obj.getAsJsonObject("interimInputTranscription"), "text");
            if (text != null) onInterimInputTranscription(text);
        }

        if (obj.has("modelTurn") && obj.get("modelTurn").isJsonObject()) {
            known = true;
            var modelTurn = obj.getAsJsonObject("modelTurn");
            if (modelTurn.has("parts") && modelTurn.get("parts").isJsonArray()) {
                for (var part : modelTurn.getAsJsonArray("parts")) {
                    if (part.isJsonObject()) handlePart(part.getAsJsonObject());
                }
            }
        }

        known |= obj.has("interrupted") || obj.has("generationComplete") || obj.has("turnComplete");
        if (isTrue(obj, "interrupted")) onInterrupted();
        if (isTrue(obj, "generationComplete")) onGenerationComplete();
        if (isTrue(obj, "turnComplete")) onTurnComplete();
        // Sent with turnComplete; on thinking models IDLE (not turnComplete) marks the end of the interaction.
        var interactionStatus = stringOrNull(obj, "interactionStatus");
        if (interactionStatus != null) {
            known = true;
            onInteractionStatus(interactionStatus);
        }
        if (!known) {
            onUnknownMessage(outer);
        }
    }

    private void handlePart(JsonObject pObj) {
        boolean thought = isTrue(pObj, "thought");
        if (pObj.has("text") && pObj.get("text").isJsonPrimitive()) {
            var text = pObj.get("text").getAsString();
            if (thought) onThoughtText(text);
            else onGeneratedText(text);
        }

        if (thought || !pObj.has("inlineData") || !pObj.get("inlineData").isJsonObject())
            return;

        var inlineData = pObj.getAsJsonObject("inlineData");
        if (!inlineData.has("data") || !inlineData.get("data").isJsonPrimitive())
            return;

        var mimeType = stringOrNull(inlineData, "mimeType");
        if (mimeType == null || !mimeType.contains("audio/pcm")) {
            System.err.println("Invalid mime type: " + mimeType);
            return;
        }

        var data = Base64.getDecoder().decode(inlineData.get("data").getAsString());
        onGeneratedAudio(data, parseSampleRate(mimeType));
    }

    /** Output audio is 24 kHz unless the mime type says otherwise. */
    static int parseSampleRate(String mimeType) {
        int index = mimeType.indexOf("rate=");
        if (index < 0) return 24_000;
        var rest = mimeType.substring(index + "rate=".length());
        int end = 0;
        while (end < rest.length() && Character.isDigit(rest.charAt(end))) end++;
        try {
            return end == 0 ? 24_000 : Integer.parseInt(rest.substring(0, end));
        } catch (NumberFormatException e) {
            return 24_000;
        }
    }

    @Nullable
    private static String stringOrNull(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : null;
    }

    private static boolean isTrue(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsBoolean();
    }

    /**
     * Scheduling attached to the response of a {@code NON_BLOCKING} function call; written as
     * {@code response.scheduling} unless {@code output} already contains that key.
     *
     * @param name   the called function
     * @param output the value returned by {@link #onFunctionCall(String, JsonObject)}
     * @return the scheduling, or {@code null} (the default) to send none
     */
    @Nullable
    public BidiGenerateContentToolResponse.Scheduling getFunctionResponseScheduling(String name, JsonObject output) {
        return null;
    }

    /**
     * Called on the receiving thread right after the tool response for a function call was sent. Content that must
     * follow the result, such as an image for the model to look at, can be sent from here with
     * {@link #sendClientContent(BidiGenerateContentClientContent)}.
     *
     * @param name   the called function
     * @param output the response object that was sent (including any {@code scheduling})
     */
    public void onToolResponseSent(String name, JsonObject output) {
    }

    /**
     * Sends a {@code clientContent} message, for example
     * {@code sendClientContent(BidiGenerateContentClientContent.userTurn(Part.inlineData("image/jpeg", jpeg)))}.
     *
     * @param content the turns to append
     */
    public void sendClientContent(BidiGenerateContentClientContent content) {
        send(ClientMessages.clientContent(content));
    }

    /**
     * Sends a mid-session system-instruction and/or tool update (Gemini 4 Live only).
     *
     * @param update the fields to replace
     */
    public void sendContextUpdate(BidiGenerateContentContextUpdate update) {
        send(ClientMessages.contextUpdate(update));
    }

    /**
     * Called with {@code serverContent.interactionStatus}, for example {@code IN_PROGRESS} or {@code IDLE}.
     * With Gemini 4 Live thinking levels above {@code MINIMAL}, {@code turnComplete} only ends an utterance;
     * {@code IDLE} marks the end of the interaction. Called after {@link #onTurnComplete()} for the same message.
     *
     * @param status the raw status value
     */
    public void onInteractionStatus(String status) {
    }

    /**
     * Called when the server cancels pending function calls, for example after an interruption.
     *
     * @param ids the ids of the cancelled calls
     */
    public void onToolCallCancellation(List<String> ids) {
    }

    /**
     * Called with the server's voice activity signal ({@code type} is {@code ACTIVITY_START} or
     * {@code ACTIVITY_END}).
     *
     * @param voiceActivity the raw {@code voiceActivity} object
     */
    public void onVoiceActivity(JsonObject voiceActivity) {
    }

    /**
     * Called before the server closes the connection; reconnect with a session resumption handle.
     *
     * @param timeLeft remaining time as a protobuf Duration string such as {@code "10s"}, or {@code null}
     */
    public void onGoAway(@Nullable String timeLeft) {
    }

    /**
     * Called with a preliminary input transcription that a later {@link #onInputTranscription(String)} may revise.
     *
     * @param transcription the interim text
     */
    public void onInterimInputTranscription(String transcription) {
    }

    /**
     * Called with thought-summary text (parts marked {@code thought: true}), requested with
     * {@code thinkingConfig.includeThoughts}. Such parts are not passed to {@link #onGeneratedText(String)}.
     *
     * @param text the thought summary
     */
    public void onThoughtText(String text) {
    }

    public JsonObject onFunctionCall(String name, @Nullable JsonObject args) {
        return null;
    }

    public void onUnknownMessage(JsonObject json) {

    }

    public void onGeneratedAudio(byte[] audio, int sampleRate) {
        // Default implementation does nothing
    }

    public void onGeneratedText(String text) {
        // Default implementation does nothing
    }

    public void onUsageMetadata(JsonObject obj) {
    }

    public void onSessionResumptionUpdate(String newHandle, boolean resumable) {

    }

    public void onGenerationComplete() {

    }

    public void onInterrupted() {

    }

    public void onTurnComplete() {

    }

    public void onInputTranscription(String transcription) {
    }

    public void onOutputTranscription(String transcription) {
    }

    public abstract void addPromptAudio(short[] audio);

    @Override
    public void close() {
        synchronized (startupLock) {
            setupComplete = false;
            cancelStartupTimer();
        }
        // Clean up timer resources
        if (batchTimer != null) {
            batchTimer.cancel();
            batchTimer = null;
        }
        if (currentBatchTask != null) {
            currentBatchTask.cancel();
            currentBatchTask = null;
        }

        super.close();
    }
}
