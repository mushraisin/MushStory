package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Sleuth;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Asking somebody who may lie (D85). A lie that was believed comes again in the next round; over when all are caught or
 * nobody wants to talk any more.
 */
final class InquiryRun extends OwnRun<Sleuth.Inquiry> {
    private enum Now {
        SAYS,
        /** What they answer to the last thing the player said. */
        REPLY,
        WON,
        LOST
    }

    private NpcEntity npc;
    private final Set<Integer> settled = new HashSet<>();
    private int at, patience, left;
    private Now now;
    private String verdict;
    private Optional<String> reply = Optional.empty();

    InquiryRun(Sleuth.Inquiry what) {
        super(what);
        patience = what.patience();
        now = what.intro().isPresent() ? Now.REPLY : Now.SAYS;
        verdict = what.intro().isPresent() ? "intro" : "";
        reply = what.intro();
        at = what.intro().isPresent() ? -1 : 0;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (npc == null || npc.isRemoved()) {
            npc = MceServices.get().npcs().find(p, what.npc(), 32).orElseGet(() -> Guests.before(p, what.npc(), 2.4));
            MceServices.get().progress().world().leaves(npc);
        }
        npc.talkingTo = p.getUUID();
        if (first) { // face to face
            float yaw = (float) Math.toDegrees(Math.atan2(npc.getX() - p.getX(), p.getZ() - npc.getZ()));
            npc.setYRot(yaw);
            npc.setYBodyRot(yaw);
            npc.setYHeadRot(yaw);
        }
        o.addProperty("entity", npc.getId());
        npc.def()
                .map(d -> MceServices.get().npcs().nameKey(p.getUUID(), what.npc(), d))
                .ifPresent(n -> o.addProperty("name", n));
        o.addProperty("at", Math.max(at, 0));
        o.addProperty("left", patience);
        o.addProperty("now", now.name());
        o.addProperty("verdict", verdict);
        reply.ifPresent(r -> o.addProperty("reply", r));
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (now == Now.REPLY && o.has("on")) {
            next();
            return;
        }
        if (now != Now.SAYS || !o.has("say")) return;
        Sleuth.Inquiry.Claim c = what.claims().get(at);
        String say = o.get("say").getAsString();
        reply = Optional.empty();
        if (say.equals("believe")) {
            if (!c.lie()) settled.add(at);
            verdict = "heard";
        } else if (!c.lie()) {
            patience--;
            verdict = "true"; // accused for nothing
            settled.add(at);
        } else if (c.proof().isPresent()
                && !(o.has("clue")
                        && c.proof().get().equals(o.get("clue").getAsString())
                        && MceServices.get()
                                        .progress()
                                        .own("clue")
                                        .of(p.getUUID(), c.proof().get())
                                != null)) {
            patience--;
            verdict = "proof"; // a lie, but this does not show it
        } else {
            settled.add(at);
            verdict = "caught";
            reply = c.truth();
        }
        act(
                switch (verdict) {
                    case "caught" -> "stagger";
                    case "true" -> "angry";
                    case "proof" -> "shake_head";
                    default -> "nod";
                });
        now = Now.REPLY;
        told = null;
    }

    private void act(String anim) {
        npc.playAnimation(ResourceLocation.fromNamespaceAndPath("mce", anim), false, 1);
    }

    private void next() {
        told = null;
        if (patience <= 0) {
            now = Now.LOST;
            left = 1;
            return;
        }
        boolean lies = false;
        for (int i = 0; i < what.claims().size(); i++)
            lies |= what.claims().get(i).lie() && !settled.contains(i);
        if (!lies) {
            now = Now.WON;
            left = 1;
            return;
        }
        do at = (at + 1) % what.claims().size();
        while (settled.contains(at));
        now = Now.SAYS;
        verdict = "";
        reply = Optional.empty();
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (npc != null) npc.talkingTo = p.getUUID();
        return now == Now.SAYS || now == Now.REPLY || --left > 0;
    }

    @Override
    protected void end(ServerPlayer p) {
        gone();
        if (npc != null) Guests.leave(npc);
    }

    @Override
    protected void gone() {
        if (npc != null) npc.talkingTo = null;
    }

    @Override
    protected List<Action> over() {
        return now == Now.WON ? what.won() : what.lost();
    }
}
