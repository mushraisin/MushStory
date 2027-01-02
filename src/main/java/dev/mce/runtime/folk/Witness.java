package dev.mce.runtime.folk;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.FolkDef;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.Company;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.Whisper;
import dev.mce.runtime.story.Actions;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Somebody has seen what a player did, and goes to one of their own to tell it (D281). */
final class Witness {
    private enum Now {
        /** Nobody of them is there, or has no time. */
        WAITS,
        SEES,
        GOES,
        /** The player has spoken to them on the way. */
        CAUGHT,
        TELLS,
        /** Back to where they stood. */
        BACK
    }

    private static final double FAR = 48, NEAR = 2.3, FAST = 1.15, HEAR = 12;
    /** Ticks: to understand what was seen, until they give up the way back, between two signs over the head. */
    private static final int STARTLED = 22, HOME = 500, SIGN = 20;

    private static final ResourceLocation STARTLE = ResourceLocation.parse("mce:surprised"), GLAD = ResourceLocation.parse("mce:nod");

    private final UUID who;
    private final ResourceLocation folk, npc;
    private final double much;
    private final String says;
    private int left, age, lasts;
    private Now now = Now.WAITS;
    private NpcEntity from, to;
    private Vec3 home;
    /** Where they looked there. */
    private float looked;
    private boolean spoken, hushed, done;

    Witness(UUID who, ResourceLocation folk, NpcEntity saw, double much, String says, int left) {
        this.who = who;
        this.folk = folk;
        this.npc = saw.npcId().orElseThrow();
        this.much = much;
        this.says = says;
        this.left = left;
        from = saw;
    }

    Witness(JsonObject o) {
        who = UUID.fromString(o.get("witness").getAsString());
        folk = ResourceLocation.parse(o.get("folk").getAsString());
        npc = ResourceLocation.parse(o.get("npc").getAsString());
        much = o.get("much").getAsDouble();
        says = o.get("says").getAsString();
        left = o.get("left").getAsInt();
        spoken = o.get("spoken").getAsBoolean();
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("witness", who.toString());
        o.addProperty("folk", folk.toString());
        o.addProperty("npc", npc.toString());
        o.addProperty("much", much);
        o.addProperty("says", says);
        o.addProperty("left", left);
        o.addProperty("spoken", spoken);
        return o;
    }

    boolean about(UUID player, ResourceLocation id) {
        return who.equals(player) && folk.equals(id);
    }

    boolean of(UUID player, String story) {
        return who.equals(player) && folk.getNamespace().equals(story);
    }

    boolean has(NpcEntity n) {
        return now != Now.WAITS && (n == from || n == to);
    }

    /** The others know it, or never will. */
    boolean told() {
        return done || hushed;
    }

    void hush() {
        hushed = true;
    }

    /** @return false when it is over */
    boolean tick(Folks all, MinecraftServer server) {
        ServerPlayer p = server.getPlayerList().getPlayer(who);
        FolkDef d = Folks.def(folk).orElse(null);
        if (d == null) {
            free();
            return false;
        }
        if (from != null && from.isDeadOrDying() && !done) {
            free();
            return false; // it was seen by nobody who could tell
        }
        if (from != null && from.isRemoved()) from = null;
        if (from == null && now != Now.WAITS) {
            if (told()) return false;
            rest();
        }
        if (now == Now.BACK) return back();
        if (p == null) {
            rest();
            return true;
        }
        if (now == Now.CAUGHT) return with(p);
        if (hushed) return leave();
        if (now != Now.TELLS && --left <= 0) return arrives(all, p);
        age++;
        switch (now) {
            case WAITS -> {
                if (age % 10 == 1) begin(all, p, d);
            }
            case SEES -> {
                Company.look(from, p.getEyePosition());
                sign(true);
                if (age > STARTLED) turn(Now.GOES);
            }
            case GOES -> goes(all, d);
            case TELLS -> {
                Company.look(from, to.getEyePosition());
                Company.look(to, from.getEyePosition());
                if (age == 4) lasts = Whisper.say(from, says, much < 0 ? Mood.ANGRY : Mood.HAPPY, HEAR, List.of(from, to));
                if (age > 4 + lasts + 8) return arrives(all, p);
            }
            default -> {}
        }
        return true;
    }

    private void turn(Now next) {
        now = next;
        age = 0;
    }

    private void begin(Folks all, ServerPlayer p, FolkDef d) {
        if (from == null) from = MceServices.get().npcs().find(p, npc, FAR).orElse(null);
        if (from == null || !SmallTalks.free(from) || all.tells(from) || (to = other(all, d)) == null) return;
        home = from.position();
        looked = from.yBodyRot;
        MceServices.get().progress().world().leaves(from);
        from.setCompanion(true);
        from.getNavigation().stop();
        MceNetwork.near(from, new NpcPayloads.Bark(from.getId(), "", 0));
        if (!from.rests()) from.playAnimation(much < 0 ? STARTLE : GLAD, false, 1);
        turn(Now.SEES);
    }

