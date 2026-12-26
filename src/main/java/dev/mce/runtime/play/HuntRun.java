package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Hunted;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

/** A character looks for the player (D110): goes round, listens, follows, looks into the places near by. */
final class HuntRun extends BodyRun<Hunted.Hunt> {
    enum State {
        /** Goes its way. */
        GOES,
        /** Has heard something and goes there. */
        HEARS,
        SEES,
        /** Looks into places around where the player was last. */
        LOOKS
    }

    private static final double GOT = 1.5, NEAR = 7, CLOSE = 0.6;
    /** In ticks: how long they stand before a place, how long breathing has to be heard, and how long they let one go. */
    private static final int STARE = 46, HEARD = 12, PEACE = 100, FACE = 30, BACK = 8;
    /** Nobody walks to one point for longer than that. */
    private static final int LONGEST = 200;

    private final List<HidePlace> places = new ArrayList<>();
    private final HuntSenses senses = new HuntSenses();
    private State state = State.GOES;
    private Vec3 goal, last;
    private double sure;
    private int face;
    private int age, peace = 40, lost, stands, walks, next, heard, breaths;
    /** They have seen the player go into the place. */
    private boolean knows;

    HuntRun(Hunted.Hunt what) {
        super(what);
    }

    int level() {
        return state == State.SEES ? 2 : 1;
    }

    private void turn(ServerPlayer p, State to) {
        if (state == to) return;
        state = to;
        walks = stands = 0;
        JsonObject o = new JsonObject();
        about(o);
        MceNetwork.send(p, new PlayPayloads.Told("hunt", true, o.toString()));
        if (to == State.SEES) sound(SoundEvents.RAVAGER_ROAR, 0.9f, 0.62f);
    }

    private void about(JsonObject o) {
        o.addProperty("name", what.name());
        o.addProperty("state", state.name().toLowerCase(java.util.Locale.ROOT));
        o.addProperty("entity", npc == null ? -1 : npc.getId());
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        Hunts.ready(p);
        about(o);
        return true;
    }

    // --- who ---

    private boolean find(ServerPlayer p) {
        return find(p, what.npc(), () -> {
            List<Vec3> way = way(p);
            return way.isEmpty() ? HuntWays.unseen(p) : way.get(0);
        });
    }

    @Override
    protected void came(ServerPlayer p) {
        told = null;
    }

    @Override
    protected double claim(ServerPlayer p) {
        if (face > 0) return 0;
        double far = 4 + super.claim(p);
        if (peace > 0) return far * 10;
        return far * (state == State.SEES ? 0.1 : heard > 0 ? 0.3 : 1);
    }

    /** They follow somebody else now, but see and hear this player too. */
    private void aside(ServerPlayer p) {
        if (peace > 0) {
            peace--;
            return;
        }
        if (p.level() != npc.level() || busy(p)) return;
        listen(p);
        look(p);
        if (state == State.SEES ? lost > 40 : state != State.GOES) turn(p, State.GOES);
    }

    // --- eyes and ears ---

    /** Something was heard there. */
    void hears(ServerLevel level, Vec3 at, double loud) {
        if (npc == null || npc.level() != level || peace > 0 || state == State.SEES) return;
        if (npc.position().distanceTo(at) > loud) return;
        goal = last = at;
        heard = 1;
    }

    void thrown(ItemEntity item) {
        senses.thrown(item);
    }

    private void listen(ServerPlayer p) {
        senses.things(at -> hears(p.serverLevel(), at, Hunts.THROWN));
        Vec3 at = senses.steps(npc, p, what.hears());
        if (at == null || state == State.SEES) return;
        goal = last = at;
        heard = 1;
    }

    private void look(ServerPlayer p) {
        boolean now = HuntSenses.sees(npc, p, what.sees(), state == State.SEES ? 100 : 62);
        if (state == State.SEES) {
            lost = now ? 0 : lost + 1;
            if (now) last = p.position();
            return;
        }
        if (now) sure += HuntSenses.glance(npc, p, what.sees());
        else sure = Math.max(0, sure - 0.01);
        if (now && sure > 0.35) npc.getLookControl().setLookAt(p, 20, 30);
        if (sure < 1) return;
        sure = 0;
        lost = 0;
        last = p.position();
        turn(p, State.SEES);
    }

