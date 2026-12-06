package me.sshcrack.gemini_live_lib;

import me.sshcrack.gemini_live_lib.auth.GeminiCredential;
import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup;
import org.jetbrains.annotations.Nullable;

public abstract class GeminiLiveTranslateClient extends GeminiLiveClient {
    /** Model used by the constructors that do not take a model. */
    public static final String DEFAULT_MODEL = GeminiLiveModels.GEMINI_3_5_LIVE_TRANSLATE_PREVIEW;

    private final String targetLanguageCode;
    @Nullable
    private final String sourceLanguageCode;
    private final boolean echoTargetLanguage;
    private final String model;

    public GeminiLiveTranslateClient(String apiKey, String targetLanguageCode) {
        this(apiKey, targetLanguageCode, true, null);
    }

    public GeminiLiveTranslateClient(String apiKey, String targetLanguageCode, boolean echoTargetLanguage) {
        this(apiKey, targetLanguageCode, echoTargetLanguage, null);
    }

    public GeminiLiveTranslateClient(String apiKey, String targetLanguageCode, boolean echoTargetLanguage, @Nullable String sourceLanguageCode) {
        this(apiKey, DEFAULT_MODEL, targetLanguageCode, echoTargetLanguage, sourceLanguageCode);
    }

    /**
     * Creates a translate client for a specific model, for example {@link GeminiLiveModels#GEMINI_4_LIVE_TRANSLATE}.
     *
     * @param apiKey             Gemini API key
     * @param model              model id, with or without the {@code models/} prefix
     * @param targetLanguageCode BCP-47 target language code
     * @param echoTargetLanguage whether speech already in the target language is repeated
     * @param sourceLanguageCode optional source language code, or {@code null} to auto-detect
     */
    public GeminiLiveTranslateClient(String apiKey, String model, String targetLanguageCode, boolean echoTargetLanguage, @Nullable String sourceLanguageCode) {
        this(GeminiCredential.apiKey(apiKey), model, targetLanguageCode, echoTargetLanguage, sourceLanguageCode);
    }

    /**
     * Creates a translate client for {@link #DEFAULT_MODEL} that authenticates with an API key or an ephemeral token.
     *
     * @param credential         {@link GeminiCredential#apiKey(String)} or {@link GeminiCredential#ephemeralToken(String)}
     * @param targetLanguageCode BCP-47 target language code
     */
    public GeminiLiveTranslateClient(GeminiCredential credential, String targetLanguageCode) {
        this(credential, DEFAULT_MODEL, targetLanguageCode, true, null);
    }

    /**
     * Creates a translate client that authenticates with an API key or an ephemeral token.
     *
     * @param credential         {@link GeminiCredential#apiKey(String)} or {@link GeminiCredential#ephemeralToken(String)}
     * @param model              model id, with or without the {@code models/} prefix
     * @param targetLanguageCode BCP-47 target language code
     * @param echoTargetLanguage whether speech already in the target language is repeated
     * @param sourceLanguageCode optional source language code, or {@code null} to auto-detect
     */
    public GeminiLiveTranslateClient(GeminiCredential credential, String model, String targetLanguageCode, boolean echoTargetLanguage, @Nullable String sourceLanguageCode) {
        super(credential);
        this.model = GeminiLiveModels.resourceName(model);
        this.targetLanguageCode = targetLanguageCode;
        this.echoTargetLanguage = echoTargetLanguage;
        this.sourceLanguageCode = sourceLanguageCode;
    }

    /**
     * @return the {@code models/...} resource name sent in the setup message
     */
    public String getModel() {
        return model;
    }

    @Override
    public BidiGenerateContentSetup getSetup() {
        var config = new BidiGenerateContentSetup.GenerationConfig.TranslationConfig(targetLanguageCode);
        config.echoTargetLanguage = echoTargetLanguage;
        config.sourceLanguageCode = sourceLanguageCode;

        var genConfig = new BidiGenerateContentSetup.GenerationConfig();
        genConfig.responseModalities = new java.util.ArrayList<>();
        genConfig.responseModalities.add("AUDIO");
        genConfig.translationConfig = config;

        var setup = new BidiGenerateContentSetup(model);
        setup.generationConfig = genConfig;

        return setup;
    }

    @Override
    public void onGeneratedText(String text) {
        onTranslatedText(text);
    }

    @Override
    public void onGeneratedAudio(byte[] audio, int sampleRate) {
        onTranslatedAudio(audio, sampleRate);
    }

    public void onTranslatedText(String text) {
    }

    public void onTranslatedAudio(byte[] audio, int sampleRate) {
    }
}