    /** The nearest one of them who has time. */
    private NpcEntity other(Folks all, FolkDef d) {
        return from.level()
                .getEntitiesOfClass(
                        NpcEntity.class,
                        from.getBoundingBox().inflate(FAR),
                        n -> n != from
                                && n.npcId().filter(id -> !id.equals(npc) && d.members().contains(id)).isPresent()
                                && SmallTalks.free(n)
                                && !all.tells(n))
                .stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(from)))
                .orElse(null);
    }

    private void goes(Folks all, FolkDef d) {
        sign(true);
        if (from.talkingTo != null) {
            from.getNavigation().stop();
            return;
        }
        if (to == null || to.isRemoved() || !SmallTalks.free(to)) {
            if (age % 10 == 0) to = other(all, d);
            if (to == null) rest();
            return;
        }
        if (from.distanceTo(to) < NEAR && from.hasLineOfSight(to)) {
            from.getNavigation().stop();
            if (!to.rests()) to.getNavigation().stop();
            to.setCompanion(!to.rests());
            sign(false);
            turn(Now.TELLS);
            return;
        }
        from.motion().walkTo(to.position(), FAST);
    }

    private boolean arrives(Folks all, ServerPlayer p) {
        done = true;
        all.change(p, folk, all.much(who, folk) + much, false, true);
        return leave();
    }

    /** They go their own ways; the one who came goes back. */
    private boolean leave() {
        sign(false);
        if (to != null) to.setCompanion(false);
        to = null;
        if (from == null || home == null || from.def().map(NpcDef::busy).orElse(true) || from.position().distanceTo(home) < 1.5) {
            free();
            return false;
        }
        done = true;
        turn(Now.BACK);
        return true;
    }

    private boolean back() {
        if (from.talkingTo != null) return true;
        double far = from.position().subtract(home).horizontalDistance();
        if (far > 0.9) {
            from.motion().walkTo(home, 0.6);
            if (++age < HOME) return true;
        } else if (age < HOME) { // the last step is as exact as the place, and then they turn to their work
            from.getNavigation().stop();
            age = Math.max(age + 1, HOME - 60);
            if (far > 0.12 && age < HOME - 30) {
                from.getMoveControl().setWantedPosition(home.x, home.y, home.z, 0.5);
                return true;
            }
            Company.look(from, from.getEyePosition().add(Vec3.directionFromRotation(0, looked).scale(4)));
            if (Math.abs(Mth.wrapDegrees(from.yBodyRot - looked)) > 3) return true;
        }
        free();
        return false;
    }

    // --- the player comes between ---

    boolean caught(ServerPlayer p, NpcEntity n) {
        FolkDef d = Folks.def(folk).orElse(null);
        if (spoken || n != from || d == null || d.caught().isEmpty() || now != Now.GOES && now != Now.SEES || !p.getUUID().equals(who))
            return false;
        spoken = true;
        from.getNavigation().stop();
        sign(false);
        turn(Now.CAUGHT);
        MceServices.get().dialogues().them.meet(p, n);
        Actions.run(p, d.caught(), "folk " + folk);
        return true;
    }

    /** They stand there and look at the player until all has been said. */
    private boolean with(ServerPlayer p) {
        boolean talks = MceServices.get().npcs().busy(who) || MceServices.get().dialogues().inDialogue(who);
        boolean here = !p.isRemoved() && p.level() == from.level() && from.distanceTo(p) < 16;
        if (here && (++age < 20 || talks)) {
            if (from.talkingTo == null && from.directed == null) Company.look(from, p.getEyePosition());
            return true;
        }
        if (hushed) return leave();
        turn(Now.GOES);
        return true;
    }

    // --- bodies ---

    /** They are free, and it is told later. */
    private void rest() {
        if (now == Now.WAITS) return;
        sign(false);
        if (from != null) from.setCompanion(false);
        if (to != null) to.setCompanion(false);
        to = null;
        turn(Now.WAITS);
    }

    void free() {
        rest();
        from = null;
    }

    /** Over the head of who goes to tell; sent again for those who come later. */
    private void sign(boolean on) {
        if (from == null || !(from.level() instanceof ServerLevel) || on && age % SIGN != 1) return;
        JsonObject o = new JsonObject();
        o.addProperty("entity", from.getId());
        o.addProperty("good", much > 0);
        MceNetwork.near(from, new PlayPayloads.Told("folk_news", on, o.toString()));
    }
}
