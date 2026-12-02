package me.sshcrack.gemini_live_lib;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentClientContent;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentContextUpdate;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup.GenerationConfig.ThinkingConfig;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentToolResponse;
import me.sshcrack.gemini_live_lib.gson.ClientMessages;
import me.sshcrack.gemini_live_lib.gson.RealtimeInput;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Wire format for Gemini 4 Live setup fields and server messages, without a network connection. */
class GeminiLive4ProtocolTest {
    private static JsonObject setupJson(BidiGenerateContentSetup setup) {
        return JsonParser.parseString(ClientMessages.setup(setup)).getAsJsonObject().getAsJsonObject("setup");
    }

    @Test
    void defaultSetupSendsNoFieldsThatNewerModelsReject() {
        var setup = new BidiGenerateContentSetup(GeminiLiveModels.GEMINI_4_LIVE);
        setup.generationConfig.responseModalities = List.of("AUDIO");
        var json = setupJson(setup);
        assertEquals("models/gemini-4-live", json.get("model").getAsString());
        var generation = json.getAsJsonObject("generationConfig");
        for (String field : List.of("thinkingConfig", "enableAffectiveDialog", "translationConfig")) {
            assertFalse(generation.has(field), field);
        }
        for (String field : List.of("proactivity", "contextWindowCompression", "historyConfig", "enableAffectiveDialog")) {
            assertFalse(json.has(field), field);
        }
    }

    @Test
    void gemini4SetupFieldsUseTheDocumentedWireNames() {
        var setup = new BidiGenerateContentSetup(GeminiLiveModels.resourceName("gemini-4-live"));
        setup.generationConfig.thinkingConfig = new ThinkingConfig(ThinkingConfig.ThinkingLevel.MINIMAL);
        setup.generationConfig.thinkingConfig.includeThoughts = true;
        setup.proactivity = new BidiGenerateContentSetup.Proactivity();
        setup.proactivity.proactiveVideo = true;
        setup.contextWindowCompression = new BidiGenerateContentSetup.ContextWindowCompression();
        var fn = new BidiGenerateContentSetup.Tool.FunctionDeclaration("wave", "Waves");
        fn.behavior = BidiGenerateContentSetup.Tool.FunctionDeclaration.Behavior.BLOCKING;
        var tool = new BidiGenerateContentSetup.Tool();
        tool.functionDeclarations.add(fn);
        setup.tools.add(tool);

        var json = setupJson(setup);
        assertEquals("models/gemini-4-live", json.get("model").getAsString());
        var thinking = json.getAsJsonObject("generationConfig").getAsJsonObject("thinkingConfig");
        assertEquals("MINIMAL", thinking.get("thinkingLevel").getAsString());
        assertTrue(thinking.get("includeThoughts").getAsBoolean());
        assertFalse(thinking.has("thinkingBudget"), "Gemini 4 Live rejects thinkingBudget");
        var proactivity = json.getAsJsonObject("proactivity");
        assertTrue(proactivity.get("proactiveVideo").getAsBoolean());
        assertFalse(proactivity.has("proactiveAudio"), "proactiveAudio:false is an error on Gemini 4 Live");
        assertTrue(json.getAsJsonObject("contextWindowCompression").has("slidingWindow"));
        var declaration = json.getAsJsonArray("tools").get(0).getAsJsonObject()
                .getAsJsonArray("functionDeclarations").get(0).getAsJsonObject();
        assertEquals("BLOCKING", declaration.get("behavior").getAsString());
    }

    @Test
    @SuppressWarnings("deprecation")
    void legacyStartSensitivityIsSentUnderTheApiFieldName() {
        var setup = new BidiGenerateContentSetup("models/test");
        setup.realtimeInputConfig = new BidiGenerateContentSetup.RealtimeInputConfig();
        var detection = new BidiGenerateContentSetup.RealtimeInputConfig.AutomaticActivityDetection();
        detection.startSensitivity = BidiGenerateContentSetup.RealtimeInputConfig.AutomaticActivityDetection.StartSensitivity.START_SENSITIVITY_LOW;
        setup.realtimeInputConfig.automaticActivityDetection = detection;
        var json = setupJson(setup).getAsJsonObject("realtimeInputConfig").getAsJsonObject("automaticActivityDetection");
        assertEquals("START_SENSITIVITY_LOW", json.get("startOfSpeechSensitivity").getAsString());
        assertFalse(json.has("startSensitivity"));
    }

