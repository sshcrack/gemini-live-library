package me.sshcrack.gemini_live_lib.gson;

import com.google.gson.JsonObject;
import me.sshcrack.gemini_live_lib.gson.properties.Property;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class BidiGenerateContentSetup {
    @NotNull
    public String model;
    @NotNull
    public GenerationConfig generationConfig = new GenerationConfig();

    public BidiGenerateContentSetup(@NotNull String model) {
        this.model = model;
    }


    public static class GenerationConfig {
        @Nullable
        public String candidateCount;
        @Nullable
        public String maxOutputTokens;
        @Nullable
        public String temperature;
        @Nullable
        public String topP;
        @Nullable
        public String topK;
        @Nullable
        public String presencePenalty;
        @Nullable
        public String frequencyPenalty;
        @Nullable
        public List<String> responseModalities;
        @Nullable
        public SpeechConfig speechConfig;
        @Nullable
        public Object mediaResolution;
        @Nullable
        public TranslationConfig translationConfig;
        /**
         * Thinking configuration. Gemini 4 Live and Gemini 3.1 Flash Live use {@link ThinkingConfig#thinkingLevel};
         * Gemini 2.5 models use {@link ThinkingConfig#thinkingBudget}. Leave {@code null} to use the model default.
         */
        @Nullable
        public ThinkingConfig thinkingConfig;
        /**
         * Affective dialog; supported only on Gemini 2.5 Flash Live. Must stay {@code null} for Gemini 3.1, 3.8 and
         * 4 Live, which reject the field.
         */
        @Nullable
        public Boolean enableAffectiveDialog;

        /** {@code generationConfig.thinkingConfig}. Null fields are omitted from the wire format. */
        public static class ThinkingConfig {
            /**
             * Wire value of the thinking level, for example {@code "MINIMAL"}. Kept as a string so newer levels can be
             * sent without a library update; use {@link #ThinkingConfig(ThinkingLevel)} for the known ones.
             */
            @Nullable
            public String thinkingLevel;
            /** Thinking token budget; only for models that use budgets (Gemini 2.5). Rejected by Gemini 4 Live. */
            @Nullable
            public Integer thinkingBudget;
            /** Requests thought summaries, delivered through {@code GeminiLiveClient#onThoughtText(String)}. */
            @Nullable
            public Boolean includeThoughts;

            public ThinkingConfig() {
            }

            public ThinkingConfig(@NotNull ThinkingLevel level) {
                this.thinkingLevel = level.name();
            }

            /** Thinking levels accepted by Gemini 4 Live. Gemini 3.8 Live Extended Thinking does not accept {@link #MINIMAL}. */
            public enum ThinkingLevel {
                /** Lowest latency ("fast mode"); equivalent to omitting the level on Gemini 4 Live. */
                MINIMAL,
                LOW,
                MEDIUM,
                HIGH
            }
        }

        public static class TranslationConfig {
            public String targetLanguageCode;
            @Nullable
            public Boolean echoTargetLanguage;
            @Nullable
            public String sourceLanguageCode;

            public TranslationConfig(String targetLanguageCode) {
                this.targetLanguageCode = targetLanguageCode;
            }
        }

        public static class SpeechConfig {
            @Nullable
            public String language_code;

            @Nullable
            public VoiceConfig voice_config;


            public static class VoiceConfig {
                @Nullable
                public PrebuiltVoiceConfig prebuiltVoiceConfig;
            }

            public static class PrebuiltVoiceConfig {
                /**
                 * Voice name such as {@code Kore}. Gemini 4 Live also accepts the ids of its 2,000+ preset voices
                 * (for example {@code de-de-advisor-1}, listed by {@code GET /v1beta/voices?type=prebuilt}); the
                 * TTS models do not.
                 */
                @Nullable
                public String voice_name;
            }
        }
    }

    public static class SystemInstruction {
        public List<Part> parts = new ArrayList<>();

        public static class Part {
            @NotNull
            public String text;

            public Part(@NotNull String text) {
                this.text = text;
            }
        }
    }

    public SystemInstruction systemInstruction;
    public List<Tool> tools = new ArrayList<>();

    public static class Tool {
        public List<FunctionDeclaration> functionDeclarations = new ArrayList<>();
        public Object googleSearch = null;

        public static Tool googleSearch() {
            var tool = new Tool();
            tool.functionDeclarations = null;
            tool.googleSearch = new Object(); // Placeholder for Google Search tool
            return tool;
        }

        //TODO rest of the fields
        public static class FunctionDeclaration {
            @NotNull
            public String name;
            @NotNull
            public String description;

            public Property parameters;

            /**
             * Whether the model waits for the function response. {@code null} uses the model default, which is
             * {@link Behavior#NON_BLOCKING} on Gemini 4 Live and Gemini 3.8 Live and blocking on older models.
             * Gemini 4 Live only accepts {@link Behavior#BLOCKING} at the default/{@code MINIMAL} thinking level.
             */
            @Nullable
            public Behavior behavior;

            public enum Behavior {
                UNSPECIFIED,
                /** The model waits for the function response before continuing. */
                BLOCKING,
                /** The model keeps talking; the response is merged according to its scheduling. */
                NON_BLOCKING
            }


            public FunctionDeclaration(@NotNull String name, @NotNull String description) {
                this.name = name;
                this.description = description;
            }
        }
    }

    public SessionResumptionConfig sessionResumption;

    public static class SessionResumptionConfig {
        public String handle;

        public SessionResumptionConfig(@NotNull String handle) {
            this.handle = handle;
        }

        public SessionResumptionConfig() {
            this.handle = null;
        }
    }

    public RealtimeInputConfig realtimeInputConfig;

    /**
     * Proactivity settings. On Gemini 4 Live proactive audio is always on and sending
     * {@code proactiveAudio: false} is an error; leave this {@code null} unless enabling proactive video.
     */
    @Nullable
    public Proactivity proactivity;

    public static class Proactivity {
        /** Lets the model decide not to respond to irrelevant input. Configurable on Gemini 2.5 only. */
        @Nullable
        public Boolean proactiveAudio;
        /**
         * Lets the model speak up when the video scene changes (Gemini 4 Live). Requires a turn coverage that
         * includes video, such as the default {@code TURN_INCLUDES_AUDIO_ACTIVITY_AND_ALL_VIDEO}.
         */
        @Nullable
        public Boolean proactiveVideo;
    }

    /** Context window compression, needed for sessions longer than the uncompressed session limit. */
    @Nullable
    public ContextWindowCompression contextWindowCompression;

    public static class ContextWindowCompression {
        @Nullable
        public SlidingWindow slidingWindow = new SlidingWindow();
        /** Context size that triggers compression; the server default is 80% of the context window. */
        @Nullable
        public Long triggerTokens;

        public static class SlidingWindow {
            @Nullable
            public Long targetTokens;
        }
    }

    @Nullable
    public HistoryConfig historyConfig;

    public static class HistoryConfig {
        /** When true, client content sent before realtime input seeds the conversation history. */
        @Nullable
        public Boolean initialHistoryInClientContent;
    }

    public JsonObject inputAudioTranscription;
    public JsonObject outputAudioTranscription;

    public static class RealtimeInputConfig {
        //TODO rest of the fields
        public TurnCoverage turnCoverage;

        public enum TurnCoverage {
            TURN_COVERAGE_UNSPECIFIED,
            TURN_INCLUDES_ONLY_ACTIVITY,
            TURN_INCLUDES_ALL_INPUT,
            /** Default on Gemini 3.1 Flash Live and newer. */
            TURN_INCLUDES_AUDIO_ACTIVITY_AND_ALL_VIDEO
        }

        @Nullable
        public ActivityHandling activityHandling;

        public enum ActivityHandling {
            ACTIVITY_HANDLING_UNSPECIFIED,
            START_OF_ACTIVITY_INTERRUPTS,
            NO_INTERRUPTION
        }

        public AutomaticActivityDetection automaticActivityDetection;
        public static class AutomaticActivityDetection {
            public boolean disabled;

            public enum StartSensitivity {
                START_SENSITIVITY_UNSPECIFIED,
                START_SENSITIVITY_HIGH,
                START_SENSITIVITY_LOW
            }

            /**
             * Not part of the wire format: the API field is {@code startOfSpeechSensitivity}. Values set here are
             * copied to {@link #startOfSpeechSensitivity} when the setup is serialized.
             *
             * @deprecated use {@link #startOfSpeechSensitivity}
             */
            @Deprecated
            public transient StartSensitivity startSensitivity;
            @Nullable
            public StartSensitivity startOfSpeechSensitivity;
            public Integer prefixPaddingMs;
            public enum EndSensitivity {
                END_SENSITIVITY_UNSPECIFIED,
                END_SENSITIVITY_HIGH,
                END_SENSITIVITY_LOW
            }
            @Nullable
            public EndSensitivity endOfSpeechSensitivity;

            public Integer silenceDurationMs;
        }
    }
}
