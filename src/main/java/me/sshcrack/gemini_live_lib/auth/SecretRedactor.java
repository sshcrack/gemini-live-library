package me.sshcrack.gemini_live_lib.auth;

import org.jetbrains.annotations.Nullable;

import java.util.regex.Pattern;

/**
 * Removes Gemini API keys and ephemeral tokens from text before it is logged or put in an exception message.
 *
 * <p>Covers {@code key=} / {@code access_token=} query parameters, {@code x-goog-api-key} and {@code Authorization}
 * header lines, {@code auth_tokens/...} token names, and strings shaped like Google API keys ({@code AIza...}).</p>
 */
public final class SecretRedactor {
    public static final String REDACTED = "[REDACTED]";

    private static final Pattern QUERY_PARAM = Pattern.compile("(?i)([?&](?:key|access_token)=)[^&\\s#\"'<>]*");
    private static final Pattern HEADER = Pattern.compile("(?im)^([ \\t]*(?:x-goog-api-key|authorization)[ \\t]*:[ \\t]*)[^\\r\\n]*");
    private static final Pattern TOKEN_NAME = Pattern.compile("auth_tokens/[A-Za-z0-9._~+/=-]+");
    private static final Pattern API_KEY = Pattern.compile("AIza[0-9A-Za-z_-]{20,}");

    private SecretRedactor() {
    }

    /**
     * @param text any text, possibly {@code null}
     * @return the text with secrets replaced by {@link #REDACTED}, or {@code null} if {@code text} was {@code null}
     */
    @Nullable
    public static String redact(@Nullable String text) {
        if (text == null || text.isEmpty()) return text;
        String result = QUERY_PARAM.matcher(text).replaceAll("$1" + REDACTED);
        result = HEADER.matcher(result).replaceAll("$1" + REDACTED);
        result = TOKEN_NAME.matcher(result).replaceAll("auth_tokens/" + REDACTED);
        return API_KEY.matcher(result).replaceAll(REDACTED);
    }
}