    @Test
    void contextUpdateAndRealtimeVideoSerialize() {
        var update = new BidiGenerateContentContextUpdate();
        update.systemInstruction = new BidiGenerateContentSetup.SystemInstruction();
        update.systemInstruction.parts.add(new BidiGenerateContentSetup.SystemInstruction.Part("Be brief."));
        update.tools = new BidiGenerateContentContextUpdate.ToolsUpdate();
        var json = JsonParser.parseString(ClientMessages.contextUpdate(update)).getAsJsonObject();
        assertEquals(1, json.size());
        var body = json.getAsJsonObject("contextUpdate");
        assertEquals("Be brief.", body.getAsJsonObject("systemInstruction").getAsJsonArray("parts")
                .get(0).getAsJsonObject().get("text").getAsString());
        assertEquals(0, body.getAsJsonObject("tools").getAsJsonArray("tools").size());

        var input = new RealtimeInput();
        input.video = new RealtimeInput.Blob("image/jpeg", new byte[]{1});
        var inputJson = JsonParser.parseString(ClientMessages.input(input)).getAsJsonObject().getAsJsonObject("realtime_input");
        assertEquals("image/jpeg", inputJson.getAsJsonObject("video").get("mime_type").getAsString());
        assertFalse(inputJson.has("audio"));
        assertFalse(inputJson.has("audioStreamEnd"));
    }

    @Test
    void translateClientKeepsLegacyDefaultAndAcceptsGemini4() {
        assertEquals(GeminiLiveModels.GEMINI_3_5_LIVE_TRANSLATE_PREVIEW,
                new TestTranslate("de").getSetup().model);
        var client = new TestTranslate("gemini-4-live-translate", "de");
        var json = setupJson(client.getSetup());
        assertEquals("models/gemini-4-live-translate", json.get("model").getAsString());
        assertEquals("de", json.getAsJsonObject("generationConfig").getAsJsonObject("translationConfig")
                .get("targetLanguageCode").getAsString());
    }

    @Test
    void interactionStatusFollowsTurnCompleteAndIsNotUnknown() {
        var client = readyClient();
        client.onMessage("{\"serverContent\":{\"turnComplete\":true,\"interactionStatus\":\"IN_PROGRESS\"}}");
        client.onMessage("{\"serverContent\":{\"turnComplete\":true,\"interactionStatus\":\"IDLE\"}}");
        assertEquals(List.of("turn", "status:IN_PROGRESS", "turn", "status:IDLE"), client.events);
    }

    @Test
    void newServerMessagesReachTheirCallbacks() {
        var client = readyClient();
        client.onMessage("{\"toolCallCancellation\":{\"ids\":[\"a\",\"b\"]}}");
        client.onMessage("{\"voiceActivity\":{\"type\":\"ACTIVITY_START\"}}");
        client.onMessage("{\"goAway\":{\"timeLeft\":\"10s\"}}");
        client.onMessage("{\"serverContent\":{\"interimInputTranscription\":{\"text\":\"hel\"}}}");
        client.onMessage("{\"serverContent\":{\"groundingMetadata\":{}}}");
        assertEquals(List.of("cancel:[a, b]", "voice:ACTIVITY_START", "goAway:10s", "interim:hel", "unknown"), client.events);
    }

    @Test
    void thoughtPartsAreSeparatedFromGeneratedText() {
        var client = readyClient();
        client.onMessage("{\"serverContent\":{\"modelTurn\":{\"parts\":[{\"text\":\"plan\",\"thought\":true},{\"text\":\"hi\"}]}}}");
        assertEquals(List.of("thought:plan", "text:hi"), client.events);
    }

    @Test
    void resumptionUpdateDoesNotSwallowContentInTheSameMessage() {
        var client = readyClient();
        client.onMessage("{\"sessionResumptionUpdate\":{\"newHandle\":\"h\",\"resumable\":true},"
                + "\"serverContent\":{\"turnComplete\":true}}");
        assertEquals(List.of("resume:h", "turn"), client.events);
    }

    @Test
    void functionResponseCarriesSchedulingInsideResponse() {
        var client = readyClient();
        client.scheduling = BidiGenerateContentToolResponse.Scheduling.WHEN_IDLE;
        client.onMessage("{\"toolCall\":{\"functionCalls\":[{\"id\":\"c1\",\"name\":\"wave\",\"args\":{}}]}}");
        var sent = JsonParser.parseString(client.sent.get(0)).getAsJsonObject().getAsJsonObject("tool_response")
                .getAsJsonArray("functionResponses").get(0).getAsJsonObject();
        assertEquals("c1", sent.get("id").getAsString());
        assertEquals("WHEN_IDLE", sent.getAsJsonObject("response").get("scheduling").getAsString());
        assertEquals("ok", sent.getAsJsonObject("response").get("result").getAsString());
    }

