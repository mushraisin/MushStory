package dev.mce.client.scene;

import dev.mce.runtime.net.CarryPayloads;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Players on pieces of the world that fly, turn and walk in a live scene (D276). The client moves its own player, as
 * everywhere in the game: first along with the piece, then by the keys, against the blocks as they are now.
 */
public final class Decks {
    /** The one the changed methods of the game ask. */
    private static Decks now;

    /** Ticks in the air above a piece and still with it: a jump on a ship ends on the ship. */
    private static final int JUMP = 60;
    /** A piece that gets farther in a tick was put elsewhere by the scene. */
    private static final double FAST = 9;

    private final List<Deck> all = new ArrayList<>();
    private Deck ride;
    private boolean stands;
    private int air;
    private double walked, turned = Double.NaN;
    /** Where the piece has brought the player in this tick, before they went anywhere themselves. */
    private Vec3 brought = Vec3.ZERO;

    /** Another player on a piece: where they are in it, and where they were shown last. */
    private static final class Rider {
        int scene;
        String prop;
        Vec3 goes, at, went = Vec3.ZERO;
    }

    private final Map<Integer, Rider> riders = new HashMap<>();
    private Vec3 told;
    private int toldAt;
    private boolean toldOn;

    Decks() {
        now = this;
    }

    // --- what there is ---

    /** Each tick before the player moves. */
    void set(List<Deck> decks) {
        all.clear();
        all.addAll(decks);
        if (ride != null) ride = find(ride.scene, ride.prop).orElse(null);
        if (ride == null) stands = false;
    }

    private Optional<Deck> find(int scene, String prop) {
        return all.stream().filter(d -> d.scene == scene && d.prop.equals(prop)).findFirst();
    }

    public String describe() {
        if (all.isEmpty()) return "";
        if (ride == null) return " decks " + all.size();
        Vec3 in = ride.to.toLocal(Minecraft.getInstance().player.position());
        return (stands ? " stands on " : " jumps on ") + ride.prop + " at %.2f %.3f %.2f".formatted(in.x, in.y, in.z);
    }

    private static boolean free(Player p) {
        return p.isPassenger() || p.isSpectator() || p.noPhysics || p.isSleeping();
    }

    // --- along with it ---

    /** At the beginning of a tick of the player: the piece takes them along. */
    public void carry(LocalPlayer p) {
        if (ride != null) settles = SETTLES;
        if (settles > 0 && settles-- > 0 && !free(p)) rise(p);
        if (all.isEmpty() || free(p)) {
            ride = null;
            stands = false;
            tell(p);
            return;
        }
        if (ride != null) {
            Vec3 was = p.position(), to = ride.to.toWorld(ride.from.toLocal(was)), go = to.subtract(was);
            air = stands ? 0 : air + 1;
            Vec3 in = ride.from.toLocal(was);
            boolean near = ride.room().inflate(3).expandTowards(0, 5, 0).contains(in);
            if (go.lengthSqr() > FAST * FAST || air > JUMP || !near || p.getAbilities().flying) ride = null;
            else if (go.lengthSqr() > 1e-12)
                p.setPos(was.add(Entity.collideBoundingBox(null, go, p.getBoundingBox(), p.level(), List.of())));
        }
        for (Deck d : all) { // it has come into the player from below or from the side
            Deck.Body b = d.body(p.position(), p.getBbWidth(), p.getBbHeight());
            if (!b.box().intersects(d.room()) || !d.hits(b.box())) continue;
            Vec3 out = d.out(b);
            if (out == null) continue;
            p.setPos(p.position().add(d.to.way(out)));
            if (ride == null) ride(d);
        }
        brought = p.position();
        tell(p);
    }

    /**
     * When a piece becomes blocks of the world again, whoever stands on it is a hair inside of them, and the game would
     * push them out to the side.
     */
    private static void rise(LocalPlayer p) {
        AABB box = p.getBoundingBox();
        double low = box.minY, top = low;
        for (var s : p.level().getBlockCollisions(p, box.setMaxY(low + HAIR))) {
            double high = s.max(Direction.Axis.Y);
            if (high - low < HAIR) top = Math.max(top, high);
        }
        if (top > low) p.setPos(p.getX(), top, p.getZ());
    }

