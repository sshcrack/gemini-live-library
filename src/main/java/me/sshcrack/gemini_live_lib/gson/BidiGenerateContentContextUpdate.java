package me.sshcrack.gemini_live_lib.gson;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Client {@code contextUpdate} message: replaces the system instruction and/or tools mid-session.
 * Only fields that are set are updated. Supported on Gemini 4 Live only (not on Gemini 4 Live Translate).
 *
 * @see ClientMessages#contextUpdate(BidiGenerateContentContextUpdate)
 */
public class BidiGenerateContentContextUpdate {
    @Nullable
    public BidiGenerateContentSetup.SystemInstruction systemInstruction;
    /** Replacement tool list; an empty list removes all tools. */
    @Nullable
    public ToolsUpdate tools;

    public static class ToolsUpdate {
        public List<BidiGenerateContentSetup.Tool> tools = new ArrayList<>();

        public ToolsUpdate() {
        }

        public ToolsUpdate(List<BidiGenerateContentSetup.Tool> tools) {
            this.tools = tools;
        }
    }
}
