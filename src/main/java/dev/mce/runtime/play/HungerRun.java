package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Hunger;
import dev.mce.runtime.story.StoryPause;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** How full the player is and how their health comes back (D100), instead of what the game does with food. */
public final class HungerRun extends OwnRun<Hunger> implements Measured {
    public static final TagKey<Item> HOT =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("mce", "hot_meals"));
    private static final ResourceLocation MOD = ResourceLocation.fromNamespaceAndPath("mce", "hunger"),
            MEAL = ResourceLocation.fromNamespaceAndPath("mce", "meal");

    public static final int FULL = 20;
    /** Below these the body feels it, of {@link #FULL}. */
    public static final double HUNGRY = 7, WEAK = 3;

    private static final int DAY = 24000;
    /** What the game takes for a run or a blow counts this much of it. */
    private static final double WORK = 0.12;
    /** A meal keeps warm for so long; after a blow nobody recovers for so long; in ticks. */
    private static final int WARM = 3600, SHAKEN = 200;
    /** Who has not moved for so long rests. */
    private static final int REST = 160;

    private static final float SAFE = 6;
    /** How many of the last meals are remembered, and what the same one is worth the second time and later. */
    private static final int MEALS = 6;

    private static final double[] WORTH = {1, 0.8, 0.6, 0.45, 0.35};

    private final Deque<ResourceLocation> meals = new ArrayDeque<>();
    /** What the last meals still give: until when, in ticks, and what it was. */
    private record Fed(int left, ResourceLocation of) {}

    private final Map<MealKind, Fed> fed = new EnumMap<>(MealKind.class);
    /** What is missing until the next point of food is gone, 0 to 1. */
    private double used, healed;

    private int warm, shaken, still, age, food = -1;
    private float saturation, health = -1;
    private Vec3 stood = Vec3.ZERO;
    private boolean starved, felt;
    private String said = "";

    HungerRun(Hunger what) {
        super(what);
    }

    /** Whether the food of the game itself does nothing for this player. */
    public static boolean rules(ServerPlayer p) {
        return MceServices.get().progress().own("hunger").of(p.getUUID(), "") instanceof HungerRun r && r.what.on();
    }

    @Override
    public int level(String what) {
        return (int) Math.round(Math.max(0, food - used) * 100 / FULL);
    }

    @Override
    protected boolean again(Hunger now) {
        if (now.add() == 0 || !what.on() || told == null) return false;
        add(told, now.add());
        return true;
    }

    @Override
    protected void after(OwnRun<Hunger> was) {
        HungerRun w = (HungerRun) was;
        meals.addAll(w.meals);
        used = w.used;
        warm = w.warm;
        fed.putAll(w.fed);
    }

    /** What the food in the stomach gives of this, in percent. */
    static int meal(ServerPlayer p, String gift) {
        if (!(MceServices.get().progress().own("hunger").of(p.getUUID(), "") instanceof HungerRun r)) return 0;
        if (!r.what.on() || !r.what.gives()) return 0;
        for (MealKind k : r.fed.keySet()) if (k.gives.equals(gift)) return k.much;
        return 0;
    }

    private void add(ServerPlayer p, double percent) {
        var f = p.getFoodData();
        f.setFoodLevel((int) Math.clamp(Math.round(f.getFoodLevel() + percent * FULL / 100), 0, FULL));
        f.setSaturation(Math.min(f.getSaturationLevel(), f.getFoodLevel()));
        food = f.getFoodLevel();
        used = 0;
        say(p);
    }

    // --- what the client knows ---

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (first && age == 0 && what.add() != 0) add(p, what.add());
        said = "";
        return true;
    }

    private void say(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("full", level(""));
        o.addProperty("warm", warm / 20);
        o.addProperty("mends", what.on() && what.heal() > 0 && mends(p));
        JsonArray all = new JsonArray();
        if (what.varied()) meals.forEach(m -> all.add(m.toString()));
        o.add("meals", all);
        JsonArray gives = new JsonArray();
        fed.forEach((k, f) -> {
            JsonObject one = new JsonObject();
            one.addProperty("item", f.of.toString());
            one.addProperty("left", Math.ceil(f.left * 8.0 / (k.minutes * 1200)) / 8);
            gives.add(one);
        });
        o.add("gives", gives);
        String now = o.toString();
        if (now.equals(said)) return;
        said = now;
        MceNetwork.send(p, new PlayPayloads.Told("hunger", true, now));
    }

    // --- every tick ---

    @Override
    protected boolean tick(ServerPlayer p) {
        if (!what.on() || StoryPause.on(p.getUUID()) && !p.isDeadOrDying()) return true;
        age++;
        var f = p.getFoodData();
        if (food < 0 || p.isDeadOrDying()) {
            food = f.getFoodLevel();
            saturation = f.getSaturationLevel();
            health = p.getHealth();
            if (p.isDeadOrDying()) starved = false;
            return true;
        }
        if (!p.getAbilities().invulnerable) {
            hungry(p);
            recover(p);
        }
        food = f.getFoodLevel();
        saturation = f.getSaturationLevel();
        health = p.getHealth();
        if (warm > 0) warm--;
        digest(p);
        if (age % 10 == 0) {
            weak(p, food < WEAK);
            strong(p, Attributes.ATTACK_DAMAGE, meal(p, "power"));
            strong(p, Attributes.MOVEMENT_SPEED, meal(p, "speed"));
            feels(p);
            say(p);
        }
        return true;
    }

    private void hungry(ServerPlayer p) {
        var f = p.getFoodData();
        double worked = f.getExhaustionLevel();
        f.setExhaustion(0);
        if (what.days() == 0) return;
        double pace = 3 / what.days(); // work is as hard as the rules are
        used += (FULL / (what.days() * DAY) + worked / 4 * WORK * pace) / (1 + GrowRun.more(p, "hunger"));
        if (p.hasEffect(MobEffects.HUNGER)) used += 0.002;
        while (used >= 1) {
            used--;
            if (f.getSaturationLevel() >= 1) f.setSaturation(f.getSaturationLevel() - 1);
            else f.setFoodLevel(Math.max(0, f.getFoodLevel() - 1));
        }
        if (f.getFoodLevel() > 0) {
            starved = false;
            return;
        }
        used = 0;
        if (what.harm() && age % 400 == 0 && p.getHealth() > SAFE)
            p.hurt(p.damageSources().starve(), 1);
        if (starved) return;
        starved = true;
        Actions.run(p, what.empty(), where);
    }

    /** Nothing hurts any more, there is something in the stomach and nobody strikes. */
    private boolean mends(ServerPlayer p) {
        return p.getHealth() < p.getMaxHealth()
                && shaken == 0
                && p.getFoodData().getFoodLevel() >= WEAK
                && !hurt(p);
    }

    private static boolean hurt(ServerPlayer p) {
        return MceServices.get().progress().own("wounds").of(p.getUUID(), "") instanceof WoundsRun w && w.open();
    }

    private void recover(ServerPlayer p) {
        if (p.getHealth() < health) shaken = SHAKEN;
        else if (shaken > 0) shaken--;
        still = p.position().distanceToSqr(stood) < 0.0004 ? still + 1 : 0;
        stood = p.position();
        if (what.heal() == 0 || !mends(p)) return;
        double pace = 1 + GrowRun.more(p, "recover");
        if (warm > 0) pace += 1;
        if (still > REST || p.isSleeping()) pace += 1;
        healed += pace / (what.heal() * 20);
        if (healed < 1) return;
        healed = 0;
        p.heal(1);
    }

    private static void weak(ServerPlayer p, boolean on) {
        for (var what : java.util.List.of(Attributes.MOVEMENT_SPEED, Attributes.BLOCK_BREAK_SPEED)) {
            var a = p.getAttribute(what);
            if (a == null || a.hasModifier(MOD) == on) continue;
            if (on)
                a.addTransientModifier(
                        new AttributeModifier(MOD, -0.15, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            else a.removeModifier(MOD);
        }
    }

    private void digest(ServerPlayer p) {
        fed.replaceAll((k, f) -> new Fed(f.left - 1, f.of));
        boolean fish = fed.containsKey(MealKind.FISH);
        fed.values().removeIf(f -> f.left <= 0);
        if (fish && !fed.containsKey(MealKind.FISH)) focus(p);
    }

    /** The client is told how long it can concentrate. */
    private static void focus(ServerPlayer p) {
        MceServices.get().progress().own("focus").again(p);
    }

    /** The stomach says so once, and again after a meal. */
    private void feels(ServerPlayer p) {
        boolean now = food < HUNGRY;
        if (now == felt) return;
        felt = now;
        if (!now) return;
        MceNetwork.send(p, new PlayPayloads.Told("hunger", true, "{\"growls\":true}"));
        Actions.run(p, what.hungry(), where);
    }

    private static void strong(
            ServerPlayer p,
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what,
            int much) {
        var a = p.getAttribute(what);
        if (a == null || a.hasModifier(MEAL) == much > 0) return;
        if (much == 0) a.removeModifier(MEAL);
        else
            a.addTransientModifier(
                    new AttributeModifier(MEAL, much / 100.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    // --- meals ---

    /** How much of its worth the next one of these has; {@code meals} are the last ones. */
    public static double worth(Iterable<ResourceLocation> meals, ResourceLocation food) {
        int same = 0;
        for (ResourceLocation m : meals) if (m.equals(food)) same++;
        return WORTH[Math.min(same, WORTH.length - 1)];
    }

    /** Something has been eaten, the game has already counted it in full. */
    void onEaten(ServerPlayer p, ItemStack of) {
        var is = of.getFoodProperties(p);
        if (!what.on() || is == null || food < 0) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(of.getItem());
        double worth = what.varied() ? worth(meals, id) : 1;
        var f = p.getFoodData();
        f.setFoodLevel(Math.min(FULL, food + (int) Math.max(1, Math.round(is.nutrition() * worth))));
        f.setSaturation(Math.min(f.getFoodLevel(), saturation + (float) (is.saturation() * worth)));
        if (what.warm() && of.is(HOT)) warm = WARM;
        if (what.gives())
            MealKind.of(of).ifPresent(k -> {
                if (fed.put(k, new Fed(k.minutes * 1200, id)) == null && k == MealKind.FISH) focus(p);
            });
        meals.addLast(id);
        if (meals.size() > MEALS) meals.removeFirst();
        used = 0;
        say(p);
    }

    @Override
    protected void end(ServerPlayer p) {
        weak(p, false);
        strong(p, Attributes.ATTACK_DAMAGE, 0);
        strong(p, Attributes.MOVEMENT_SPEED, 0);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("used", used);
        o.addProperty("warm", warm);
        o.addProperty("felt", felt);
        JsonObject gives = new JsonObject();
        fed.forEach((k, f) -> gives.addProperty(k.id, f.left + " " + f.of));
        o.add("fed", gives);
        JsonArray all = new JsonArray();
        meals.forEach(m -> all.add(m.toString()));
        o.add("meals", all);
    }

    @Override
    protected void load(JsonObject o) {
        age = 1;
        used = o.get("used").getAsDouble();
        warm = o.get("warm").getAsInt();
        felt = o.has("felt") && o.get("felt").getAsBoolean();
        if (o.has("fed"))
            for (MealKind k : MealKind.values()) {
                if (!o.getAsJsonObject("fed").has(k.id)) continue;
                String[] f = o.getAsJsonObject("fed").get(k.id).getAsString().split(" ");
                fed.put(k, new Fed(Integer.parseInt(f[0]), ResourceLocation.parse(f[1])));
            }
        o.getAsJsonArray("meals").forEach(m -> meals.add(ResourceLocation.parse(m.getAsString())));
    }
}
