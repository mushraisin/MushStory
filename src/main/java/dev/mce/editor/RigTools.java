package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;

/** The buttons over the body in both pose editors (D45): what the handles do. */
final class RigTools {
    private static final int MOST = 380;

    private final Rig rig;
    private final List<UiButton> row;

    RigTools(Rig rig, int x, int y, int width, Consumer<UiButton> to) {
        this.rig = rig;
        row = new BarRow("mce.editor.pose.")
                .add("turn", Icon.TURN, () -> rig.turning = true)
                .add("move", Icon.MOVE, () -> rig.turning = false)
                .add("own", Icon.AXES, () -> rig.own = !rig.own)
                .add("both", Icon.NPC, () -> rig.mirror = !rig.mirror)
                .add("bones", Icon.BONE, () -> rig.bones = !rig.bones)
                .put(x, y, Math.min(MOST, width), to);
    }

    /** Marks what is on; before drawing the buttons. */
    void show() {
        row.get(0).picked(rig.turning);
        row.get(1).picked(!rig.turning);
        row.get(2).setMessage(Component.translatable(rig.own ? "mce.editor.pose.own" : "mce.editor.pose.whole"));
        row.get(3).picked(rig.mirror);
        row.get(4).picked(rig.bones);
    }

    boolean over(double mx, double my) {
        return row.stream().anyMatch(b -> b.isMouseOver(mx, my));
    }

    static List<Suggest.Option> eases() {
        return Stream.of("easeInOut", "smooth", "linear", "easeIn", "easeOut", "step")
                .map(e -> new Suggest.Option(
                        e, Component.translatable("mce.editor.pose.ease." + e).getString()))
                .toList();
    }
}
