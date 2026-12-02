package me.sshcrack.gemini_live_lib.gson;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Client {@code clientContent} message: appends conversation turns, for example an image the model should look at.
 * <p>
 * On Gemini 4 Live a user turn with an {@code inlineData} image and {@code turnComplete: true} is accepted
 * mid-session and answered. When the image belongs to a function call, send it after the tool response
 * (see {@code GeminiLiveClient#onToolResponseSent}); sending it before makes the model ignore or misread it.
 * Use realtime input for streamed audio, video and text.
 *
 * @see ClientMessages#clientContent(BidiGenerateContentClientContent)
 */
public class BidiGenerateContentClientContent {
    public List<Content> turns = new ArrayList<>();
    /** Whether the server should start generating after these turns. */
    @Nullable
    public Boolean turnComplete;

    public BidiGenerateContentClientContent() {
    }

    public BidiGenerateContentClientContent(List<Content> turns, @Nullable Boolean turnComplete) {
        this.turns = turns;
        this.turnComplete = turnComplete;
    }

    /**
     * A single complete user turn.
     *
     * @param parts the turn's parts
     * @return a message with one {@code user} turn and {@code turnComplete: true}
     */
    public static BidiGenerateContentClientContent userTurn(Part... parts) {
        return new BidiGenerateContentClientContent(new ArrayList<>(List.of(Content.user(parts))), true);
    }

    public static class Content {
        /** {@code user} or {@code model}. */
        @Nullable
        public String role;
        public List<Part> parts = new ArrayList<>();

        public Content() {
        }

        public Content(@Nullable String role, List<Part> parts) {
            this.role = role;
            this.parts = parts;
        }

        public static Content user(Part... parts) {
            return new Content("user", new ArrayList<>(List.of(parts)));
        }

        public static Content model(Part... parts) {
            return new Content("model", new ArrayList<>(List.of(parts)));
        }
    }

    /** A content part; set exactly one of {@link #text} or {@link #inlineData}. */
    public static class Part {
        @Nullable
        public String text;
        @Nullable
        public InlineData inlineData;

        public static Part text(@NotNull String text) {
            var part = new Part();
            part.text = text;
            return part;
        }

        /**
         * @param mimeType for example {@code image/jpeg} or {@code image/png}
         * @param data     raw bytes, base64-encoded for the wire
         * @return an inline-data part
         */
        public static Part inlineData(@NotNull String mimeType, byte[] data) {
            var part = new Part();
            part.inlineData = new InlineData(mimeType, data);
            return part;
        }
    }

    public static class InlineData {
        public String mimeType;
        /** Base64-encoded bytes. */
        public String data;

        public InlineData(String mimeType, byte[] data) {
            this.mimeType = mimeType;
            this.data = Base64.getEncoder().encodeToString(data);
        }
    }
}
