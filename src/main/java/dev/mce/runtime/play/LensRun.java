package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Lens;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One kind of thing to look through (D115): the client says when it is raised, here it runs down and finds. */
final class LensRun extends OwnRun<Lens> {
    /** So long something has to be in the view, in steps of {@link #STEP} ticks. */
    private static final int LOOKS = 4, STEP = 4;
    /** This near to the middle of the picture, as a cosine. */
    private static final double MIDDLE = 0.93;

    private final Lens.Full full;
    /** Where the words are; null while their anchor is not there. */
    private final List<JsonObject> places = new ArrayList<>();

    private final Set<Integer> found = new HashSet<>(), placed = new HashSet<>();
    private final List<NpcEntity> guests = new ArrayList<>();
    private final int[] looked;
    /** Of a thing that is none of the mod; its own ones carry it with them. */
    private double left = 1;

    private double now = 1, spent;
    private boolean up;
    private int age, ready;
    /** While the author looks at it in the game: what was in the hand before, and where. */
    private ItemStack lent;

    private int slot;

    LensRun(Lens what) {
        super(what);
        full = what.full();
        looked = new int[what.hidden().size()];
    }

    /** It is before the eyes and shows something. */
    boolean works() {
        return up && now > 0;
    }

    boolean dark() {
        return full.shows() == Lens.Shows.NIGHT;
    }

    double reach() {
        return full.reach();
    }

    boolean hides(ResourceLocation npc) {
        return what.hidden().stream().anyMatch(h -> h.npc().filter(npc::equals).isPresent());
    }

