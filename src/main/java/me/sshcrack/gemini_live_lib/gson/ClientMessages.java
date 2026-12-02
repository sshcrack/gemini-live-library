package me.sshcrack.gemini_live_lib.gson;


import com.google.gson.Gson;

import javax.annotation.Nullable;

public class ClientMessages {
    @Nullable
    public BidiGenerateContentSetup setup;
    @Nullable
    public RealtimeInput realtime_input;
    @Nullable
    public BidiGenerateContentToolResponse tool_response;
    @Nullable
    public BidiGenerateContentContextUpdate contextUpdate;
    @Nullable
    public BidiGenerateContentClientContent clientContent;

    @SuppressWarnings("deprecation")
    public static String setup(BidiGenerateContentSetup set) {
        var gson = new Gson();
        var e = new ClientMessages();
        var detection = set.realtimeInputConfig == null ? null : set.realtimeInputConfig.automaticActivityDetection;
        if (detection != null && detection.startOfSpeechSensitivity == null)
            detection.startOfSpeechSensitivity = detection.startSensitivity;
        e.setup = set;

        return gson.toJson(e);
    }

    public static String input(RealtimeInput content) {
        var gson = new Gson();
        var e = new ClientMessages();
        e.realtime_input = content;

        return gson.toJson(e);
    }

    public static String response(BidiGenerateContentToolResponse response) {
        var gson = new Gson();
        var e = new ClientMessages();
        e.tool_response = response;

        return gson.toJson(e);
    }

    /**
     * Serializes a mid-session context update (Gemini 4 Live only).
     *
     * @param update the system instruction and/or tools to replace
     * @return the JSON message
     */
    public static String contextUpdate(BidiGenerateContentContextUpdate update) {
        var gson = new Gson();
        var e = new ClientMessages();
        e.contextUpdate = update;

        return gson.toJson(e);
    }

    /**
     * Serializes a {@code clientContent} message, for example a user turn carrying an image.
     *
     * @param content the turns to append
     * @return the JSON message
     */
    public static String clientContent(BidiGenerateContentClientContent content) {
        var gson = new Gson();
        var e = new ClientMessages();
        e.clientContent = content;

        return gson.toJson(e);
    }
}
