package me.sshcrack.gemini_live_lib.auth;

import me.sshcrack.gemini_live_lib.gson.BidiGenerateContentSetup;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Options for {@link EphemeralTokens#create(String, EphemeralTokenOptions)}. Defaults: one use, expires 30 minutes
 * after creation, new sessions must start within 1 minute, no setup constraints.
 *
 * <pre>{@code
 * var options = new EphemeralTokenOptions()
 *         .uses(1)
 *         .expireAfter(Duration.ofMinutes(30))
 *         .newSessionExpireAfter(Duration.ofMinutes(1))
 *         .lockSetup(setup); // the model and config the token may be used with
 * }</pre>
 */
public final class EphemeralTokenOptions {
    /** Google rejects expiry times 20 hours or more in the future. */
    public static final Duration MAX_LIFETIME = Duration.ofHours(20);

    private int uses = 1;
    private Duration expireAfter = Duration.ofMinutes(30);
    @Nullable
    private Instant expireTime;
    private Duration newSessionExpireAfter = Duration.ofMinutes(1);
    @Nullable
    private Instant newSessionExpireTime;
    @Nullable
    private BidiGenerateContentSetup lockedSetup;
    private final List<String> fieldMask = new ArrayList<>();
    private String apiVersion = EphemeralTokens.DEFAULT_API_VERSION;
    private Duration requestTimeout = Duration.ofSeconds(20);

    /**
     * @param uses how many Live sessions the token may start; {@code 0} means unlimited. Resuming a session does not
     *             count as a use. Default 1.
     */
    public EphemeralTokenOptions uses(int uses) {
        if (uses < 0) throw new IllegalArgumentException("uses must be >= 0");
        this.uses = uses;
        return this;
    }

    /** Messages are rejected this long after creation (default 30 minutes). Must be less than 20 hours. */
    public EphemeralTokenOptions expireAfter(Duration duration) {
        this.expireAfter = positive(duration, "expireAfter");
        this.expireTime = null;
        return this;
    }

    /** Messages are rejected after this instant. Must be less than 20 hours in the future. */
    public EphemeralTokenOptions expireTime(Instant instant) {
        this.expireTime = Objects.requireNonNull(instant, "expireTime");
        return this;
    }

    /** New sessions are rejected this long after creation (default 1 minute). */
    public EphemeralTokenOptions newSessionExpireAfter(Duration duration) {
        this.newSessionExpireAfter = positive(duration, "newSessionExpireAfter");
        this.newSessionExpireTime = null;
        return this;
    }

    /** New sessions are rejected after this instant. */
    public EphemeralTokenOptions newSessionExpireTime(Instant instant) {
        this.newSessionExpireTime = Objects.requireNonNull(instant, "newSessionExpireTime");
        return this;
    }

    /**
     * Locks the Live setup the token may be used with ({@code bidiGenerateContentSetup}). With no
     * {@link #fieldMask(String...) field mask}, Gemini uses this setup in full and ignores the setup message the
     * client sends; with a field mask, only the listed fields are taken from here.
     *
     * @param setup the setup to lock, including the model; {@code null} removes the constraint
     */
    public EphemeralTokenOptions lockSetup(@Nullable BidiGenerateContentSetup setup) {
        this.lockedSetup = setup;
        return this;
    }

    /**
     * Sets {@code fieldMask}: the fields of the {@link #lockSetup locked setup} that override the client's setup
     * message. The paths are sent as given, joined with commas. Leave empty to lock the whole setup.
     */
    public EphemeralTokenOptions fieldMask(String... paths) {
        fieldMask.clear();
        for (String path : paths) {
            Objects.requireNonNull(path, "fieldMask path");
            if (!path.isBlank()) fieldMask.add(path.strip());
        }
        return this;
    }

    /** API version of the {@code auth_tokens} endpoint (default {@code v1beta}). */
    public EphemeralTokenOptions apiVersion(String apiVersion) {
        Objects.requireNonNull(apiVersion, "apiVersion");
        if (!apiVersion.matches("v[0-9a-z]+")) throw new IllegalArgumentException("invalid API version");
        this.apiVersion = apiVersion;
        return this;
    }

    /** HTTP timeout for the token request (default 20 seconds). */
    public EphemeralTokenOptions requestTimeout(Duration timeout) {
        this.requestTimeout = positive(timeout, "requestTimeout");
        return this;
    }

    public int getUses() {
        return uses;
    }

    public Instant resolveExpireTime(Instant now) {
        return expireTime != null ? expireTime : now.plus(expireAfter);
    }

    public Instant resolveNewSessionExpireTime(Instant now) {
        return newSessionExpireTime != null ? newSessionExpireTime : now.plus(newSessionExpireAfter);
    }

    @Nullable
    public BidiGenerateContentSetup getLockedSetup() {
        return lockedSetup;
    }

    public List<String> getFieldMask() {
        return Collections.unmodifiableList(fieldMask);
    }

    public String getApiVersion() {
        return apiVersion;
    }

    public Duration getRequestTimeout() {
        return requestTimeout;
    }

    private static Duration positive(Duration duration, String name) {
        Objects.requireNonNull(duration, name);
        if (duration.isNegative() || duration.isZero()) throw new IllegalArgumentException(name + " must be positive");
        return duration;
    }
}
