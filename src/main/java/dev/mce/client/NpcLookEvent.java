package dev.mce.client;

import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Routine;
import dev.mce.runtime.net.NpcPayloads;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

/** Asks the client layer how a character of the story looks; the editor posts it to try things on them. */
public final class NpcLookEvent extends Event {
    /** @param skin null while the picture is on its way */
    public record Look(String name, ResourceLocation skin, boolean slim, FaceDef face, Figure figure, float grown, Routine.Held held) {}

    /** A body of their own instead of that of a player, and how big it is in blocks. */
    public record Body(NpcPayloads.Geo geo, Optional<String> idle, float wide, float tall) {}

    private final String npc;
    private Look look;
    private String name;
    private Body body;
    private String skin;

    public NpcLookEvent(String npc) {
        this.npc = npc;
    }

    public String npc() {
        return npc;
    }

    public void answer(Look look) {
        this.look = look;
    }

    /** @param body null for one with the body of a player */
    public void answer(String name, Body body) {
        this.name = name;
        this.body = body;
    }

    /** The id of the skin they wear, "" for that of the player who looks or for none. */
    public String skin() {
        return skin == null || skin.startsWith("default") ? "" : skin;
    }

    public void wears(String skin) {
        this.skin = skin;
    }

    /** Null when nobody knows them. */
    public String name() {
        return name;
    }

    /** Whether they have a 3D model of their own instead of a skin. */
    public boolean model() {
        return body != null;
    }

    public Body body() {
        return body;
    }

    /** Null when nobody knows them or they have no body of a player. */
    public Look look() {
        return look;
    }
}
