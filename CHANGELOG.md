# Changelog

## [2.6.0] - 2026-12-06

### Added

- Ephemeral tokens: `EphemeralTokens.create(apiKey, EphemeralTokenOptions)` mints a token through `POST /v1beta/auth_tokens` (key sent as `x-goog-api-key`). Options cover `uses`, `expireTime`/`expireAfter`, `newSessionExpireTime`/`newSessionExpireAfter`, a locked `bidiGenerateContentSetup` (`lockSetup`) and `fieldMask`. Returns an `EphemeralToken` with the token and its expiry times.
- `GeminiCredential` (`apiKey(...)` / `ephemeralToken(...)`) and new `GeminiLiveClient(GeminiCredential)` and `GeminiLiveTranslateClient(GeminiCredential, ...)` constructors. Ephemeral tokens connect to `BidiGenerateContentConstrained` with `Authorization: Token <token>`.
- `SecretRedactor` for scrubbing API keys and tokens from text.

### Changed

- The Live WebSocket, `GeminiFlash` and `GeminiTTS` send the API key in the `x-goog-api-key` header instead of a `?key=` query parameter, so it no longer appears in URLs, `getURI()` or exception messages.
- WebSocket trace logging of handshake bytes redacts API keys and tokens.

The existing `String apiKey` constructors and method signatures are unchanged; this release is additive relative to 2.5.0.

## [2.5.0] - 2026-12-02

### Added

- Gemini 4 Live support: `GeminiLiveModels` constants for `gemini-4-live`, `gemini-4-live-translate`, `gemini-3.8-live` and `gemini-3.8-live-extended-thinking` alongside the existing ids.
- `GenerationConfig.thinkingConfig` (`thinkingLevel` MINIMAL/LOW/MEDIUM/HIGH, `includeThoughts`, `thinkingBudget` for Gemini 2.5), `GenerationConfig.enableAffectiveDialog`, and setup-level `proactivity` (`proactiveAudio`, `proactiveVideo`), `contextWindowCompression` and `historyConfig`.
- Function declaration `behavior` (BLOCKING/NON_BLOCKING) and function-response `scheduling` (INTERRUPT/WHEN_IDLE/SILENT) via `GeminiLiveClient#getFunctionResponseScheduling`.
- `clientContent` client message (`BidiGenerateContentClientContent`, `ClientMessages.clientContent`, `GeminiLiveClient#sendClientContent`) for turns with text or `inlineData` parts, such as images.
- `GeminiLiveClient#onToolResponseSent`, called right after a tool response is sent, so follow-up content such as an image can be sent after the result.
- Mid-session `contextUpdate` client message (`ClientMessages.contextUpdate`, `GeminiLiveClient#sendContextUpdate`).
- Callbacks for `serverContent.interactionStatus`, `toolCallCancellation`, `voiceActivity`, `goAway`, `interimInputTranscription` and thought-summary parts (`onThoughtText`).
- `RealtimeInput.video` and `RealtimeInput.audioStreamEnd`; `TURN_INCLUDES_AUDIO_ACTIVITY_AND_ALL_VIDEO` turn coverage; `realtimeInputConfig.activityHandling`; `endOfSpeechSensitivity`.
- `GeminiLiveTranslateClient` constructor that takes a model id. The existing constructors still use `gemini-3.5-live-translate-preview`.

### Fixed

- `automaticActivityDetection.startSensitivity` was sent under a field name the API does not define. It is now sent as `startOfSpeechSensitivity`; the old Java field is deprecated.
- A server message carrying `sessionResumptionUpdate`, or a `toolCall` without `functionCalls`, no longer drops the rest of that message.
- Audio parts whose mime type has no `rate=` default to 24 kHz instead of throwing.
- Thought-summary parts are no longer delivered as generated text.

All new fields are null by default and omitted from the JSON, so setups for older models are unchanged. This release is additive relative to 2.4.1.

## [2.4.0] - 2026-09-07

### Added

- Opt-in structured-output configuration for `GeminiFlash` GenerateContent requests while preserving the existing text-only overloads.
- `GeminiLiveTranslateClient` and Live translation generation configuration.
- HTTP status and raw provider-response access on `UnexpectedResponseException` for non-2xx Gemini TTS responses.

### Fixed

- Tolerate Live function calls that omit an `id` instead of failing while constructing the function response.
- Surface non-2xx Gemini TTS responses as `UnexpectedResponseException` before attempting to parse them as streamed audio.

This release is additive relative to 2.3.4: existing public constructors and method signatures remain available, so these changes do not require a 3.x breaking-version bump.
