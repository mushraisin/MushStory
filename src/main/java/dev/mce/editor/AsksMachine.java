package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** What a player takes hold of (D283): how it is built and where it looks, for a weapon and for something heavy. */
abstract class AsksMachine extends AsksPower {
    static final int WAY = 0xFFFF9A4A;
    private static final double AHEAD = 4;

    AsksMachine(AskScreen on) {
        super(on);
    }

    /** How the place itself is turned. */
    private float base() {
        JsonArray zero = new JsonArray(), south = new JsonArray();
        for (int i = 0; i < 3; i++) {
            zero.add(0);
            south.add(i == 2 ? 1 : 0);
        }
        Vec3 a = world(zero), b = world(south);
        return a == null || b == null ? 0 : yaw(b.subtract(a));
    }

    private static float yaw(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    final float turned() {
        return base() + (float) num("turn", 0);
    }

    final Vec3 ahead(Vec3 at, double off, double far) {
        return at.add(Vec3.directionFromRotation(0, turned() + (float) off).scale(far));
    }

    /** What one pulls to turn it. */
    final Ask.Mark way(Vec3 at) {
        return new Ask.Mark(ahead(at, 0, AHEAD), "", WAY, to -> {
            Vec3 way = to.subtract(at);
            if (way.horizontalDistance() < 0.3) return;
            turnTo(way);
        }, null, null);
    }

    final void turnTo(Vec3 way) {
        o().addProperty("turn", Math.round(Mth.wrapDegrees(yaw(way) - base()) / 5) * 5);
    }

    final void looks(Card c, String usual, String... each) {
        kinds(c, "look", usual, each);
        c.button(Icon.PLUS, say("machine.own"), () -> on.pick(row("look")));
    }

    final String look(String usual) {
        String now = text("look", usual);
        return net.minecraft.client.resources.language.I18n.exists("mce.editor.ask.look." + now) ? say("look." + now) : now;
    }

    @Override
    double usualSeconds() {
        return 0;
    }

    @Override
    void more(JsonObject look) {
        look.addProperty("turn", turned());
    }
}