    @Test
    void clientContentImageTurnUsesTheVerifiedWireShape() {
        var message = BidiGenerateContentClientContent.userTurn(
                BidiGenerateContentClientContent.Part.inlineData("image/jpeg", new byte[]{1, 2}),
                BidiGenerateContentClientContent.Part.text("What is this?"));
        var json = JsonParser.parseString(ClientMessages.clientContent(message)).getAsJsonObject();
        assertEquals(1, json.size());
        var body = json.getAsJsonObject("clientContent");
        assertTrue(body.get("turnComplete").getAsBoolean());
        var turn = body.getAsJsonArray("turns").get(0).getAsJsonObject();
        assertEquals("user", turn.get("role").getAsString());
        var image = turn.getAsJsonArray("parts").get(0).getAsJsonObject();
        assertEquals("image/jpeg", image.getAsJsonObject("inlineData").get("mimeType").getAsString());
        assertEquals("AQI=", image.getAsJsonObject("inlineData").get("data").getAsString());
        assertFalse(image.has("text"));
        assertEquals("What is this?", turn.getAsJsonArray("parts").get(1).getAsJsonObject().get("text").getAsString());
    }

    @Test
    void contentSentFromToolResponseHookFollowsTheToolResponse() {
        var client = readyClient();
        client.imageAfterTool = true;
        client.onMessage("{\"toolCall\":{\"functionCalls\":[{\"id\":\"c1\",\"name\":\"look\"}]}}");
        assertEquals(2, client.sent.size());
        assertTrue(client.sent.get(0).contains("\"tool_response\""));
        assertTrue(client.sent.get(1).contains("\"clientContent\""));
        assertEquals(List.of("toolSent:look:ok"), client.events);
    }

    @Test
    void sampleRateFallsBackTo24kHz() {
        assertEquals(24_000, GeminiLiveClient.parseSampleRate("audio/pcm"));
        assertEquals(16_000, GeminiLiveClient.parseSampleRate("audio/pcm;rate=16000"));
        assertEquals(24_000, GeminiLiveClient.parseSampleRate("audio/pcm;rate=24000;channels=1"));
        var client = readyClient();
        client.onMessage("{\"serverContent\":{\"modelTurn\":{\"parts\":[{\"inlineData\":{\"mimeType\":\"audio/pcm\",\"data\":\"AAA=\"}}]}}}");
        assertEquals(List.of("audio:24000"), client.events);
    }

    private static RecordingClient readyClient() {
        var client = new RecordingClient();
        client.onMessage("{\"setupComplete\":{}}");
        return client;
    }

    private static class TestTranslate extends GeminiLiveTranslateClient {
        TestTranslate(String target) { super("unused", target); }
        TestTranslate(String model, String target) { super("unused", model, target, true, null); }
        @Override public void onError(Exception error) { }
        @Override public void addPromptAudio(short[] audio) { }
    }

    private static class RecordingClient extends GeminiLiveClient {
        final List<String> events = new ArrayList<>();
        final List<String> sent = new ArrayList<>();
        BidiGenerateContentToolResponse.Scheduling scheduling;
        boolean imageAfterTool;

        RecordingClient() { super("unused-offline-test-key"); }
        @Override public BidiGenerateContentSetup getSetup() { return new BidiGenerateContentSetup("models/test"); }
        @Override public void send(String text) { sent.add(text); }
        @Override public void onError(Exception error) { }
        @Override public void addPromptAudio(short[] audio) { }
        @Override public void onTurnComplete() { events.add("turn"); }
        @Override public void onInteractionStatus(String status) { events.add("status:" + status); }
        @Override public void onToolCallCancellation(List<String> ids) { events.add("cancel:" + ids); }
        @Override public void onVoiceActivity(JsonObject activity) { events.add("voice:" + activity.get("type").getAsString()); }
        @Override public void onGoAway(@Nullable String timeLeft) { events.add("goAway:" + timeLeft); }
        @Override public void onInterimInputTranscription(String text) { events.add("interim:" + text); }
        @Override public void onUnknownMessage(JsonObject json) { events.add("unknown"); }
        @Override public void onThoughtText(String text) { events.add("thought:" + text); }
        @Override public void onGeneratedText(String text) { events.add("text:" + text); }
        @Override public void onGeneratedAudio(byte[] data, int rate) { events.add("audio:" + rate); }
        @Override public void onSessionResumptionUpdate(String handle, boolean resumable) { events.add("resume:" + handle); }
        @Override public JsonObject onFunctionCall(String name, @Nullable JsonObject args) {
            var out = new JsonObject();
            out.addProperty("result", "ok");
            return out;
        }
        @Override public void onToolResponseSent(String name, JsonObject output) {
            events.add("toolSent:" + name + ":" + output.get("result").getAsString());
            if (imageAfterTool) sendClientContent(BidiGenerateContentClientContent.userTurn(
                    BidiGenerateContentClientContent.Part.inlineData("image/png", new byte[]{0})));
        }
        @Override public BidiGenerateContentToolResponse.Scheduling getFunctionResponseScheduling(String name, JsonObject output) {
            return scheduling;
        }
    }
}
