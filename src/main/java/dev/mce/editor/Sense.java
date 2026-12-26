package dev.mce.editor;

import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;

/** Looks through the open scene now and then for what is worth a remark, in the world around it (D125). */
final class Sense {
    /** Blocks may change behind the editor, so it looks again after this many milliseconds. */
    private static final int AGAIN = 700;

    private final Handles.Host host;
    private final Suggest.Known known;
    private List<Script.Line> found = List.of();
    private SceneTimeline seen;
    private long when;

    Sense(Handles.Host host, Suggest.Known known) {
        this.host = host;
        this.known = known;
    }

    List<Script.Line> remarks() {
        SceneTimeline line = host.line();
        if (line == null) return List.of();
        if (line == seen && Util.getMillis() - when < AGAIN) return found;
        seen = line;
        when = Util.getMillis();
        found = Remarks.of(
                        line,
                        k -> k.startsWith("mce.step.")
                                ? "-"
                                : host.tree().text.getOrDefault(k, ""), // still being written
                        id -> Script.who(host.tree(), id),
                        a -> known.of("anchor").stream().anyMatch(o -> o.value().equals(a)),
                        this::solid)
                .stream()
                .map(r -> new Script.Line(
                        r.time(),
                        r.track(),
                        r.key(),
                        "sense",
                        I18n.get("mce.editor.sense." + r.what(), r.with().toArray())))
                .toList();
        return found;
    }

    private boolean solid(V3 local) {
        V3 at = host.place().get().toWorld(local);
        var level = Minecraft.getInstance().level;
        BlockPos b = BlockPos.containing(at.x(), at.y(), at.z());
        return level.getBlockState(b).isSuffocating(level, b);
    }
}
