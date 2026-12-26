package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.MceSounds;
import dev.mce.client.light.StoryLights;
import dev.mce.client.look.Tint;
import dev.mce.data.model.Lamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where clues are put together (D171): a wall of blocks at night, the things themselves hang on it, wool goes from nail to
 * nail. Candles stand below, one for each thread there has to be; those of the right ones burn.
 */
final class BoardStage extends BlockScene implements LitPaint.Place {
    private static final double FOV = 43;
    private static final Vec3 EYE = new Vec3(0, 2.15, 6.4), AIM = new Vec3(0, 2.0, 0);
    /** The front of the wall, and where threads are before it. */
    static final double WALL = -0.5, OFF = WALL + 0.13;
    /** So much room a clue has at least, in blocks; its words in dots of the window. */
    private static final double LEAST_W = 1.1, LEAST_H = 1.24;

    static final int WORDS = 88;
    private static final Lamp COLD = far(0x3C62D8, 1.9), FAINT = far(0x7C90B4, 0.45);
    private static final ResourceLocation FLAME = ResourceLocation.withDefaultNamespace("textures/particle/flame.png");
    /** The wool, and what it turns into when all is found. */
    /** The candles are out for so long, in seconds, and one after another is lit. */
    private static final double OUT = 0.75, EACH = 0.28;

    /** One clue on the wall; its middle is counted from the middle of the place. */
    static final class Card {
        final String id;
        final float tilt;
        double x, y;
        float lift, hot;

        Card(String id, float tilt) {
            this.id = id;
            this.tilt = tilt;
        }
    }

    record Thread(String a, String b) {}

    final List<Card> cards = new ArrayList<>();
    List<Thread> made = List.of();
    /** The one the mouse is over, the one that is moved, the one a thread is pulled from. */
    Card over, moved, from;
    /** Where the hand is on the wall. */
    Vec3 hand = Vec3.ZERO;

    private final ClueBook book;
    private final WindowStorm storm = new WindowStorm();
    private BlockLand land;
    private JsonObject corner;
    private String look = "rain";
    /** So many threads are right, so many there have to be. */
    private int right, wanted;

    private double since = 100;
    private int lit;
    private float gold, hearth = 1;
    /** All is found. */
    boolean done;

    BoardStage(PlayTools tools, ClueBook book) {
        super(tools);
        this.book = book;
    }

    void open(String look, List<String> clues, int wanted) {
        come();
        this.look = look.isEmpty() ? "rain" : look;
        this.wanted = Math.min(12, wanted);
        cards.clear();
        Random random = new Random(clues.hashCode());
        for (String c : clues) cards.add(new Card(c, (random.nextFloat() - 0.5f) * 7));
        land = BlockLand.of("board_" + this.look);
        if (corner != null)
            land = land.with(
                    corner,
                    JsonParser.parseString("{from:-3.6,to:3.6,low:1.55,top:4.3,shelf:1,candles:0,label:0,window:null,power:3.6}")
                            .getAsJsonObject());
        storm.open(land.numbers("window"));
        spread(random);
        over = moved = from = null;
        right = lit = 0;
        since = 100;
        gold = 0;
        done = false;
        MceSounds.play("night_in", 1.1f, 0.4f);
    }

    /** Before a wall of the author things hang all over it, and there is no window in it. */
    void corner(JsonObject blocks) {
        corner = blocks;
    }

    /** They are looked at anew: all goes dark, then as many candles burn as threads are right. */
    void look(int found) {
        right = found;
        since = 0;
        lit = 0;
        MceSounds.play(SoundEvents.CANDLE_EXTINGUISH, 0.8f, 0.8f);
    }

    /** Still dark. */
    boolean dark() {
        return since < OUT + EACH * right;
    }

    @Override
    protected String name() {
        return "board";
    }

    @Override
    protected java.util.Map<String, Vec3> handles() {
        return wanted > 0 ? java.util.Map.of("candles", candle(0).lerp(candle(wanted - 1), 0.5)) : java.util.Map.of();
    }

    @Override
    protected Vec3 eye() {
        return EYE;
    }

    @Override
    protected Vec3 aim() {
        return AIM;
    }

    @Override
    protected double wide() {
        return FOV;
    }

    @Override
    protected BlockLand make() {
        return land;
    }

    @Override
    protected void gone() {}

    // --- where things are ---

    private double left() {
        return land.number("from", -4);
    }

    private void spread(Random random) {
        BoardSpread wall =
                new BoardSpread(left(), land.number("to", 4), land.number("low", 1.1), land.number("top", 4.0));
        List<double[]> at = wall.at(cards.size(), Math.max(LEAST_W, (WORDS + 4) / dots(WALL)), random);
        for (int i = 0; i < at.size(); i++) {
            cards.get(i).x = at.get(i)[0];
            cards.get(i).y = at.get(i)[1];
        }
    }

    /** How much room one has, in blocks. */
    double wideOf() {
        return Math.max(LEAST_W, Math.min(1.5, (WORDS + 4) / dots(WALL)));
    }

