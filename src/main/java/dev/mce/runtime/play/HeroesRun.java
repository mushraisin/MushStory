package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Hero;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/** The player is one of several characters and goes over from one to another (D91). */
public final class HeroesRun extends OwnRun<Hero.Heroes> {
    /** The player is moved while it is dark, and the client says when that is; these are for one who says nothing. */
    private static final int DARK = 240, LATE = 300;
    /** So slow is the world while the player chooses. */
    private static final float CHOOSING = 5;

    private final List<Kept> all = new ArrayList<>();
    private final Set<UUID> gone = new HashSet<>();
    private int now = -1, next = -1, clock, age;
    private boolean moved, dark, fly;
    private final HeroOffer offer = new HeroOffer();

    private final SlowTime time = new SlowTime(CHOOSING);
    private boolean open, guarded;
    private List<Action> then = List.of();

    HeroesRun(Hero.Heroes what) {
        super(what);
        fly = what.fly();
        for (Hero.One o : what.cast()) all.add(new Kept(o, true));
        if (index(Hero.ME) < 0) all.add(new Kept(Hero.One.of(Hero.ME), false));
    }

    /** Whom the player plays: an id, or {@link Hero#ME}. */
    public String who() {
        return now < 0 ? Hero.ME : all.get(now).def.hero();
    }

    private int index(String hero) {
        for (int i = 0; i < all.size(); i++) if (all.get(i).def.hero().equals(hero)) return i;
        return -1;
    }

    @Override
    protected boolean again(Hero.Heroes to) {
        if (!to.cast().isEmpty()) return false;
        fly = to.fly();
        to.as().ifPresent(a -> become(a, to.then()));
        offer(to);
        return true;
    }

    private int known(String hero) {
        int i = index(hero);
        if (i >= 0) return i;
        var role = RoleBook.one(hero);
        all.add(new Kept(role.orElse(Hero.One.of(hero)), role.isPresent()));
        return all.size() - 1;
    }

    /** Whom the player becomes as soon as they are there as the one before (D258); what was to happen then is not lost. */
    private record Wish(String hero, List<Action> then) {}

    private Wish wish;

    private void become(String hero, List<Action> after) {
        if (next >= 0 && moved) {
            wish = new Wish(hero, after);
            return;
        }
        then = after;
        offer.close();
        go(known(hero));
    }

    private void offer(Hero.Heroes to) {
        if (to.offer().isEmpty() && to.open() == Hero.Open.ONCE) return;
        List<Integer> who = new ArrayList<>();
        to.offer().ifPresent(o -> o.forEach(h -> who.add(known(h))));
        if (who.isEmpty()) for (int i = 0; i < all.size(); i++) if (all.get(i).listed) who.add(i);
        offer.set(to, who);
        if (next < 0) then = to.then();
        told = null;
    }

    private void go(int i) {
        if (next >= 0 && moved || i == next) return;
        next = i;
        clock = 0;
        moved = dark = false;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (now < 0) begin(p);
        tell(p, o);
        looks(p);
        return true;
    }

    /** What the choice looks like, for one who is not in the story. */
    JsonObject look(ServerPlayer p) {
        now = index(Hero.ME);
        int beside = 0;
        for (Kept k : all) if (!k.me()) beside = HeroStands.find(p, k, beside);
        what.as().ifPresent(a -> become(a, List.of()));
        offer(what);
        if (what.as().isEmpty() && !offer.any()) for (int i = 0; i < all.size(); i++) offer.may.add(i);
        clock = 1;
        JsonObject o = new JsonObject();
        tell(p, o);
        o.addProperty("look", true);
        return o;
    }

    private void tell(ServerPlayer p, JsonObject o) {
        JsonArray cast = new JsonArray();
        for (int i = 0; i < all.size(); i++) {
            Kept k = all.get(i);
            JsonObject one = new JsonObject();
            one.addProperty("hero", k.def.hero());
            k.def.about().ifPresent(t -> one.addProperty("about", t));
            k.def.doing().ifPresent(d -> one.addProperty("doing", d.toString()));
            k.def.near().ifPresent(d -> one.addProperty("near", d.toString()));
            k.def.taken().ifPresent(d -> one.addProperty("taken", d.toString()));
            if (!k.me()) MceServices.get().npcs().name(k.id()).ifPresent(n -> one.addProperty("name", n));
            boolean shown = i == now || i == next || offer.may.contains(i);
            if (shown && !moved && (next >= 0 || offer.any())) one.add("isle", isle(p, i));
            one.addProperty("health", i == now ? p.getHealth() : k.health);
            one.addProperty("most", k.def.health());
            cast.add(one);
        }
        o.add("all", cast);
        o.addProperty("now", now);
        o.addProperty("next", next);
        o.addProperty("stage", next < 0 || clock == 0 ? 0 : moved ? 2 : 1);
        o.addProperty("fly", fly && (next < 0 || all.get(next).at != null));
        o.add("may", offer.list());
        o.addProperty("must", offer.must);
        o.addProperty("left", offer.until);
    }

