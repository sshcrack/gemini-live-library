package me.sshcrack.gemini_live_lib.auth;

import java.util.Objects;

/**
 * The secret a Gemini Live session authenticates with: either a Gemini API key or an ephemeral token minted with
 * {@link EphemeralTokens#create(String, EphemeralTokenOptions)}.
 *
 * <p>{@link #toString()} never includes the secret.</p>
 */
public final class GeminiCredential {
    /** How the secret is presented to the Gemini API. */
    public enum Kind {
        /** A Gemini API key, sent as the {@code x-goog-api-key} header. */
        API_KEY,
        /**
         * An ephemeral token ({@code auth_tokens/...}), sent as {@code Authorization: Token <token>} to the
         * constrained Live endpoint.
         */
        EPHEMERAL_TOKEN
    }

    private final Kind kind;
    private final String secret;

    private GeminiCredential(Kind kind, String secret) {
        this.kind = Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(secret, "secret");
        if (secret.isBlank()) throw new IllegalArgumentException("credential must not be blank");
        this.secret = secret.strip();
    }

    /**
     * @param apiKey a Gemini API key
     * @return a credential that authenticates with the key
     */
    public static GeminiCredential apiKey(String apiKey) {
        return new GeminiCredential(Kind.API_KEY, apiKey);
    }

    /**
     * @param token the token, i.e. {@link EphemeralToken#getToken()} (the {@code name} returned by
     *              {@code auth_tokens.create}, starting with {@code auth_tokens/})
     * @return a credential that authenticates with the ephemeral token
     */
    public static GeminiCredential ephemeralToken(String token) {
        return new GeminiCredential(Kind.EPHEMERAL_TOKEN, token);
    }

    public Kind getKind() {
        return kind;
    }

    public boolean isEphemeralToken() {
        return kind == Kind.EPHEMERAL_TOKEN;
    }

    /**
     * @return the raw secret. Do not log it.
     */
    public String getSecret() {
        return secret;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GeminiCredential other)) return false;
        return kind == other.kind && secret.equals(other.secret);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, secret);
    }

    @Override
    public String toString() {
        return "GeminiCredential[" + kind + ", " + SecretRedactor.REDACTED + "]";
    }
}
