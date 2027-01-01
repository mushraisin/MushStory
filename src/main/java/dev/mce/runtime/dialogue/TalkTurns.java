package dev.mce.runtime.dialogue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Several talks of one player: one waits for somebody far away, others go on, and all of them outlast a logout (D258). */
public final class TalkTurns {
    private final DialogueService of;

    TalkTurns(DialogueService of) {
        this.of = of;
    }

    /** The talks a player is in, the one that goes on last, and those that wait for their turn (D258). */
    public com.google.gson.JsonObject open(UUID player, boolean watches) {
        var o = new com.google.gson.JsonObject();
        var talks = new com.google.gson.JsonArray();
        List<DialogueRunner> all = new ArrayList<>(of.aside.getOrDefault(player, List.of()));
        if (of.sessions.containsKey(player)) all.add(of.sessions.get(player));
        for (DialogueRunner r : all) {
            boolean waits = r.state() == DialogueRunner.State.AWAIT_SCENE;
            if (r.node().isEmpty() || watches && !waits && !r.definition().settings().alive()) continue; // a part of the scene
            if (waits) o.addProperty("waits", true);
            var t = new com.google.gson.JsonObject();
            t.addProperty("id", r.id().toString());
            t.addProperty("node", r.node().get().id());
            if (r.host() instanceof PlayerHost h && h.living.voice) t.addProperty("voice", true);
            talks.add(t);
        }
        o.add("talks", talks);
        var next = new com.google.gson.JsonArray();
        of.queued.getOrDefault(player, new ArrayDeque<>()).forEach(id -> next.add(id.toString()));
        o.add("next", next);
        return o;
    }

    /** A talk that was broken off when the player left; one that still waits here goes on by itself. */
    public void goOn(ServerPlayer p, ResourceLocation id, String node, boolean voice) {
        List<DialogueRunner> all = new ArrayList<>(of.aside.getOrDefault(p.getUUID(), List.of()));
        if (of.sessions.containsKey(p.getUUID())) all.add(of.sessions.get(p.getUUID()));
        // its scene is gone, so it would wait for good
        if (all.stream().anyMatch(r -> r.id().equals(id) && r.state() != DialogueRunner.State.AWAIT_SCENE)) return;
        of.start(p, id, node, true);
        if (voice) voice(p.getUUID());
    }

    /** Whoever speaks now is heard from a device. */
    public void voice(UUID player) {
        DialogueRunner r = of.sessions.get(player);
        if (r != null && r.host() instanceof PlayerHost h) h.living.voice = true;
    }

    /** The one who has to speak is far away; others may speak meanwhile (D258). */
    static boolean waitsFar(ServerPlayer p, DialogueRunner r) {
        return r.held() && r.host() instanceof PlayerHost h && h.living.waiting(p);
    }

    /** Somebody else has the word while the one of this talk is far away. */
    void next(ServerPlayer p, DialogueRunner now) {
        UUID who = p.getUUID();
        if (!waitsFar(p, now)) return;
        ArrayDeque<ResourceLocation> q = of.queued.get(who);
        if (q != null && !q.isEmpty()) {
            ResourceLocation next = q.poll();
            if (q.isEmpty()) of.queued.remove(who);
            of.start(p, next);
            return;
        }
        List<DialogueRunner> all = of.aside.getOrDefault(who, List.of());
        for (int i = all.size() - 1; i >= 0; i--) {
            DialogueRunner r = all.get(i);
            if (waitsFar(p, r)) continue;
            all.remove(i);
            all.add(now);
            DialogueService.waits(now, true);
            of.sessions.put(who, r);
            DialogueService.waits(r, false);
            r.goOn();
            of.afterChange(who, r);
            return;
        }
    }
}