    double highOf() {
        return LEAST_H;
    }

    Vec3 nail(Card c) {
        return new Vec3(c.x, c.y + highOf() / 2 - 0.1, OFF + c.lift * 0.1);
    }

    boolean known(Card c) {
        return c != null && book.all.containsKey(c.id);
    }

    Card card(String id) {
        for (Card c : cards) if (c.id.equals(id)) return c;
        return null;
    }

    /** Where the mouse, 0 to 1 from the left and from the top, is on the wall. */
    void point(double x, double y) {
        mouse((float) (x * 2 - 1), (float) (y * 2 - 1));
        Vec3 way = tools.screen().ray(x, y), eye = tools.screen().eye();
        if (!on() || way.z > -0.05) return;
        double t = (middle.z + OFF - eye.z) / way.z;
        hand = eye.add(way.scale(t)).subtract(middle);
    }

    /** The clue under the hand, those on top first. */
    Card at() {
        for (int i = cards.size() - 1; i >= 0; i--) {
            Card c = cards.get(i);
            if (Math.abs(hand.x - c.x) < wideOf() / 2 && Math.abs(hand.y - c.y) < highOf() / 2) return c;
        }
        return null;
    }

    boolean atNail(Card c) {
        Vec3 n = nail(c);
        return Math.hypot(hand.x - n.x, hand.y - n.y) < 0.2;
    }

    void move(Card c, double x, double y) {
        c.x = Mth.clamp(x, left() - 0.2 + wideOf() / 2, land.number("to", 4) + 0.2 - wideOf() / 2);
        c.y = Mth.clamp(y, land.number("low", 1.1) + highOf() / 2 - 0.1, land.number("top", 4) - highOf() / 2 + 0.1);
    }

    /** On the screen: where the words of a clue begin, and the middle of the place for "check". */
    float[] words(Card c) {
        return spot(new Vec3(c.x, c.y - highOf() / 2, WALL + 0.1 + c.lift * 0.25));
    }

    float[] sheet(Card c) {
        return spot(new Vec3(c.x, c.y + highOf() / 2 - 0.2, WALL + 0.08 + c.lift * 0.25));
    }

    float[] nailSpot(Card c) {
        return spot(nail(c));
    }

    float[] label() {
        return spot(new Vec3(land.number("label", 0), land.number("shelf", 0.5) - 0.42, 0.3));
    }

    // --- time ---

    @Override
    protected void step(float dt) {
        double was = since;
        since += dt;
        storm.step(dt);
        for (Card c : cards) {
            boolean up = c == moved || c == over && from == null;
            c.lift = Mth.clamp(c.lift + (up ? dt * 6 : -dt * 5), 0, c == moved ? 1 : 0.55f);
            boolean hot = c == from || c == over && known(c) && moved == null && (from != null || atNail(c));
            c.hot = Mth.clamp(c.hot + (hot ? dt * 8 : -dt * 6), 0, 1);
        }
        for (int i = 0; i < right; i++) {
            double when = OUT + EACH * i;
            if (was >= when || since < when) continue;
            lit = i + 1;
            MceSounds.play(SoundEvents.FLINTANDSTEEL_USE, 1.1f + i * 0.12f, 0.5f);
        }
        boolean light = since > OUT + EACH * right * 0.6;
        hearth += ((light ? 1 : 0.06f) - hearth) * Math.min(1, dt * (light ? 2.5f : 12));
        gold = Mth.clamp(gold + (done && !dark() ? dt * 1.4f : -dt * 2), 0, 1);
    }

    // --- the picture ---

    @Override
    protected void things(PoseStack pose, MultiBufferSource to) {
        for (Card c : cards) BoardArt.card(pose, to, c, book, wideOf(), highOf(), (float) clock);
        int bright = LightTexture.pack(IsleLook.DIM + 2 + (int) (gold * 9), 0), color = BeamThings.mix(Tint.BOARD_THREAD.now(), Tint.BOARD_LIGHT.now(), gold) | 0xFF000000;
        for (Thread t : made) {
            Card a = card(t.a), b = card(t.b);
            if (a != null && b != null) BoardArt.rope(pose, BoardArt.of(to, BoardArt.WOOL), nail(a), nail(b), 0.017f + 0.004f * gold, bright, color);
        }
        if (from != null)
            BoardArt.rope(pose, BoardArt.of(to, BoardArt.WOOL), nail(from), over != null && over != from && known(over) ? nail(over) : hand.add(0, 0, 0.12), 0.017f, bright, color);
        candles(pose, to);
    }

    // --- the candles ---

    private Vec3 candle(int i) {
        double step = Math.min(0.62, 4.4 / Math.max(1, wanted));
        double high = land.number("shelf", 0.5);
        return new Vec3(land.number("candles", 0) + (i - (wanted - 1) / 2.0) * step, high, 0.02 + (i % 2) * 0.12).add(moved("candles"));
    }

