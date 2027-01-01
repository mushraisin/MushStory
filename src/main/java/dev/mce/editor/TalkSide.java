package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.TalkFlow.Laid;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.resources.language.I18n;

/** The right column of a talk (D232): what can come next, what can happen in the picked line, and the settings of it. */
final class TalkSide {
    private static final int ROOMY = 330; // below this height what happens in a line is a row of small pictures
    private static final List<String> DEEDS = List.of("go", "pose", "move", "look", "face", "wait", "until", "give");

    private final TalkScreen on;
    private final TalkHand hand;
    private final SuggestBox box;
    private final Card parts = new Card(), deeds = new Card(), head = new Card();
    private double mouseX, mouseY;

    TalkSide(TalkScreen on, TalkHand hand, SuggestBox box) {
        this.on = on;
        this.hand = hand;
        this.box = box;
    }

    /** Puts them one below the other; where the form can begin. */
    int place(int x, int y, int wide, int low) {
        parts.wide = deeds.wide = head.wide = wide;
        parts.begin(x, y, Plan.say("talk.next"), Icon.PLUS);
        for (String part : new String[] {"line", "choice", "scene", "act"}) {
            JsonObject n = new JsonObject();
            n.addProperty("type", part);
            parts.tile(NodeWords.icon(n), I18n.get("mce.editor.talk." + part), false, part.equals("act") ? on.where::all : () -> hand.add(part));
        }
        parts.tile(Icon.WALK, I18n.get("mce.editor.talk.step"), false, hand::step);
        parts.tile(Icon.PLUS, Plan.say("more"), false, () -> hand.offer(hand.picked));
        parts.mark(Icon.WAIT, I18n.get("mce.editor.talk.wait"), () -> hand.add("wait"));
        parts.mark(Icon.GOAL, I18n.get("mce.editor.talk.until"), () -> on.where.part("until"));
        parts.end();
        y = parts.bottom() + 3;
        Laid l = hand.laid();
        boolean acts = l != null && l.acts(), roomy = low - parts.bottom() > ROOMY - 90;
        if (acts && roomy) {
            deeds.begin(x, y, hand.where(l), Icon.NPC);
            for (String d : DEEDS.subList(0, 5)) deeds.tile(icon(d), words(d), false, () -> on.where.deed(d));
            deeds.tile(Icon.PLUS, Plan.say("more"), false, this::more);
            for (String d : DEEDS.subList(5, DEEDS.size())) deeds.mark(icon(d), words(d), () -> on.where.deed(d));
            deeds.end();
            y = deeds.bottom() + 3;
        } else deeds.none();
        head.begin(x, y, title(l), l == null ? Icon.TALK : l.line() ? Icon.TALK : NodeWords.icon(l.node()));
        if (l != null && l.row().kind() != TalkPage.Kind.GOTO) head.keep(null, hand::remove, () -> {});
        if (acts && !roomy) {
            head.keep(null, null, () -> {});
            head.mark(Icon.TRASH, Plan.say("remove"), hand::remove);
            head.mark(Icon.PLUS, Plan.say("more"), this::more);
            for (String d : List.of("wait", "face", "look", "move", "go")) head.mark(icon(d), words(d), () -> on.where.deed(d));
        }
        if (hand.opens() != null) head.button(Icon.OPEN, I18n.get("mce.editor.talk.open"), on::open);
        if (l != null && l.said() && hand.act < 0) head.button(Icon.BRANCH, I18n.get("mce.editor.talk.other"), hand::other);
        if (hand.ink != null) head.button(Icon.VARIABLES, I18n.get("mce.editor.talk.slot"), this::slot);
        head.end();
        return head.bottom() + 2;
    }

    private String title(Laid l) {
        if (l == null) return Plan.say("talk.itself");
        if (hand.act >= 0) {
            JsonObject cue = DialogueGraph.list(l.node(), "acts").get(hand.act).getAsJsonObject();
            return Plan.big(FormWords.piece("cue", cue, hand.act));
        }
        return switch (l.row().kind()) {
            case WAY -> Plan.say("talk.way");
            case OTHER -> Plan.say("talk.other");
            case REMINDER -> Plan.say("talk.reminder");
            default -> Plan.big(NodeWords.type(l.node()));
        };
    }

    private static Icon icon(String deed) {
        JsonObject cue = new JsonObject();
        cue.addProperty("act", deed);
        return deed.equals("give") ? Icon.GIVE : TalkWords.icon(cue);
    }

    private static String words(String deed) {
        return Plan.big(I18n.get("mce.editor.deed." + (deed.equals("give") ? "thing" : deed)));
    }

    /** All that can happen, in a list. */
    private void more() {
        box.near(mouseX, mouseY);
        box.open(CuePieces.ALL.stream().map(EditorText::option).toList(), o -> on.where.deed(CuePieces.ALL.stream()
                .filter(p -> EditorText.option(p).equals(o))
                .findFirst()
                .orElseThrow()
                .name()));
    }

    private void slot() {
        box.near(mouseX, mouseY);
        box.open(SlotPick.of(on.session.known, on.tree.ns), o -> hand.slot(o.value()));
    }

    Optional<ScreenRectangle> told(String words) {
        return Card.told(words, head, deeds, parts);
    }

    boolean click(double mx, double my) {
        mouseX = mx;
        mouseY = my;
        return parts.click(mx, my) || deeds.click(mx, my) || head.click(mx, my);
    }

    void render(GuiGraphics g, Font font, int mx, int my) {
        parts.render(g, font, mx, my);
        deeds.render(g, font, mx, my);
        head.render(g, font, mx, my);
    }
}
