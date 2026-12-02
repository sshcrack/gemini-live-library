package me.sshcrack.gemini_live_lib.gson;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class BidiGenerateContentToolResponse {
    public final List<FunctionResponse> functionResponses = new ArrayList<>();

    public record FunctionResponse(String id, String name, JsonObject response) {
    }

    /**
     * How the model handles a {@code NON_BLOCKING} function response. Sent as {@code response.scheduling}.
     * Not supported at Gemini 4 Live thinking levels above {@code MINIMAL}.
     */
    public enum Scheduling {
        /** Interrupt what the model is saying and respond to the result immediately. */
        INTERRUPT,
        /** Respond to the result once the model is idle. */
        WHEN_IDLE,
        /** Add the result to the context without responding to it. */
        SILENT;

        /**
         * Adds this value as the {@code scheduling} key of a function response object.
         *
         * @param response the function response object
         * @return {@code response}, for chaining
         */
        public JsonObject applyTo(JsonObject response) {
            response.addProperty("scheduling", name());
            return response;
        }
    }
}