    private void candles(PoseStack pose, MultiBufferSource to) {
        var render = Minecraft.getInstance().getBlockRenderer();
        for (int i = 0; i < wanted; i++) {
            Vec3 at = candle(i);
            boolean burns = i < lit;
            BlockState s = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, burns);
            float tall = 1.25f + (i * 7 % 5) * 0.09f;
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.scale(1.35f, tall, 1.35f);
            pose.translate(-0.5, 0, -0.5);
            render.renderSingleBlock(s, pose, to, LightTexture.pack(burns ? 7 : IsleLook.DIM, 0), OverlayTexture.NO_OVERLAY);
            pose.popPose();
            if (!burns) continue;
            float beat = Mth.sin((float) clock * 9 + i * 2.1f), size = 0.105f + 0.008f * beat;
            pose.pushPose();
            pose.translate(at.x, at.y + 0.5 * tall + 0.055, at.z);
            BoardArt.flat(pose, BoardArt.of(to, FLAME), new float[] {-size, -size, size, size * 1.15f}, 0, new float[] {0, 0, 1, 1}, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    @Override
    protected void shine(PoseStack pose, MultiBufferSource to) {
        storm.draw(pose, to);
    }

    // --- the light ---

    @Override
    protected void lamps(StoryLights lights, Vec3 o) {
        lights.faint("cold", o.add(-5, 7, 6).toVector3f(), COLD);
        lights.faint("faint", o.add(1, 4, 9).toVector3f(), FAINT);
        var room = room(o);
        storm.lamp(lights, o, room);
        double alive = LitPaint.flame((float) (clock * 20 % 100_000));
        int color = land.color("color", 0xFFB45E);
        // the fire of the place; candles bring the light of the found threads
        for (IsleLook.Glow g : isle.glows)
            lights.add(g, o.add(g.at()).add(land.number("aside", 0), 0, land.number("out", 0)).toVector3f(), lamp(color, land.number("power", 2.4) * alive * hearth, land.number("range", 9), 0.5, true), room);
        if (lit > 0) {
            Vec3 mid = candle(0).lerp(candle(lit - 1), 0.5).add(0, 0.75, 0.35);
            lights.add("candles", o.add(mid).toVector3f(), lamp(0xFFC070, (0.9 + 1.5 * lit / wanted) * alive, 7, 0.35, true), room);
        }
        // what the player looks at is a little clearer
        if (over != null || from != null)
            lights.add("hand", o.add(hand.x, hand.y + 0.2, 1.1).toVector3f(), UP, lamp(0xFFE6C8, 0.55 * hearth, 2.6, 0, false));
    }

    private static Lamp lamp(int color, double power, double range, double haze, boolean shadow) {
        return new Lamp(color, power, range, Optional.empty(), 0.35, haze, shadow, 0.05);
    }

    /** What falls on a slip of paper there. */
    @Override
    public void light(float x, float y, float power, float[] out) {
        out[0] = 0.4f;
        out[1] = 0.42f;
        out[2] = 0.52f;
        float wide = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int color = land.color("color", 0xFFB45E);
        if (on() && !isle.glows.isEmpty()) falls(spot(isle.glows.getFirst().at()), x, y, wide * 1.7f, color, 0.5f * hearth * power, out);
        if (on() && lit > 0) falls(spot(candle(0).lerp(candle(lit - 1), 0.5)), x, y, wide, 0xFFC070, 0.45f * lit / wanted * power, out);
        for (int i = 0; i < 3; i++) out[i] = Math.min(1, out[i] * (0.45f + 0.55f * hearth) + gold * 0.2f);
    }

    private static void falls(float[] from, float x, float y, float far, int color, float power, float[] out) {
        float k = Math.max(0, 1 - (float) Math.hypot(x - from[0], y - from[1]) / far) * power;
        out[0] += k * (0.4f + 0.6f * (color >> 16 & 255) / 255f);
        out[1] += k * (0.4f + 0.6f * (color >> 8 & 255) / 255f);
        out[2] += k * (0.4f + 0.6f * (color & 255) / 255f);
    }

    /** For self-tests: where the nails are on the screen. */
    String describe() {
        if (!on()) return "";
        StringBuilder out = new StringBuilder("\nboard");
        for (Card c : cards) {
            float[] n = nailSpot(c);
            out.append(' ').append(c.id).append('@').append(Math.round(n[0])).append(',').append(Math.round(n[1]));
        }
        return out.toString();
    }

    /** What is heard there. */
    void hum(int age) {
        switch (look) {
            case "rain" -> {
                if (age % 9 == 1) MceSounds.play(SoundEvents.WEATHER_RAIN_ABOVE, 0.75f + (age % 5) * 0.05f, 0.05f);
            }
            case "cabin" -> {
                if (age % 67 == 9) MceSounds.play(SoundEvents.CAMPFIRE_CRACKLE, 0.8f, 0.22f);
            }
            default -> {
                if (age % 41 == 9) MceSounds.play(SoundEvents.CANDLE_AMBIENT, 0.9f, 0.6f);
            }
        }
    }
}
