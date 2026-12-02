package me.sshcrack.gemini_live_lib;

/**
 * Live API model resource names, ready to pass to
 * {@link me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup#BidiGenerateContentSetup(String)}.
 * <p>
 * Model availability changes over time; consult the official Gemini Live API model list before relying on a
 * specific id. Any other model id string can still be used directly.
 */
public final class GeminiLiveModels {
    /** Gemini 4 Live (preview). Native audio, adjustable thinking level, proactive audio is always on. */
    public static final String GEMINI_4_LIVE = "models/gemini-4-live";
    /** Gemini 4 Live Translate: real-time speech-to-speech translation. */
    public static final String GEMINI_4_LIVE_TRANSLATE = "models/gemini-4-live-translate";
    /** Gemini 3.8 Live (previous generation; proactive audio always on, no thinking level). */
    public static final String GEMINI_3_8_LIVE = "models/gemini-3.8-live";
    /** Gemini 3.8 Live Extended Thinking (LOW/MEDIUM/HIGH thinking, non-blocking tools only). */
    public static final String GEMINI_3_8_LIVE_EXTENDED_THINKING = "models/gemini-3.8-live-extended-thinking";
    /** Gemini 3.1 Flash Live (preview, legacy). */
    public static final String GEMINI_3_1_FLASH_LIVE_PREVIEW = "models/gemini-3.1-flash-live-preview";
    /** Gemini 3.5 Live Translate (preview); the default model of {@link GeminiLiveTranslateClient}. */
    public static final String GEMINI_3_5_LIVE_TRANSLATE_PREVIEW = "models/gemini-3.5-live-translate-preview";
    /** Gemini 2.5 Flash native audio (deprecated by Google). */
    public static final String GEMINI_2_5_FLASH_NATIVE_AUDIO_PREVIEW = "models/gemini-2.5-flash-native-audio-preview-12-2025";

    private GeminiLiveModels() {
    }

    /**
     * Returns {@code model} as a {@code models/...} resource name, adding the prefix when it is missing.
     *
     * @param model a bare model id such as {@code gemini-4-live} or a resource name
     * @return the resource name
     */
    public static String resourceName(String model) {
        if (model == null || model.isBlank()) throw new IllegalArgumentException("model must not be blank");
        return model.startsWith("models/") ? model : "models/" + model;
    }
}
