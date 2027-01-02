package dev.mce.runtime.folk;

import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.FolkDef;
import dev.mce.runtime.npc.Company;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.Whisper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Two of a folk who stand together say something to each other while a player is near (D281). */
final class SmallTalks {
    private static final double HEARD = 20, TOGETHER = 4.5, APART = 7, HEAR = 11;
    /** Ticks: how often somebody is looked for, between two lines, and between two talks of one character. */
    private static final int LOOKS = 20, PAUSE = 14, REST = 500, MORE = 500;

    private static final class Talk {
        final NpcEntity a, b;
        final FolkDef.Chat what;
        final boolean guests;
        int line = -1, left = 10;

        Talk(NpcEntity a, NpcEntity b, FolkDef.Chat what, boolean guests) {
            this.a = a;
            this.b = b;
            this.what = what;
            this.guests = guests;
        }
    }

    private final Folks folks;
    private final List<Talk> all = new ArrayList<>();
    /** When a character may talk again. */
    private final Map<UUID, Long> rests = new HashMap<>();
    /** What was said last by each folk. */
    private final Map<ResourceLocation, Integer> last = new HashMap<>();

    SmallTalks(Folks folks) {
        this.folks = folks;
    }

    /** Nobody else says what it does. Who only leans on something has time. */
    static boolean free(NpcEntity n) {
        return !n.isRemoved()
                && n.isAlive()
                && !n.sceneActor()
                && !n.companion()
                && !n.fighting()
                && n.talkingTo == null
                && !n.told()
                && !n.motion().leading()
                && n.pair().isEmpty();
    }

    void clear() {
        for (Talk t : List.copyOf(all)) end(t);
        rests.clear();
        last.clear();
    }

    void tick(MinecraftServer server) {
        for (Talk t : List.copyOf(all)) if (!goes(t)) end(t);
        if (server.getTickCount() % LOOKS != 0) return;
        var defs = dev.mce.MceServices.get().stories().current().folks();
        if (defs.isEmpty()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator() || dev.mce.MceServices.get().npcs().busy(p.getUUID())) continue;
            List<NpcEntity> near = null;
            for (var e : defs.entrySet()) {
                if (e.getValue().chats().isEmpty()) continue;
                if (near == null)
                    near = p.serverLevel().getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(HEARD), this::ready);
                begin(p, e.getKey(), e.getValue(), near);
            }
        }
    }

    private boolean ready(NpcEntity n) {
        return free(n)
                && n.getNavigation().isDone()
                && !folks.tells(n)
                && rests.getOrDefault(n.getUUID(), 0L) <= n.level().getGameTime()
                && all.stream().noneMatch(t -> t.a == n || t.b == n);
    }

    private void begin(ServerPlayer p, ResourceLocation id, FolkDef d, List<NpcEntity> near) {
        List<NpcEntity> own = near.stream()
                .filter(n -> n.npcId().filter(d.members()::contains).isPresent() && n.seenBy(p) && ready(n))
                .toList();
        for (NpcEntity a : own)
            for (NpcEntity b : own) {
                if (a == b || a.distanceTo(b) > TOGETHER || !a.hasLineOfSight(b)) continue;
                FolkDef.Chat what = next(p, id, d);
                if (what == null) return;
                boolean turn = p.getRandom().nextBoolean();
                start(new Talk(turn ? a : b, turn ? b : a, what, false));
                return;
            }
    }

    /** One that fits what they think of the player, not the same as before when there is another. */
    private FolkDef.Chat next(ServerPlayer p, ResourceLocation id, FolkDef d) {
        List<Integer> fit = new ArrayList<>();
        for (int i = 0; i < d.chats().size(); i++) {
            FolkDef.Chat c = d.chats().get(i);
            if (!c.says().isEmpty() && folks.fits(p, id, c.from(), c.to(), c.require())) fit.add(i);
        }
        if (fit.size() > 1) fit.remove(last.get(id));
        if (fit.isEmpty()) return null;
        int pick = fit.get(p.getRandom().nextInt(fit.size()));
        last.put(id, pick);
        return d.chats().get(pick);
    }

    private void start(Talk t) {
        all.add(t);
        for (NpcEntity n : List.of(t.a, t.b)) hold(n, true);
    }

    /** Who sits or works goes on with that and only turns the head. */
    private static void hold(NpcEntity n, boolean on) {
        if (!on || !n.rests() && !n.def().map(d -> d.busy()).orElse(false)) n.setCompanion(on);
    }

    /** The author tries it: those who are near, or two who come only for this. */
    void show(ServerPlayer p, ResourceLocation id, FolkDef d) {
        FolkDef.Chat what = next(p, id, d);
        if (what == null || d.members().size() < 2) return;
        for (Talk t : List.copyOf(all)) end(t);
        rests.clear();
        int had = all.size();
        begin(p, id, d, p.serverLevel().getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(HEARD), this::ready));
        if (all.size() > had) return;
        List<NpcEntity> two = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            var at = Guests.place(p, 3.5, i == 0 ? -14 : 16);
            two.add(Guests.at(p.serverLevel(), d.members().get(i), at, p.getYRot() + 180));
        }
        start(new Talk(two.get(0), two.get(1), what, true));
    }

    private boolean goes(Talk t) {
        boolean here = t.a.isAlive() && t.b.isAlive() && !t.a.isRemoved() && !t.b.isRemoved() && t.a.distanceTo(t.b) < APART;
        if (!here || taken(t.a) || taken(t.b) || t.a.level().getNearestPlayer(t.a, HEARD * 1.5) == null) return false;
        look(t.a, t.b);
        look(t.b, t.a);
        if (--t.left > 0) return true;
        if (++t.line >= t.what.says().size()) return false;
        NpcEntity says = t.line % 2 == 0 ? t.a : t.b;
        t.left = PAUSE + Whisper.say(says, t.what.says().get(t.line), Mood.NEUTRAL, HEAR, List.of(t.a, t.b));
        return true;
    }

    private static boolean taken(NpcEntity n) {
        return n.talkingTo != null || n.sceneActor() || n.fighting() || n.told() || n.pair().isPresent() || n.motion().leading();
    }

    private static void look(NpcEntity n, NpcEntity at) {
        if (n.companion()) Company.look(n, at.getEyePosition());
        else n.getLookControl().setLookAt(at, 20, 30);
    }

    private void end(Talk t) {
        all.remove(t);
        if (t.line >= 0 && t.line < t.what.says().size()) Whisper.hush(t.a, List.of(t.a, t.b));
        for (NpcEntity n : List.of(t.a, t.b)) {
            rests.put(n.getUUID(), n.level().getGameTime() + REST + n.getRandom().nextInt(MORE));
            if (n.isRemoved()) continue;
            hold(n, false);
            if (t.guests) Guests.leave(n);
        }
    }
}
