package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Blocks of the world told by two corners: a building that goes (D279), a thing that comes loose (D289). */
abstract class AsksBody extends Asks {
    static final int BODY = 0xFFFFD070;

    private boolean second, nothing;
    private AABB looked;

    AsksBody(AskScreen on) {
        super(on);
    }

    /** The room these blocks take now, or null. */
    abstract AABB body();

    /** The card that asks for both corners. */
    final Ask corners(Ask a) {
        return a.marks(() -> List.of(corner("from", 1), corner("to", 2)))
                .puts(p -> {
                    remember();
                    if (!second) o().add("from", block(p.block()));
                    o().add("to", block(p.block())); // one block until the other corner is there
                    second = !second;
                    on.changed();
                })
                .card(c -> {
                    c.line(say(second ? "body.second" : "body.first"));
                    edge(c, "body.top", true);
                    edge(c, "body.low", false);
                });
    }

    /** Nothing stands there. What is shown in the picture takes its blocks out of the world, so that is looked at only for another room. */
    final boolean empty() {
        AABB room = body();
        if (room == null) return true;
        if (!room.equals(looked)) {
            gone();
            looked = room;
            var level = Minecraft.getInstance().level;
            nothing = BlockPos.betweenClosedStream(room.deflate(0.1)).allMatch(p -> level.getBlockState(p).isAir());
        }
        return nothing;
    }

    static String size(AABB a) {
        return say("body.size", n(a.getXsize()), n(a.getYsize()), n(a.getZsize()));
    }

    final JsonArray block(BlockPos at) {
        return local(at.getBottomCenter());
    }

    private Ask.Mark corner(String field, int n) {
        Vec3 at = o().has(field) ? world(o().getAsJsonArray(field)) : null;
        if (at == null) at = Plan.before();
        return new Ask.Mark(at.add(0, 0.5, 0), "" + n, BODY, to -> o().add(field, block(BlockPos.containing(to))), null, null);
    }

    /** The corner that is higher or lower goes up and down. */
    private void edge(Card c, String words, boolean top) {
        if (!o().has("from") || !o().has("to")) return;
        JsonArray a = o().getAsJsonArray("from"), b = o().getAsJsonArray("to");
        boolean first = a.get(1).getAsDouble() > b.get(1).getAsDouble() == top;
        JsonArray mine = first ? a : b, other = first ? b : a;
        double now = mine.get(1).getAsDouble(), still = other.get(1).getAsDouble(), high = Math.abs(now - still);
        if (!top && high == 0) return;
        c.slider(say(words), n(high + 1), high / 40, 1 / 40.0, part -> {
            mine.set(1, new JsonPrimitive(still + (top ? 1 : -1) * Math.round(part * 40)));
            on.changed();
        });
    }
}
