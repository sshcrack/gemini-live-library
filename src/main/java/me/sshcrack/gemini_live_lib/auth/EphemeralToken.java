package me.sshcrack.gemini_live_lib.auth;

import java.time.Instant;
import java.util.Objects;

/**
 * A minted ephemeral token. Hand {@link #getToken()} to the client, which connects with
 * {@link GeminiCredential#ephemeralToken(String)} (or {@link #toCredential()}).
 *
 * <p>{@link #toString()} never includes the token.</p>
 */
public final class EphemeralToken {
    private final String token;
    private final Instant expireTime;
    private final Instant newSessionExpireTime;
    private final int uses;

    public EphemeralToken(String token, Instant expireTime, Instant newSessionExpireTime, int uses) {
        this.token = Objects.requireNonNull(token, "token");
        this.expireTime = Objects.requireNonNull(expireTime, "expireTime");
        this.newSessionExpireTime = Objects.requireNonNull(newSessionExpireTime, "newSessionExpireTime");
        this.uses = uses;
    }

    /** @return the token ({@code auth_tokens/...}). Do not log it. */
    public String getToken() {
        return token;
    }

    /** @return when messages using the token start being rejected */
    public Instant getExpireTime() {
        return expireTime;
    }

    /** @return when new sessions using the token start being rejected */
    public Instant getNewSessionExpireTime() {
        return newSessionExpireTime;
    }

    /** @return the number of sessions the token may start, {@code 0} for unlimited */
    public int getUses() {
        return uses;
    }

    public GeminiCredential toCredential() {
        return GeminiCredential.ephemeralToken(token);
    }

    @Override
    public String toString() {
        return "EphemeralToken[" + SecretRedactor.REDACTED + ", expireTime=" + expireTime
                + ", newSessionExpireTime=" + newSessionExpireTime + ", uses=" + uses + "]";
    }
}