    // --- time ---

    @Override
    protected boolean tick(ServerPlayer p) {
        if (what.seconds() > 0 && ++age > what.seconds() * 20) return false;
        if (!find(p)) return true;
        if (lead != null) {
            aside(p);
            return true;
        }
        if (face > 0) {
            faces(p);
            return true;
        }
        if (p.level() != npc.level() || busy(p) || npc.talkingTo != null) {
            npc.getNavigation().stop();
            return true;
        }
        senses.walks(npc, state == State.SEES);
        if (peace > 0) {
            if (--peace == 0) go(p, HuntWays.next(this, p, what, npc, next));
            return true;
        }
        listen(p);
        look(p);
        if (heard > 0 && state != State.SEES) {
            heard = 0;
            turn(p, State.HEARS);
            walks = 0;
        }
        switch (state) {
            case GOES -> goes(p);
            case HEARS -> {
                if (!walk(1.15)) search(p, goal);
            }
            case SEES -> follow(p);
            case LOOKS -> searches(p);
        }
        return true;
    }

    /** @return false when they are there or cannot get there */
    private boolean walk(double fast) {
        return walk(fast, 1.1);
    }

    private boolean walk(double fast, double near) {
        if (goal == null || ++walks > LONGEST) return false;
        double flat = goal.subtract(npc.position()).horizontalDistance();
        if (flat < near && Math.abs(goal.y - npc.getY()) < 2.2) {
            npc.getNavigation().stop();
            return false;
        }
        if (walks % 10 == 1) npc.getNavigation().moveTo(goal.x, goal.y, goal.z, what.speed() * fast);
        return walks < 20 || !npc.getNavigation().isDone();
    }

    private void go(ServerPlayer p, Vec3 to) {
        goal = to;
        walks = stands = 0;
        npc.stopAnimation();
        turn(p, State.GOES);
    }

    private void goes(ServerPlayer p) {
        if (stands > 0) {
            if (--stands == 0) go(p, HuntWays.next(this, p, what, npc, ++next));
            return;
        }
        if (walk(0.85)) return;
        stands = 50 + npc.getRandom().nextInt(40);
        play("look_around");
    }

    private void follow(ServerPlayer p) {
        HideRun hides = Hunts.hiding(p.getUUID());
        if (hides != null && hides.hidden()) {
            // right behind them there is no hiding
            if (lost < 14) knows = true;
            if (!knows) {
                search(p, last);
                return;
            }
            goal = hides.place().before();
            if (walk(1.55, CLOSE)) return;
            knows = false;
            take(p, hides);
            return;
        }
        knows = false;
        if (lost > 40) {
            search(p, last);
            return;
        }
        goal = last;
        npc.getLookControl().setLookAt(p, 30, 30);
        if (npc.tickCount % 4 == 0) npc.getNavigation().moveTo(goal.x, goal.y, goal.z, what.speed() * 1.55);
        if (lost == 0 && npc.distanceTo(p) < GOT) take(p, null);
    }

    private void take(ServerPlayer p, HideRun hides) {
        npc.getNavigation().stop();
        if (hides != null && face == 0) {
            hides.found(p, npc.getId());
            face = FACE;
            sound(SoundEvents.RAVAGER_ROAR, 1, 0.8f);
            return;
        }
        npc.getLookControl().setLookAt(p, 60, 60);
        play("boss_strike");
        sound(SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.6f);
        peace = PEACE;
        sure = 0;
        next = 0;
        turn(p, State.GOES);
        Actions.run(p, what.caught(), where);
    }