    private JsonObject isle(ServerPlayer p, int i) {
        Kept k = all.get(i);
        return i == now || k.at == null
                ? Isle.cut(p.serverLevel(), p.position(), p.getYRot())
                : Isle.cut(k.in(p.server), k.at, k.yaw);
    }

    // --- the beginning ---

    private void begin(ServerPlayer p) {
        now = index(Hero.ME);
        int beside = 0;
        for (Kept k : all) {
            if (k.me() || !k.listed) continue;
            beside = HeroStands.find(p, k, beside);
            HeroStands.take(p, k);
        }
        if (what.as().isPresent()) become(what.as().get(), what.then());
        else if (!all.get(0).me()) go(0);
        offer(what);
    }

    // --- who stands where ---

    private void bodies(ServerPlayer p) {
        for (int i = 0; i < all.size(); i++) {
            Kept k = all.get(i);
            if (i == now || !k.listed || k.at == null || k.coming) continue;
            ServerLevel level = k.in(p.server);
            if (!level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(BlockPos.containing(k.at)).toLong()))
                continue;
            if (k.body != null && level.getEntity(k.body) instanceof NpcEntity n) {
                k.stands(level, n.position(), n.getYRot());
                if (n.storyAnim() == null) k.def.doing().ifPresent(d -> n.playAnimation(d, true, 1));
            } else k.body = stand(p, k).getUUID();
        }
        for (ServerLevel level : p.server.getAllLevels())
            gone.removeIf(id -> {
                var e = level.getEntity(id);
                if (e != null) e.discard();
                return e != null;
            });
    }

    private NpcEntity stand(ServerPlayer p, Kept k) {
        var npcs = MceServices.get().npcs();
        return k.me() ? npcs.likeness(k.in(p.server), p, k.at, k.yaw) : npcs.spawn(k.in(p.server), k.id(), k.at, k.yaw);
    }

    private void swap(ServerPlayer p) {
        moved = true;
        Kept from = all.get(now), to = all.get(next);
        HeroBody.undo(p, from.def.can());
        from.keep(p);
        if (from.listed) {
            NpcEntity n = stand(p, from);
            for (EquipmentSlot slot : EquipmentSlot.values())
                if (slot != EquipmentSlot.BODY)
                    n.setItemSlot(slot, p.getItemBySlot(slot).copy());
            from.body = n.getUUID();
        }
        if (to.body != null) {
            if (to.in(p.server).getEntity(to.body) instanceof NpcEntity n) {
                to.stands(to.in(p.server), n.position(), n.getYRot());
                n.discard();
            } else gone.add(to.body);
            to.body = null;
        }
        p.stopRiding();
        p.closeContainer();
        if (to.at != null) p.teleportTo(to.in(p.server), to.at.x, to.at.y, to.at.z, Set.of(), to.yaw, 0);
        now = next;
        to.def.doing().ifPresent(d -> MceServices.get().animations().play(p, d, true, 1));
        HeroBody.body(p, to.def);
        if (from.listed || to.listed || to.items != null) to.give(p);
        told = null;
    }

    private float life, was; // health now and before the player left

    private void looks(ServerPlayer p) {
        HeroBody.wake(p, was, () -> HeroBody.body(p, all.get(now).def));
        was = 0;
        show(p, "guise", true, guise(p));
    }

    private JsonObject guise(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("player", p.getUUID().toString());
        o.addProperty("hero", who());
        return o;
    }

    @Override
    protected void seen(ServerPlayer p, ServerPlayer by) {
        MceNetwork.send(by, new PlayPayloads.Told("guise", true, guise(p).toString()));
    }

    // --- going over ---

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (o.has("landed")) {
            if (next >= 0 && moved) land(p);
            return;
        }
        if (o.has("dark")) {
            dark = next >= 0;
            return;
        }
        if (o.has("open")) {
            open = o.get("open").getAsBoolean();
            return;
        }
        int i = o.get("pick").getAsInt();
        if (next >= 0 || !offer.may.contains(i)) return;
        offer.close();
        open = false;
        told = null;
        if (i != now) go(i);
        else ready(p); // stays who they are
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        life = p.getHealth();
        if (age++ % 20 == 0) bodies(p);
        boolean chooses = offer.any() && open;
        time.tick(p, chooses);
        if (next < 0 && guarded != (offer.must && chooses)) p.setInvulnerable(guarded = !guarded); // nobody is hurt meanwhile
        if (offer.late()) told = null;
        if (next < 0) return true;
        if (next == now && !moved) { // they are this one already
            next = -1;
            ready(p);
            return true;
        }
        if (clock == 0) {
            if (inTalk(p)) return true; // the talk first
            Kept to = all.get(next);
            if (to.at == null) HeroStands.find(p, to, 0);
            told = null;
        }
        // the land there is loaded while the picture is dark, however far it is
        Kept there = all.get(next);
        if (!moved && there.at != null && clock % 40 == 0) Reach.hold(there.in(p.server), there.at);
        clock++;
        p.setInvulnerable(true);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        if (!moved && (dark && (there.at == null || Reach.there(there.in(p.server), there.at)) || clock > DARK)) swap(p);
        if (moved && clock > DARK + LATE) land(p);
        return true;
    }

    private void land(ServerPlayer p) {
        next = -1;
        moved = false;
        p.setInvulnerable(false);
        told = null;
        if (all.get(now).def.doing().isPresent()) still(p);
        Actions.run(p, all.get(now).def.can(), where);
        ready(p);
        if (wish == null) return;
        Wish w = wish;
        wish = null;
        become(w.hero, w.then);
    }

    private void ready(ServerPlayer p) {
        List<Action> after = then;
        offer.again();
        then = offer.each();
        told = null;
        Actions.run(p, after, where);
    }

    @Override
    protected void gone() {
        time.usual();
    }

    @Override
    protected void end(ServerPlayer p) {
        time.usual();
        if (next >= 0 || guarded) p.setInvulnerable(false);
        int me = index(Hero.ME);
        if (now >= 0 && now != me) {
            Kept from = all.get(now), to = all.get(me);
            HeroBody.undo(p, from.def.can());
            from.keep(p);
            if (from.home != null) from.body = stand(p, from).getUUID();
            if (to.listed && to.at != null)
                p.teleportTo(to.in(p.server), to.at.x, to.at.y, to.at.z, Set.of(), to.yaw, 0);
            HeroBody.body(p, to.def);
            to.give(p);
        }
        all.forEach(k -> HeroStands.leave(p.server, k));
        now = me;
        show(p, "guise", false, guise(p));
    }

    @Override
    protected void save(JsonObject o) {
        JsonArray cast = new JsonArray(), away = new JsonArray();
        all.forEach(k -> cast.add(k.save()));
        gone.forEach(id -> away.add(id.toString()));
        o.add("cast", cast);
        o.add("gone", away);
        o.addProperty("life", life);
        o.addProperty("now", now);
        o.addProperty("next", next);
        o.addProperty("clock", clock);
        o.addProperty("moved", moved);
        o.add("then", HeroOffer.actions(then));
        if (wish != null) {
            o.addProperty("wish", wish.hero);
            o.add("wished", HeroOffer.actions(wish.then));
        }
        offer.save(o);
    }

    @Override
    protected void load(JsonObject o) {
        for (JsonElement e : o.getAsJsonArray("cast")) {
            JsonObject k = e.getAsJsonObject();
            String hero = k.get("hero").getAsString();
            all.get(known(hero)).load(k);
        }
        o.getAsJsonArray("gone").forEach(id -> gone.add(UUID.fromString(id.getAsString())));
        now = o.get("now").getAsInt();
        next = o.get("next").getAsInt();
        clock = o.get("clock").getAsInt();
        moved = o.get("moved").getAsBoolean();
        then = HeroOffer.actions(o, "then");
        wish = o.has("wish") ? new Wish(o.get("wish").getAsString(), HeroOffer.actions(o, "wished")) : null;
        offer.load(o);
        was = o.has("life") ? o.get("life").getAsFloat() : 0;
    }
}
