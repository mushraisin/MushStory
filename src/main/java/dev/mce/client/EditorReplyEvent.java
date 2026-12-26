package dev.mce.client;

import dev.mce.runtime.net.EditorPayloads;
import net.neoforged.bus.api.Event;

/**
 * Posted on the game bus when the server answers the story editor. The editor layer listens;
 * the client layer does not know the editor (ARCHITECTURE §2).
 */
public final class EditorReplyEvent extends Event {
    private final EditorPayloads.Reply reply;

    public EditorReplyEvent(EditorPayloads.Reply reply) {
        this.reply = reply;
    }

    public EditorPayloads.Reply reply() {
        return reply;
    }
}