    /** They look at each other; then the player is pulled out and whoever has found them makes room. */
    private void faces(ServerPlayer p) {
        HideRun hides = Hunts.hiding(p.getUUID());
        if (hides == null || !hides.hidden()) {
            face = 0;
            take(p, null);
            return;
        }
        HidePlace h = hides.place();
        npc.getLookControl().setLookAt(h.eye().x, h.eye().y, h.eye().z, 60, 60);
        npc.setYRot(h.turn() + 180);
        npc.setYBodyRot(h.turn() + 180);
        Vec3 stand = h.before();
        if (face <= BACK) {
            Vec3 off = Vec3.directionFromRotation(0, h.turn()).scale(1.5 * (1 - (face - 1.0) / BACK));
            if (npc.level()
                    .noCollision(npc, npc.getBoundingBox().move(stand.add(off).subtract(npc.position()))))
                stand = stand.add(off);
        }
        npc.setPos(npc.position().lerp(stand, 0.5));
        if (--face > 0) return;
        hides.leave(p);
        take(p, null);
    }

    // --- places ---

    private void search(ServerPlayer p, Vec3 around) {
        turn(p, State.LOOKS);
        places.clear();
        HideRun hides = Hunts.hiding(p.getUUID());
        if (what.looks() && hides != null)
            HidePlace.near(npc.level(), around, (int) NEAR, hides.what).stream()
                    .limit(3)
                    .forEach(places::add);
        stands = places.isEmpty() ? 60 : 0;
        if (places.isEmpty()) play("look_around");
        else goal = places.get(0).before();
        walks = 0;
        heard = 0;
    }

    private void searches(ServerPlayer p) {
        if (places.isEmpty()) {
            if (--stands <= 0) go(p, HuntWays.next(this, p, what, npc, next));
            return;
        }
        HidePlace h = places.get(0);
        if (stands == 0) {
            if (walk(0.95, CLOSE)) return;
            if (npc.position().distanceTo(goal) > 2.2) {
                after(p); // no way there
                return;
            }
            breaths = 0;
            play("suspicious");
        }
        stands++;
        if (npc.position().subtract(goal).horizontalDistance() > 0.1)
            npc.getMoveControl().setWantedPosition(goal.x, goal.y, goal.z, 0.5);
        npc.getLookControl().setLookAt(h.eye().x, h.eye().y, h.eye().z, 30, 40);
        npc.setYRot(Mth.approachDegrees(npc.getYRot(), h.turn() + 180, 12));
        HideRun hides = Hunts.hiding(p.getUUID());
        boolean mine = hides != null && hides.hidden() && hides.place().pos().equals(h.pos());
        if (mine && hides.breathes() && ++breaths >= HEARD) {
            take(p, hides);
            return;
        }
        if (!mine && stands == STARE / 2 && npc.getRandom().nextInt(3) == 0) Wardrobe.open(npc.level(), h.pos(), true);
        if (stands < STARE) return;
        if (!mine) Wardrobe.open(npc.level(), h.pos(), false);
        after(p);
    }

    private void after(ServerPlayer p) {
        places.remove(0);
        stands = walks = 0;
        npc.stopAnimation();
        if (places.isEmpty()) go(p, HuntWays.next(this, p, what, npc, next));
        else goal = places.get(0).before();
    }

    // --- what is heard and seen of them ---

    private void play(String anim) {
        npc.playAnimation(ResourceLocation.fromNamespaceAndPath("mce", anim), false, 1);
    }

    private void sound(SoundEvent what, float loud, float pitch) {
        HuntSenses.sound(npc, what, loud, pitch);
    }

    List<Vec3> way(ServerPlayer p) {
        return points(p, what.path(), what.anchor());
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void end(ServerPlayer p) {
        release();
    }

    /** The same hunt with other settings: whoever looks goes on from where they are. */
    @Override
    protected void after(OwnRun<Hunted.Hunt> was) {
        HuntRun w = (HuntRun) was;
        if (w.what.npc().equals(what.npc())) begins = w.begins;
    }

    @Override
    protected void gone() {
        release();
        state = State.GOES;
        peace = 60;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("age", age);
    }

    @Override
    protected void load(JsonObject o) {
        age = o.has("age") ? o.get("age").getAsInt() : 0;
    }
}