    // --- news ---

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (age == 0 && where.startsWith("mce_try:") && held(p).isEmpty()) lend(p);
        o.addProperty("left", now);
        if (places.isEmpty()) for (var h : what.hidden()) places.add(place(p, h));
        JsonArray at = new JsonArray();
        places.forEach(at::add);
        o.add("places", at);
        return true;
    }

    /** Words are written on the wall ahead of the anchor. */
    private JsonObject place(ServerPlayer p, Lens.Hidden h) {
        JsonObject o = new JsonObject();
        if (h.text().isEmpty()) return o;
        GlassPlace.find(p, h.pos(), h.anchor(), 0, 1, true, 3).ifPresent(g -> {
            Vec3 out = Vec3.atLowerCornerOf(g.look().getNormal()).scale(-0.03);
            o.add("at", json(List.of(g.at().add(out).add(0, 1.5, 0))).get(0));
            o.addProperty("yaw", g.look().toYRot());
        });
        return o;
    }

    private void lend(ServerPlayer p) {
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(what.item()));
        if (s.isEmpty()) return;
        slot = p.getInventory().selected;
        lent = p.getInventory().getItem(slot);
        p.getInventory().setItem(slot, s);
    }

    private ItemStack held(ServerPlayer p) {
        var item = BuiltInRegistries.ITEM.get(what.item());
        if (item == Items.AIR) return ItemStack.EMPTY;
        for (ItemStack s : p.getHandSlots()) if (s.is(item)) return s;
        return ItemStack.EMPTY;
    }

    // --- time ---

    @Override
    protected boolean tick(ServerPlayer p) {
        age++;
        if (ready > 0) ready--;
        if (age % 20 == 1) bring(p);
        ItemStack s = held(p);
        if (s.isEmpty()) {
            up = false;
            return true;
        }
        int was = (int) (now * 50);
        now = Math.max(0, (Lenses.own(s) ? Handlights.left(s) : left) - spent);
        if (up && now > 0) {
            burn(p, s);
            if (age % STEP == 0) finds(p);
        }
        if (was != (int) (now * 50)) say(p);
        return true;
    }

    /** Whoever has a place and is not there yet comes to it once. */
    private void bring(ServerPlayer p) {
        for (int i = 0; i < what.hidden().size(); i++) {
            Lens.Hidden h = what.hidden().get(i);
            if (h.npc().isEmpty() || h.anchor().isEmpty() && h.pos().equals(V3.ZERO) || placed.contains(i)) continue;
            var npcs = MceServices.get().npcs();
            if (npcs.find(p, h.npc().get(), 64).isEmpty()) {
                if (!Guests.may(p)) continue;
                List<Vec3> at = points(p, List.of(h.pos()), h.anchor());
                if (at.isEmpty()) continue;
                Vec3 way = p.position().subtract(at.get(0));
                float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
                NpcEntity npc = Guests.at(p.serverLevel(), h.npc().get(), at.get(0), yaw);
                MceServices.get().progress().world().leaves(npc);
                guests.add(npc);
            }
            placed.add(i);
        }
    }

    private void burn(ServerPlayer p, ItemStack s) {
        if (full.minutes() <= 0) return;
        double part = 1 / (full.minutes() * 1200);
        spent += part;
        now = Math.max(0, now - part);
        if (now > 0 && age % 20 != 0) return;
        keep(s);
        if (now > 0) return;
        sound(p, SoundEvents.LEVER_CLICK, 0.6f);
        say(p);
        Actions.run(p, what.empty(), where);
    }

    private void keep(ItemStack s) {
        if (Lenses.own(s)) s.set(Handlights.LEFT.get(), (float) now);
        else left = now;
        spent = 0;
    }

    private void finds(ServerPlayer p) {
        for (int i = 0; i < looked.length; i++) {
            if (found.contains(i)) continue;
            Lens.Hidden h = what.hidden().get(i);
            Optional<AABB> box = h.npc().isPresent()
                    ? MceServices.get()
                            .npcs()
                            .find(p, h.npc().get(), full.reach())
                            .map(n -> n.getBoundingBox())
                    : i < places.size() && places.get(i).has("at")
                            ? Optional.of(AABB.ofSize(vec(places.get(i).getAsJsonArray("at")), 0.4, 0.4, 0.4))
                            : Optional.empty();
            looked[i] = box.isPresent() && looks(p, box.get()) ? looked[i] + 1 : 0;
            if (looked[i] < LOOKS) continue;
            found.add(i);
            Actions.run(p, h.actions(), where);
        }
    }

    private boolean looks(ServerPlayer p, AABB what) {
        Vec3 way = what.getCenter().subtract(p.getEyePosition());
        double far = way.length();
        return far < full.reach()
                && (far < 1.5 || way.scale(1 / far).dot(p.getLookAngle()) > MIDDLE)
                && Gaze.sees(p, what);
    }

    // --- by hand ---

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        ItemStack s = held(p);
        if (s.isEmpty() || ready > 0 && o.has("fill")) return;
        if (o.has("fill")) {
            fill(p, s);
            return;
        }
        if (!o.has("up")) return;
        up = o.get("up").getAsBoolean();
        if (Lenses.own(s)) s.set(Handlights.LIT.get(), up);
        // the one who looks hears it already
        p.level()
                .playSound(
                        p,
                        p.blockPosition(),
                        up ? SoundEvents.SPYGLASS_USE : SoundEvents.SPYGLASS_STOP_USING,
                        SoundSource.PLAYERS,
                        0.7f,
                        1);
        if (!up) keep(s);
    }

    private void fill(ServerPlayer p, ItemStack s) {
        if (full.fuel().isEmpty() || now > 0.95) return;
        ItemStack more = Handlights.fuel(p, full.fuel().get(), s);
        if (more.isEmpty()) return;
        more.shrink(1);
        now = 1;
        ready = 12;
        keep(s);
        sound(p, SoundEvents.IRON_TRAPDOOR_CLOSE, 1.7f);
        say(p);
    }

    private static void sound(ServerPlayer p, SoundEvent what, float pitch) {
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), what, SoundSource.PLAYERS, 0.7f, pitch);
    }

    private void say(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("item", what.name());
        o.addProperty("left", now);
        MceNetwork.send(p, new PlayPayloads.Told("lens", true, o.toString()));
    }

    @Override
    protected void end(ServerPlayer p) {
        guests.forEach(Guests::leave);
        ItemStack s = held(p);
        if (Lenses.own(s)) s.set(Handlights.LIT.get(), false);
        if (lent != null) p.getInventory().setItem(slot, lent);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("left", left);
        JsonArray all = new JsonArray();
        found.forEach(all::add);
        o.add("found", all);
        JsonArray there = new JsonArray();
        placed.forEach(there::add);
        o.add("placed", there);
    }

    @Override
    protected void load(JsonObject o) {
        left = o.get("left").getAsDouble();
        o.getAsJsonArray("found").forEach(i -> found.add(i.getAsInt()));
        o.getAsJsonArray("placed").forEach(i -> placed.add(i.getAsInt()));
    }
}