    private static final double HAIR = 0.03;
    private static final int SETTLES = 8;
    private int settles;

    private void ride(Deck d) {
        if (ride != d) turned = Double.NaN;
        ride = d;
        air = 0;
    }

    /** Each frame: who stands on something that turns looks along with it. */
    void look(float partial) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || ride == null) {
            turned = Double.NaN;
            return;
        }
        double a = ride.from.yaw(), yaw = a + Mth.wrapDegrees(ride.to.yaw() - a) * partial;
        if (!Double.isNaN(turned)) {
            float d = (float) Mth.wrapDegrees(yaw - turned);
            if (Math.abs(d) < 30) {
                p.setYRot(p.getYRot() + d);
                p.yRotO += d;
                p.yBodyRot += d;
                p.yBodyRotO += d;
                p.yHeadRot += d;
                p.yHeadRotO += d;
            }
        }
        turned = yaw;
    }

    // --- by their own feet ---

    /** @param may how far the blocks of the world let them go; the answer is how far those of the pieces do */
    public static Vec3 collide(Entity who, Vec3 wants, Vec3 may) {
        if (now == null || now.all.isEmpty() || !(who instanceof LocalPlayer p) || free(p)) return may;
        return now.move(p, wants, may);
    }

    private Vec3 move(LocalPlayer p, Vec3 wants, Vec3 may) {
        boolean stood = stands;
        stands = false;
        Vec3 way = may;
        for (Deck d : all) {
            Deck.Body b = d.body(p.position(), p.getBbWidth(), p.getBbHeight());
            if (!b.box().inflate(way.length() / d.to.wide() + 1).intersects(d.room())) continue;
            way = against(d, b, p, wants, way, stood && ride == d);
        }
        return way;
    }

    private Vec3 against(Deck d, Deck.Body b, LocalPlayer p, Vec3 wants, Vec3 way, boolean stood) {
        Direction.Axis up = b.up().getAxis();
        double sign = b.up().getAxisDirection().getStep();
        Vec3 flat = new Vec3(way.x, 0, way.z), go = d.to.back(flat);
        Vec3 got = walk(d, b.box(), up, go);
        boolean wall = blocked(go, got, up);
        if (wall && (stood || p.onGround()) && p.maxUpStep() > 0) {
            double high = p.maxUpStep() / d.to.size().y * sign, rise = d.slide(b.box(), up, high);
            AABB there = Deck.along(b.box(), up, rise);
            Vec3 over = walk(d, there, up, go);
            if (aside(over, up) > aside(got, up) + 1e-6) {
                there = there.move(over);
                got = over.add(Deck.along(up, rise + d.slide(there, up, -high)));
                wall = blocked(go, got, up);
            }
        }
        Vec3 walk = d.to.way(got);
        double long0 = flat.horizontalDistance(), long1 = walk.horizontalDistance();
        if (!wall && long1 > 1e-9) walk = new Vec3(way.x, walk.y * long0 / long1, way.z); // up a slope as fast as on the flat
        AABB here = b.box().move(d.to.back(walk));
        // whoever walks down a slope stays on it
        boolean sticks = stood && wants.y <= 0;
        double probe = sticks ? way.y - 0.35 : way.y, falls = d.to.back(new Vec3(0, probe, 0)).get(up);
        double down = d.slide(here, up, falls), part = Math.abs(falls) < 1e-9 ? 1 : down / falls;
        boolean hit = part < 1 - 1e-6;
        if (hit && probe <= 0) {
            stands = true;
            ride(d);
            steps(d, here, p, walk.horizontalDistance());
        }
        return new Vec3(walk.x, walk.y + (hit ? probe * part : way.y), walk.z);
    }

    /** First up or down, then aside, as the game does it. */
    private static Vec3 walk(Deck d, AABB box, Direction.Axis up, Vec3 go) {
        Vec3 out = Vec3.ZERO;
        Direction.Axis a = up == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        Direction.Axis c = up == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
        boolean turn = Math.abs(go.get(c)) > Math.abs(go.get(a));
        for (Direction.Axis x : new Direction.Axis[] {up, turn ? c : a, turn ? a : c}) {
            Vec3 step = Deck.along(x, d.slide(box, x, go.get(x)));
            box = box.move(step);
            out = out.add(step);
        }
        return out;
    }

    private static double aside(Vec3 v, Direction.Axis up) {
        return v.lengthSqr() - v.get(up) * v.get(up);
    }

    private static boolean blocked(Vec3 go, Vec3 got, Direction.Axis up) {
        for (Direction.Axis a : Direction.Axis.values())
            if (a != up && Math.abs(go.get(a) - got.get(a)) > 1e-6) return true;
        return false;
    }

    private void steps(Deck d, AABB box, LocalPlayer p, double far) {
        walked += far;
        if (walked < 1.7 || p.isCrouching()) return;
        walked = 0;
        Vec3 c = box.getCenter();
        BlockPos under = BlockPos.containing(c.x, box.minY - 0.2, c.z);
        BlockState s = d.state(under);
        if (s == null) return;
        var sound = s.getSoundType(p.level(), under, p);
        p.playSound(sound.getStepSound(), sound.getVolume() * 0.15f, sound.getPitch());
    }

    /** Sneaking stops at the edge of a piece, too. */
    public static boolean under(Player who, double x, double z, float deep) {
        if (now == null || now.all.isEmpty() || !(who instanceof LocalPlayer p)) return false;
        for (Deck d : now.all) {
            Deck.Body b = d.body(p.position().add(x, 0, z), p.getBbWidth(), p.getBbHeight());
            double want = d.to.back(new Vec3(0, -deep - 0.01, 0)).get(b.up().getAxis());
            if (Math.abs(d.slide(b.box(), b.up().getAxis(), want)) < Math.abs(want) - 1e-6) return true;
        }
        return false;
    }

    public static boolean rides(Entity who) {
        if (now == null) return false;
        return who instanceof LocalPlayer ? now.ride != null : now.riders.containsKey(who.getId());
    }

    /** How they went on their own feet in this tick, without the way of the piece under them. */
    public static Vec3 went(Entity who) {
        if (now != null && now.ride != null && who instanceof LocalPlayer) return who.position().subtract(now.brought);
        Rider r = now == null ? null : now.riders.get(who.getId());
        return r == null ? who.position().subtract(who.xo, who.yo, who.zo) : r.went;
    }

    // --- the others ---

    private void tell(LocalPlayer p) {
        toldAt++;
        if (ride == null) {
            if (toldOn) PacketDistributor.sendToServer(new CarryPayloads.Aboard(0, toldScene, "", 0, 0, 0));
            toldOn = false;
            return;
        }
        Vec3 at = ride.to.toLocal(p.position());
        if (toldOn && toldAt < (told.distanceToSqr(at) > 1e-4 ? 2 : 20)) return;
        toldOn = true;
        toldAt = 0;
        told = at;
        toldScene = ride.scene;
        PacketDistributor.sendToServer(new CarryPayloads.Aboard(0, ride.scene, ride.prop, at.x, at.y, at.z));
    }

    private int toldScene;

    public void onAboard(CarryPayloads.Aboard a) {
        if (a.prop().isEmpty()) {
            riders.remove(a.who());
            return;
        }
        Vec3 at = new Vec3(a.x(), a.y(), a.z());
        Rider r = riders.computeIfAbsent(a.who(), x -> new Rider());
        if (r.at == null || r.scene != a.scene() || !a.prop().equals(r.prop) || r.at.distanceToSqr(at) > 36) r.at = at;
        r.scene = a.scene();
        r.prop = a.prop();
        r.goes = at;
    }

    /** After the others have moved as the server says: on a piece they are where they stand in it. */
    public void place() {
        var level = Minecraft.getInstance().level;
        if (riders.isEmpty() || level == null) return;
        riders.entrySet().removeIf(e -> level.getEntity(e.getKey()) == null && e.getValue().at == null);
        riders.forEach((id, r) -> {
            Entity e = level.getEntity(id);
            Deck d = find(r.scene, r.prop).orElse(null);
            if (e == null || d == null) return;
            Vec3 step = r.goes.subtract(r.at).scale(0.5);
            r.at = r.at.add(step);
            r.went = d.to.way(step);
            Vec3 w = d.to.toWorld(r.at);
            if (e.position().distanceToSqr(w) < 64 * 64) e.setPos(w);
        });
    }

    void clear() {
        set(List.of());
        riders.clear();
        ride = null;
        toldOn = false;
    }
}
