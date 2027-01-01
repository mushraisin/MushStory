package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Grow;
import dev.mce.data.model.Hero;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The skills of a player and the memories in them (D109), which fade while they play (D130). */
public final class GrowRun extends OwnRun<Grow.Skills> implements Measured {
    /** What is left of a memory, and how much it still gives. */
    private static final double[][] FRESH = {{0.5, 1}, {0.2, 0.7}, {0, 0.4}};

    /** Memories of the story last so many times longer; who does nothing for so long does not grow older. */
    private static final int STORY = 3, RESTS = 1200, STEP = 40;

    private final Grow.Skills whole;
    /** By the skill: the texts of the memories in it, null where there is none. */
    private final Map<String, String[]> put = new HashMap<>();
    /** Skills whose first memory has already been told to the story. */
    private final Set<String> begun = new HashSet<>();
    /** All that is given now, by its name. */
    private final Map<String, Double> gives = new HashMap<>();

    final GrowDeeds deeds;
    private boolean open, other;
    private int age, still, rest;
    private Vec3 stood = Vec3.ZERO;
    private float looked;

    GrowRun(Grow.Skills what) {
        super(what);
        whole = what.whole();
        deeds = new GrowDeeds(whole);
    }

    static Optional<GrowRun> of(UUID who) {
        return MceServices.get().progress().own("growth").of(who, "") instanceof GrowRun r
                ? Optional.of(r)
                : Optional.empty();
    }

    /** How much more of something the player has by their skills and what they have eaten: 0.3 is 30 percent. */
    public static double more(ServerPlayer p, String what) {
        return (many(p, what) + HungerRun.meal(p, what) + RoleGifts.many(p, what)) / 100;
    }

    /** The same as it is written; asked before this run has begun it is right too. */
    static double many(ServerPlayer p, String what) {
        return of(p.getUUID())
                .map(r -> (r.told == null ? r.counted(p) : r.gives).getOrDefault(what, 0.0))
                .orElse(0.0);
    }

    /** The colour of a kind of memories, also for somebody without skills. */
    static int color(ServerPlayer p, String kind) {
        List<Grow.Kind> all = of(p.getUUID()).map(r -> r.whole.kinds()).orElse(dev.mce.data.model.GrowUsual.KINDS);
        return all.stream()
                .filter(k -> k.id().equals(kind))
                .findFirst()
                .orElse(all.getFirst())
                .color();
    }

    @Override
    protected void after(OwnRun<Grow.Skills> was) {
        GrowRun w = (GrowRun) was;
        w.put.forEach((id, all) -> skill(id).ifPresent(s -> put.put(id, Arrays.copyOf(all, s.holds()))));
        begun.addAll(w.begun);
        deeds.take(w.deeds);
        rest = w.rest;
    }

    // --- what is in it ---

    private Optional<Grow.Skill> skill(String id) {
        return whole.skills().stream().filter(s -> s.id().equals(id)).findFirst();
    }

    private String[] in(Grow.Skill s) {
        return put.computeIfAbsent(s.id(), x -> new String[s.holds()]);
    }

