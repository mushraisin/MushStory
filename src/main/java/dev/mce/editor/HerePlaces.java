package dev.mce.editor;

import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Places to pick for a line with a position (D42): the block the author looks at, and where they stand. */
final class HerePlaces {
    private static final double FAR = 24;
    private static final Set<String> PLACES = Set.of("pos", "center", "min", "max");

    private HerePlaces() {}

    static List<Suggest.Option> values(EditorSession session, DocTree tree, DocTree.Row r) {
        List<Suggest.Option> out = new ArrayList<>(Suggest.values(tree, r, session.known));
        Minecraft mc = Minecraft.getInstance();
        if ("turn".equals(r.key()) && !tree.kind.equals("scene")) {
            float zero = anchor(tree, r)
                    .flatMap(a -> session.known.place(a, mc.level))
                    .map(AnchorFrame::yaw)
                    .orElse(0f);
            float turn = Math.round(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - zero));
            out.add(new Suggest.Option(
                    number(turn),
                    Component.translatable("mce.editor.place.look").getString()));
            return out;
        }
        if (r.key() == null || !PLACES.contains(r.key()) || tree.kind.equals("scene")) return out;
        Optional<AnchorFrame> frame = anchor(tree, r).flatMap(a -> session.known.place(a, mc.level));
        if (frame.isEmpty()) return out;
        if (mc.player.pick(FAR, 1, false) instanceof BlockHitResult hit && hit.getType() != HitResult.Type.MISS) {
            BlockPos b = hit.getBlockPos();
            if (r.key().equals("pos"))
                out.add(option(
                        frame.get().toLocal(new V3(b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5)),
                        "mce.editor.place.top"));
            // the corners are counted in the space of the place, which may be turned
            double side = r.key().equals("min") ? -0.5 : r.key().equals("max") ? 0.5 : 0;
            V3 at = frame.get().toLocal(new V3(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5));
            out.add(option(new V3(at.x() + side, at.y() + side, at.z() + side), "mce.editor.place.block"));
        }
        V3 feet = new V3(mc.player.getX(), mc.player.getY(), mc.player.getZ());
        out.add(option(frame.get().toLocal(feet), "mce.editor.place.stand"));
        return out;
    }

    /** The place the line is measured from: its own, or the one of the document. */
    static Optional<String> anchor(DocTree tree, DocTree.Row r) {
        if (r.parent().isJsonObject() && r.parent().getAsJsonObject().has("anchor"))
            return Optional.of(r.parent().getAsJsonObject().get("anchor").getAsString());
        for (String path = r.path(); path.contains("."); ) { // a part of an action has the place of the action
            path = path.substring(0, path.lastIndexOf('.'));
            DocTree.Row up = Form.row(tree, path);
            if (up != null
                    && up.value().isJsonObject()
                    && up.value().getAsJsonObject().has("anchor"))
                return Optional.of(up.value().getAsJsonObject().get("anchor").getAsString());
        }
        return tree.doc.has("anchor") ? Optional.of(tree.doc.get("anchor").getAsString()) : Optional.empty();
    }

    private static Suggest.Option option(V3 at, String label) {
        String line = number(at.x()) + ", " + number(at.y()) + ", " + number(at.z());
        return new Suggest.Option(line, Component.translatable(label).getString());
    }

    private static String number(double v) {
        double r = Math.round(v * 100) / 100.0;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
    }
}
