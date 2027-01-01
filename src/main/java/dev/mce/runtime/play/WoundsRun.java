package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Wounds;
import dev.mce.data.model.Wounds.Cloth;
import dev.mce.data.model.Wounds.Cure;
import dev.mce.data.model.Wounds.Kind;
import dev.mce.data.model.Wounds.Part;
import dev.mce.runtime.story.StoryPause;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.joml.Vector3f;

/** Which parts of a player are hurt and what comes of it (D96). */
public final class WoundsRun extends OwnRun<Wounds> implements Measured {
    private static final ResourceLocation MOD = ResourceLocation.fromNamespaceAndPath("mce", "wounds");
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.55f, 0.06f, 0.07f), 0.8f);
    /** How long a bandage stays after the wound is gone; in ticks. */
    private static final int WEARS = 2400;
    /** Bleeding never takes the last hearts. */
    private static final float SAFE = 6;

    private final Random random = new Random();
    /** Damage of less than this leaves no wound; a burn needs it in {@link #HEATS} ticks. */
    private static final float LEAST = 3;

    private static final int HEATS = 60;
    /** After a wound blows leave none for so long, in ticks, unless they are as hard as this. */
    private static final int SPARED = 240;

    private static final float HARD = 9;

    /** A part of the body. */
    private static final class Spot {
        /** How bad it is, and how much of it only a medicine holds back. */
        int level, held;
        /** Ticks: what is seen of the medicine, until the wound opens, since it was hurt. */
        int dressed, holds, mends;

        boolean clean;
        Kind kind = Kind.CUT;
        Cloth cloth = Cloth.NONE;

        boolean open() {
            return level + held > 0;
        }

        void well() {
            level = held = dressed = holds = mends = 0;
            clean = false;
            cloth = Cloth.NONE;
        }
    }

    private Spot[] all = Part.EACH.stream().map(p -> new Spot()).toArray(Spot[]::new);
    private int age, cared, numb, spared, hotAt = -HEATS;
    private float hot;

    WoundsRun(Wounds what) {
        super(what);
    }

    private boolean tried() {
        return where.startsWith("mce_try:");
    }

    /** New rules, but the wounds are the same. */
    @Override
    protected void after(OwnRun<Wounds> was) {
        all = ((WoundsRun) was).all;
        numb = ((WoundsRun) was).numb;
    }

    @Override
    protected boolean again(Wounds now) {
        if (!now.once() || !what.on()) return false;
        change(now);
        return true;
    }

    private void change(Wounds by) {
        for (int i = 0; i < all.length; i++) {
            Part p = Part.EACH.get(i);
            if (by.heal().isPresent() && by.heal().get().has(p)) all[i].well();
            if (by.hurt().isPresent() && by.hurt().get().has(p)) wound(p, by.power(), by.kind());
        }
        told = null;
    }

    /** Something is not treated yet. */
    /** For those who look at the player. */
    public static boolean hurt(ServerPlayer p) {
        return MceServices.get().progress().own("wounds").of(p.getUUID(), "") instanceof WoundsRun r && r.open();
    }

    boolean open() {
        for (Spot s : all) if (s.open()) return true;
        return false;
    }

    private Spot of(Part a) {
        return all[Part.EACH.indexOf(a)];
    }

    /** A worse wound of another kind takes the place of a lighter one. */
    private void wound(Part a, int power, Kind kind) {
        Spot s = of(a);
        int was = s.level + s.held;
        if (was == 0 || power >= was) s.kind = kind;
        s.well();
        s.level = Math.min(Wounds.WORST, was + power);
    }

    @Override
    public int level(String what) {
        int most = 0;
        for (int i = 0; i < all.length; i++)
            if (what.isEmpty() || Part.EACH.get(i).id.equals(what)) most = Math.max(most, all[i].level);
        return most;
    }

    // --- what the clients know ---

    private JsonObject state(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("who", p.getStringUUID());
        o.addProperty("quick", 1 + GrowRun.more(p, "care"));
        JsonArray parts = new JsonArray();
        for (Spot s : all) {
            JsonArray a = new JsonArray();
            a.add(s.level);
            a.add(s.held);
            a.add(s.kind.ordinal());
            a.add(s.dressed > 0 ? s.cloth.ordinal() : 0);
            a.add(s.holds);
            a.add(s.clean ? 1 : 0);
            parts.add(a);
        }
        o.add("parts", parts);
        o.addProperty("numb", numb);
        return o;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (!what.on()) return true;
        if (age == 0 && what.once()) change(what);
        if (age == 0 && tried() && !what.once()) {
            wound(Part.LEG_RIGHT, 3, Kind.BROKEN);
            wound(Part.ARM_LEFT, 2, Kind.BURN);
            wound(Part.HEAD, 2, Kind.CUT);
        }
        state(p).entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
        if (tried()) o.addProperty("try", true);
        news(p);
        return true;
    }

    private void news(ServerPlayer p) {
        show(p, "wounds", true, state(p));
        effects(p);
    }

    @Override
    protected void seen(ServerPlayer p, ServerPlayer by) {
        MceNetwork.send(by, new PlayPayloads.Told("wounds", true, state(p).toString()));
    }

    // --- what comes of it ---

    private int bad(Part a) {
        return numb > 0 ? 0 : of(a).level;
    }

    private void effects(ServerPlayer p) {
        // a broken leg hinders more than a scratch
        double legs = 0;
        for (Part a : List.of(Part.LEG_RIGHT, Part.LEG_LEFT)) legs += bad(a) * (of(a).kind == Kind.BROKEN ? 0.14 : 0.1);
        set(p, Attributes.MOVEMENT_SPEED, -Math.min(0.5, legs));
        set(p, Attributes.ATTACK_DAMAGE, -Math.min(0.75, 0.15 * (bad(Part.ARM_RIGHT) + bad(Part.ARM_LEFT))));
    }

    private static void set(ServerPlayer p, Holder<Attribute> what, double by) {
        var a = p.getAttribute(what);
        if (a == null) return;
        AttributeModifier now = a.getModifier(MOD);
        if (now == null ? by == 0 : now.amount() == by) return;
        a.removeModifier(MOD);
        if (by != 0)
            a.addTransientModifier(new AttributeModifier(MOD, by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (!what.on() || StoryPause.on(p.getUUID())) return true;
        age++;
        if (p.isDeadOrDying()) { // a new life begins well
            for (Spot s : all) s.well();
            numb = 0;
            return true;
        }
        boolean news = numb > 0 && --numb == 0;
        double mend = mend(p);
        for (Spot s : all) {
            if (s.dressed > 0 && --s.dressed == 0) news = true;
            if (s.holds > 0 && --s.holds == 0) { // what held it has come off
                s.level = Math.min(Wounds.WORST, s.level + s.held);
                s.held = s.dressed = s.mends = 0;
                news = true;
            }
            if (s.level == 0 || mend == 0 || ++s.mends < mend * 20) continue;
            s.level--;
            s.mends = 0;
            news = true;
        }
        if (age % 20 == 0) effects(p);
        bleed(p);
        if (news) news(p);
        return true;
    }

    /** Seconds for one step; a skill makes wounds heal also where the story does not (D109). */
    private double mend(ServerPlayer p) {
        double more = GrowRun.more(p, "mend");
        return more <= 0 ? what.mend() : (what.mend() == 0 ? 240 : what.mend()) / (1 + more);
    }

    /** A bad cut bleeds, one of the body most of all; what is broken or burnt does not. */
    private void bleed(ServerPlayer p) {
        int much = 0;
        for (Part a : Part.EACH) {
            Spot s = of(a);
            if (s.kind == Kind.CUT) much += a == Part.BODY ? s.level * 2 : Math.max(0, s.level - 1);
        }
        if (much == 0 || age % Math.max(30, 320 / much) != 0 || busy(p)) return;
        p.serverLevel().sendParticles(BLOOD, p.getX(), p.getY(0.6), p.getZ(), 3 * much, 0.15, 0.1, 0.15, 0);
        if (p.getHealth() > SAFE && !p.getAbilities().invulnerable) p.setHealth(p.getHealth() - 1);
    }

    /** Fire and thorns take a little again and again: together it makes one wound. */
    private void slowly(ServerPlayer p, DamageSource by, float much, Kind kind) {
        hot = age - hotAt > HEATS ? much : hot + much;
        hotAt = age;
        double needs = LEAST / Math.max(0.1, what.chance());
        if (hot < needs) return;
        wound(Harm.slowly(by, random), kind == Kind.BURN && hot >= 2 * needs ? 2 : 1, kind);
        hot = 0;
        hurtNow(p);
    }

    /** Asked by {@link PlayEvents} after every harm. */
    void onHarm(ServerPlayer p, DamageSource by, float much) {
        if (!what.on() || much <= 0 || p.isDeadOrDying()) return;
        var rule = Harm.rule(by, what);
        Kind slow = Harm.slow(by);
        if (slow != null && rule.isEmpty()) {
            if (slow == Kind.BURN ? what.burns() : what.hits()) slowly(p, by, much, slow);
            return;
        }
        if (age < spared && much < HARD) return; // not one wound after the other in the same fight
        var hits = rule.map(r -> Harm.of(p, by, r, random)).orElseGet(() -> Harm.of(p, by, much, what, random));
        if (hits.isEmpty()) return;
        hits.forEach(h -> wound(h.part(), h.power(), h.kind()));
        spared = age + SPARED;
        hurtNow(p);
    }

    private void hurtNow(ServerPlayer p) {
        MedicineItems.teach(p); // now they know what to make
        news(p);
    }

    /** A night in bed makes every wound one step lighter. */
    void onSlept(ServerPlayer p) {
        for (Spot s : all) if (s.level > 0) s.level--;
        news(p);
    }

    // --- medicines ---

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        Cure c = what.with(ResourceLocation.parse(o.get("item").getAsString())).orElse(null);
        if (c == null || age - cared < c.seconds() * 11 / (1 + GrowRun.more(p, "care")) - 5)
            return; // a quick hand needs half of the time
        Part part =
                c.taken() || !o.has("part") ? null : Part.EACH.get(o.get("part").getAsInt());
        if (part == null ? !c.taken() : !of(part).open() || !c.fits(part, of(part).kind)) return;
        if (!tried() && !Doctor.spend(p, c.item())) return;
        cared = age;
        give(p, c, part);
    }

    /** @param on null when it is taken */
    void give(ServerPlayer p, Cure c, Part on) {
        boolean ill = hurt();
        Spot s = on == null ? worst(c) : of(on);
        if (s != null) {
            treat(s, c, 1 + GrowRun.more(p, "dressing"));
            GrowDeeds.did(p, dev.mce.data.model.Deed.Does.TREAT, null, 1);
        }
        if (c.numb()) numb = Math.max(numb, (int) (c.time() * 20));
        Doctor.give(p, c, where);
        news(p);
        if (ill && !hurt()) Actions.run(p, what.healed(), where);
    }

    private boolean hurt() {
        return Arrays.stream(all).anyMatch(Spot::open);
    }

    /** What is taken helps where it is worst. */
    private Spot worst(Cure c) {
        if (c.power() == 0) return null;
        return Part.EACH.stream()
                .filter(a -> of(a).open() && c.fits(a, of(a).kind))
                .map(this::of)
                .max(Comparator.comparingInt(s -> s.level + s.held))
                .orElse(null);
    }

    private static void treat(Spot s, Cure c, double longer) {
        int was = s.level + s.held, power = c.power() == 0 ? 0 : c.power() + (s.clean ? 1 : 0);
        boolean stays = c.lasts() == 0 || s.clean;
        if (power > 0) {
            s.level = Math.max(0, was - power);
            s.held = stays ? 0 : was - s.level;
            s.holds = stays ? 0 : (int) (c.lasts() * 20 * longer);
            s.mends = 0;
        }
        if (c.clean()) s.clean = true;
        if (c.cloth() == Cloth.NONE) return;
        s.cloth = c.cloth();
        s.dressed = stays ? WEARS : s.holds;
    }

    @Override
    protected void end(ServerPlayer p) {
        Spot[] was = all; // new rules may take them over, see after
        all = new Spot[was.length];
        java.util.Arrays.setAll(all, i -> new Spot());
        effects(p);
        show(p, "wounds", false, state(p));
        all = was;
    }

    @Override
    protected void save(JsonObject o) {
        for (int i = 0; i < all.length; i++) {
            Spot s = all[i];
            if (!s.open()) continue;
            o.addProperty(Part.EACH.get(i).id, s.level + s.held); // a tourniquet does not outlast the night
            o.addProperty(Part.EACH.get(i).id + "_kind", s.kind.ordinal());
        }
    }

    @Override
    protected void load(JsonObject o) {
        for (int i = 0; i < all.length; i++) {
            String id = Part.EACH.get(i).id;
            all[i].level = o.has(id) ? o.get(id).getAsInt() : 0;
            if (o.has(id + "_kind"))
                all[i].kind = Kind.values()[o.get(id + "_kind").getAsInt()];
        }
        age = 1; // it is not hurt once more
    }
}
