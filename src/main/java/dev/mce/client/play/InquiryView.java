package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Enums.Mood;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Asking somebody who may lie (D85). The face of a liar gives them away: for a blink it is afraid and looks aside, again
 * and again, after they have said it.
 */
final class InquiryView extends PlayView {
    /** One sign of a lie, and how long until the next. */
    private static final int SIGN = 11, EACH = 46;

    private final PlayTools tools;
    private final ClueBook book;
    private InquiryScreen screen;
    private String npc = "", text = "";
    private boolean on, lie, shows;
    private int age, says;

    InquiryView(PlayTools tools, ClueBook book) {
        this.tools = tools;
        this.book = book;
    }

    @Override
    void on(JsonObject o) {
        npc = o.get("npc").getAsString();
        boolean asks = o.get("now").getAsString().equals("SAYS");
        JsonObject claim =
                o.getAsJsonArray("claims").get(o.get("at").getAsInt()).getAsJsonObject();
        lie = asks && claim.has("lie") && claim.get("lie").getAsBoolean();
        String verdict = o.get("verdict").getAsString();
        text = asks
                ? tools.text().apply(claim.get("text").getAsString())
                : o.has("reply")
                        ? tools.text().apply(o.get("reply").getAsString())
                        : net.minecraft.client.resources.language.I18n.get("mce.inquiry." + verdict);
        String name = o.has("name") ? tools.text().apply(o.get("name").getAsString()) : "";
        Minecraft mc = Minecraft.getInstance();
        on = true;
        age = 0;
        shows = false;
        says = Math.max(20, (int) (text.length() * 0.9));
        tools.speakers().line(npc, text, mood(asks, verdict), null);
        if (screen == null || mc.screen != screen) screen = new InquiryScreen(tools, book, npc);
        int most = o.has("patience") ? o.get("patience").getAsInt() : 3;
        screen.say(name, text, asks, verdict, o.get("left").getAsInt(), most);
        if (mc.screen != screen) mc.setScreen(screen);
    }

    private static Mood mood(boolean asks, String verdict) {
        if (asks) return Mood.NEUTRAL;
        return switch (verdict) {
            case "caught" -> Mood.AFRAID;
            case "true" -> Mood.ANGRY;
            case "proof" -> Mood.SLY;
            default -> Mood.NEUTRAL;
        };
    }

    @Override
    void off(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        if (on) {
            tools.speakers().hush();
        }
        if (screen != null && mc.screen == screen) {
            screen.over();
            mc.setScreen(null);
        }
        screen = null;
        on = false;
    }

    @Override
    void reset() {
        on = false;
        screen = null;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (!on) return;
        age++;
        Minecraft mc = Minecraft.getInstance();
        if (screen != null && mc.screen == null) mc.setScreen(screen); // one does not walk away from it
        if (!lie || age < says) return;
        boolean now = (age - says) % EACH < SIGN;
        if (now == shows) return;
        shows = now;
        tools.speakers().line(npc, "", now ? Mood.AFRAID : Mood.NEUTRAL, null);
        if (screen != null) screen.aside(now, (age - says) / EACH % 2 == 0);
    }
}
