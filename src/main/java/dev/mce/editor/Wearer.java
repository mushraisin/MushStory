package dev.mce.editor;

import dev.mce.client.NpcLookEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;

/** On whom an animation is seen while it is made (D58): the player, or a character with their skin and face. */
final class Wearer {
    private static final String ME = "player";

    private final EditorSession session;
    private final FigureView figure;
    private SkinDoll doll;

    Wearer(EditorSession session, FigureView figure) {
        this.session = session;
        this.figure = figure;
    }

    private static NpcLookEvent.Look look(String npc) {
        return npc == null
                ? null
                : NeoForge.EVENT_BUS.post(new NpcLookEvent(npc)).look();
    }

    void dress() {
        Minecraft mc = Minecraft.getInstance();
        doll = null;
        if (look(session.figure) == null) {
            figure.init(mc);
            return;
        }
        doll = new SkinDoll(mc.player);
        doll.alive = false;
        figure.init(doll);
        frame();
    }

    /** Before the figure is drawn: a picture may have come, the character may have been changed. */
    void frame() {
        NpcLookEvent.Look look = doll == null ? null : look(session.figure);
        if (look == null) return;
        doll.wear(look.skin(), look.slim(), look.face());
        doll.form(look.figure(), look.grown());
    }

    void choose(SuggestBox box) {
        List<Suggest.Option> all = new ArrayList<>();
        all.add(new Suggest.Option(
                ME, Component.translatable("mce.editor.pose.me").getString()));
        for (Suggest.Option o : session.known.of("npc")) if (look(o.value()) != null) all.add(o);
        box.open(all, o -> {
            session.figure = o.value().equals(ME) ? null : o.value();
            dress();
        });
    }
}