    /** The kinds of all memories of the player that can be used here. */
    private Map<String, String> memories(UUID who) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        for (MomentRun m : MomentRun.of(who))
            if (!m.spent)
                m.what.kind()
                        .filter(k -> whole.kinds().stream().anyMatch(x -> x.id().equals(k)))
                        .ifPresent(k -> out.put(m.what.text(), k));
        return out;
    }

    @Override
    public int level(String what) {
        String[] part = what.split("/", 2);
        String[] all = put.get(part[0]);
        if (all == null) return 0;
        Map<String, String> kinds = told == null ? Map.of() : memories(told.getUUID());
        return (int) Arrays.stream(all)
                .filter(t -> t != null && (part.length < 2 || part[1].equals(kinds.get(t))))
                .count();
    }

    /** In ticks, 0: it never fades. */
    private int lasts(MomentRun m) {
        return m.what.lasts().orElse(what.fades() * (deeds.mine(m.what.text()) ? 1 : STORY)) * 1200;
    }

    /** From 1 to 0. */
    private double left(MomentRun m) {
        int lasts = lasts(m);
        return lasts == 0 ? 1 : Math.max(0, 1 - (double) m.lived / lasts);
    }

    /** What a memory gives, 0 to 1. */
    static double fresh(double left) {
        for (double[] f : FRESH) if (left > f[0]) return f[1];
        return FRESH[FRESH.length - 1][1];
    }

    /** Another character is played now: the skills are the player's own and rest meanwhile (D259). */
    boolean rests(ServerPlayer p) {
        return !what.others() && !RoleBook.who(p).equals(Hero.ME);
    }

    private Map<String, Double> counted(ServerPlayer p) {
        if (rests(p)) return Map.of();
        Map<String, String> kinds = memories(p.getUUID());
        Map<String, Double> strong = new HashMap<>(), now = new HashMap<>();
        for (MomentRun m : MomentRun.of(p.getUUID())) strong.put(m.what.text(), fresh(left(m)));
        for (Grow.Skill s : whole.skills()) {
            String[] all = in(s);
            Map<String, List<Double>> has = new HashMap<>(); // by the kind
            for (int i = 0; i < all.length; i++) {
                String kind = all[i] == null ? null : kinds.get(all[i]);
                if (kind == null) all[i] = null; // it has faded, or the story has made them forget it
                else has.computeIfAbsent(kind, k -> new ArrayList<>()).add(strong.get(all[i]));
            }
            for (Grow.Gift g : s.gives()) {
                double much = times(g, has);
                if (much > 0) now.merge(g.what(), g.much() * much, Double::sum);
            }
        }
        return now;
    }

    /** How many times a skill gives this; a pair is as strong as the weaker of the two. */
    private static double times(Grow.Gift g, Map<String, List<Double>> has) {
        List<Double> mine = g.kind()
                .map(k -> has.getOrDefault(k, List.of()))
                .orElseGet(() -> has.values().stream().flatMap(List::stream).toList());
        if (g.with().isEmpty())
            return mine.stream().mapToDouble(Double::doubleValue).sum();
        List<Double> other = has.getOrDefault(g.with().get(), List.of());
        if (g.kind().equals(g.with()))
            return mine.size() < 2 ? 0 : mine.stream().sorted().toList().get(mine.size() - 2);
        if (mine.isEmpty() || other.isEmpty()) return 0;
        return Math.min(java.util.Collections.max(mine), java.util.Collections.max(other));
    }

    private void count(ServerPlayer p) {
        Map<String, Double> now = counted(p);
        if (now.equals(gives)) return;
        GrowGifts.change(p, GrowGifts.MOD, gives, now);
        for (String part : List.of("focus", "climb", "bag", "wounds"))
            MceServices.get().progress().own(part).again(p);
    }

    /** Health now, and what it was before the player left. */
    private float life, was;

    /** Whether the last gift of life is long enough ago; if so it is taken now. */
    boolean rested(int ticks) {
        if (rest > 0) return false;
        rest = ticks;
        return true;
    }

    /** A word on the screen. */
    void news(ServerPlayer p, String of) {
        JsonObject o = new JsonObject();
        o.addProperty("news", of);
        send(p, o);
    }

    // --- the window ---

    boolean isOpen() {
        return open;
    }

    private static boolean fire(BlockState s) {
        return s.is(BlockTags.CAMPFIRES) && s.getValue(CampfireBlock.LIT);
    }

    /** At the block made for it; false where there is nothing to see for this player. */
    static boolean onPlace(ServerPlayer p) {
        var r = of(p.getUUID());
        if (r.isEmpty() || r.get().what.where() == Grow.Where.STORY) return false;
        r.get().asked(p);
        return true;
    }

    /** With an empty hand at a campfire, where the author allows it. */
    static boolean onFire(ServerPlayer p, BlockPos at) {
        var r = of(p.getUUID());
        if (r.isEmpty() || r.get().what.where() != Grow.Where.FIRE) return false;
        if (!p.getMainHandItem().isEmpty()
                || p.isShiftKeyDown()
                || !fire(p.level().getBlockState(at))) return false;
        r.get().asked(p);
        return true;
    }

    /** The window, or a word why it stays closed. */
    private void asked(ServerPlayer p) {
        if (rests(p)) p.displayClientMessage(Component.translatable("mce.play.growth.others"), true);
        else open(p);
    }

    private boolean may(ServerPlayer p) {
        if (rests(p)) return false;
        if (open) return true;
        return what.where() == Grow.Where.FIRE
                && BlockPos.findClosestMatch(
                                p.blockPosition(), 5, 3, b -> fire(p.level().getBlockState(b)))
                        .isPresent();
    }

    void open(ServerPlayer p) {
        open = true;
        JsonObject o = whole();
        JsonArray all = new JsonArray();
        for (MomentRun m : MomentRun.of(p.getUUID())) {
            if (!memories(p.getUUID()).containsKey(m.what.text())) continue;
            JsonObject one = m.told(p.server);
            one.addProperty("kind", m.what.kind().orElseThrow());
            one.addProperty("left", left(m));
            one.addProperty("minutes", (int) Math.ceil(left(m) * lasts(m) / 1200));
            all.add(one);
        }
        o.add("memories", all);
        o.add("doing", deeds.told());
        o.addProperty("open", true);
        send(p, o);
    }

    private JsonObject whole() {
        JsonObject o = Action.CODEC
                .encodeStart(JsonOps.INSTANCE, whole)
                .result()
                .orElseThrow()
                .getAsJsonObject();
        inside(o);
        return o;
    }

    private void inside(JsonObject o) {
        JsonObject in = new JsonObject();
        for (Grow.Skill s : whole.skills()) {
            JsonArray a = new JsonArray();
            for (String t : in(s)) a.add(t == null ? "" : t);
            in.add(s.id(), a);
        }
        o.add("in", in);
    }

    private static void send(ServerPlayer p, JsonObject o) {
        MceNetwork.send(p, new PlayPayloads.Told("growth", true, o.toString()));
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        open = false;
        gives.clear(); // another body after a death: it has none of them
        HeroBody.wake(p, was, () -> count(p));
        was = 0;
        whole().entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (o.has("open")) {
            if (may(p)) open(p);
            else if (rests(p)) asked(p);
            return;
        }
        if (o.has("closed")) {
            open = false;
            return;
        }
        if (!open || rests(p)) return;
        String text = o.get("memory").getAsString();
        if (!memories(p.getUUID()).containsKey(text)) return;
        List<Grow.Skill> first = new ArrayList<>();
        for (Grow.Skill s : whole.skills()) {
            String[] all = in(s);
            for (int i = 0; i < all.length; i++)
                if (text.equals(all[i])) {
                    if (what.keep()) return;
                    all[i] = null;
                }
        }
        if (o.has("skill")) {
            Grow.Skill s = skill(o.get("skill").getAsString()).orElseThrow();
            int at = Math.clamp(o.get("at").getAsInt(), 0, s.holds() - 1);
            if (in(s)[at] == null || !what.keep()) in(s)[at] = text;
            if (begun.add(s.id())) first.add(s);
        }
        count(p);
        JsonObject now = new JsonObject();
        inside(now);
        send(p, now);
        for (Grow.Skill s : first) Actions.run(p, s.then(), where);
    }

    // --- time ---

    @Override
    protected boolean tick(ServerPlayer p) {
        if (rest > 0) rest--;
        life = p.getHealth();
        if (other != rests(p)) {
            other = !other;
            count(p);
        }
        if (++age % STEP != 0) return true;
        still = p.position().equals(stood) && p.getYRot() == looked ? still + STEP : 0;
        stood = p.position();
        looked = p.getYRot();
        if (still < RESTS && !p.isDeadOrDying() && !other) {
            deeds.tick(p, STEP);
            if (!open) fade(p);
        }
        count(p);
        if (age % 1200 == 0)
            for (String part : List.of("growth", "moment"))
                MceServices.get().progress().own(part).changed();
        return true;
    }

    /** All memories grow older; one of the story stays in the journal, the others are gone. */
    private void fade(ServerPlayer p) {
        for (MomentRun m : MomentRun.of(p.getUUID())) {
            if (m.spent || m.what.kind().isEmpty() || lasts(m) == 0) continue;
            m.lived += STEP;
            if (left(m) > 0) continue;
            JsonObject o = new JsonObject();
            o.addProperty("news", "faded");
            o.addProperty("text", m.what.text());
            o.addProperty("kind", m.what.kind().get());
            send(p, o);
            if (deeds.mine(m.what.text()))
                MceServices.get().progress().own("moment").stop(p, m.what.text());
            else m.spent = true;
        }
    }

    @Override
    protected void end(ServerPlayer p) {
        GrowGifts.change(p, GrowGifts.MOD, gives, Map.of());
    }

    @Override
    protected void gone() {
        open = false;
    }

    @Override
    protected void save(JsonObject o) {
        inside(o);
        JsonArray a = new JsonArray();
        begun.forEach(a::add);
        o.add("begun", a);
        o.addProperty("rest", rest);
        o.addProperty("life", life);
        deeds.save(o);
    }

    @Override
    protected void load(JsonObject o) {
        JsonObject in = o.getAsJsonObject("in");
        for (Grow.Skill s : whole.skills()) {
            if (!in.has(s.id())) continue;
            JsonArray a = in.getAsJsonArray(s.id());
            for (int i = 0; i < Math.min(a.size(), s.holds()); i++) {
                String t = a.get(i).getAsString();
                in(s)[i] = t.isEmpty() ? null : t;
            }
        }
        o.getAsJsonArray("begun").forEach(x -> begun.add(x.getAsString()));
        rest = o.has("rest") ? o.get("rest").getAsInt() : 0;
        was = o.has("life") ? o.get("life").getAsFloat() : 0;
        deeds.load(o);
    }
}
