# Gemini Live Library
This library contains an implementation of a websocket client and utility functions for communicating with the Gemini Live API.

## Installation

```kotlin
repositories {
    maven("https://maven.sshcrack.me/releases")
}

dependencies {
    // <version>-<minecraft>-<loader>: 26.3-neoforge, 1.21.1-neoforge or 1.20.1-forge
    implementation("me.sshcrack:gemini_live_lib:2.6.0-1.21.1-neoforge")
}
```

## Authentication

`GeminiLiveClient` and `GeminiLiveTranslateClient` take either a plain API key (`String`) or a `GeminiCredential`:

- `GeminiCredential.apiKey(key)` connects to `…v1beta.GenerativeService.BidiGenerateContent` and sends the key in the
  `x-goog-api-key` handshake header.
- `GeminiCredential.ephemeralToken(token)` connects to `…v1beta.GenerativeService.BidiGenerateContentConstrained` and
  sends `Authorization: Token <token>`.

Neither secret is put in the WebSocket URL, and the library's trace logging scrubs keys and tokens
(`SecretRedactor`). `GeminiFlash` and `GeminiTTS` also send the key as a header.

### Ephemeral tokens

To let clients open Live sessions without the real API key, a server mints a short-lived token with
`EphemeralTokens` (`POST /v1beta/auth_tokens`) and hands only the token to the client:

```java
// Server: holds the API key
var setup = new BidiGenerateContentSetup(GeminiLiveModels.resourceName("gemini-3.1-flash-live-preview"));
setup.generationConfig.responseModalities = List.of("AUDIO");

EphemeralToken token = EphemeralTokens.create(apiKey, new EphemeralTokenOptions()
        .uses(1)                                    // sessions the token may start (0 = unlimited)
        .expireAfter(Duration.ofMinutes(30))        // messages rejected after this (< 20 h)
        .newSessionExpireAfter(Duration.ofMinutes(1)) // sessions must start before this
        .lockSetup(setup));                         // model and config the token is locked to
sendToClient(token.getToken(), token.getExpireTime());

// Client: only has the token
var client = new MyLiveClient(GeminiCredential.ephemeralToken(tokenFromServer)); // extends GeminiLiveClient
client.connect();
```

With `lockSetup` and no `fieldMask`, Gemini uses the locked setup and ignores the setup message the client sends;
`fieldMask("generationConfig.temperature", ...)` locks only the listed fields. The client should still send the same
model in `getSetup()`. `EphemeralTokens.create` blocks and throws `UnexpectedResponseException` (with the HTTP status)
on errors. See Google's [ephemeral token guide](https://ai.google.dev/gemini-api/docs/ephemeral-tokens).
