package dev.mce.client.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.look.Looks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Pictures of the menu come when the game has started and go when a game begins (D75). */
public final class Entrance {
    /** Comes or goes by fading; any other name is that of a {@link Strip}. */
    public static final String SOFT = "soft";

    private static final float FADE = 0.9f;

    private enum State {
        WAITS,
        COMES,
        STAYS,
        GOES
    }

    private final Looks looks;
    private final Map<String, Optional<Strip>> strips = new HashMap<>();
    private State state = State.STAYS;
    private long since;
    private boolean trial;

    Entrance(Looks looks) {
        this.looks = looks;
    }

    /** They will come as soon as they can be seen. */
    public void greet() {
        strips.clear();
        state = State.WAITS;
    }

    /** For how many seconds they go; 0 when nothing does. */
    public float leave(List<MenuPart> parts) {
        turn(State.GOES);
        return (float) parts.stream().mapToDouble(p -> length(p.outro())).max().orElse(0);
    }

    /** They are simply there. */
    public void stay() {
        state = State.STAYS;
        trial = false;
    }

    /** The author looks how it is; then they are there again. */
    public void show(boolean goes) {
        strips.clear();
        turn(goes ? State.GOES : State.COMES);
        trial = true;
    }

    private void turn(State to) {
        state = to;
        since = Util.getMillis();
    }

    private float length(String how) {
        return how.isEmpty()
                ? 0
                : how.equals(SOFT) ? FADE : strip(how).map(Strip::seconds).orElse(0f);
    }

    private Optional<Strip> strip(String name) {
        return strips.computeIfAbsent(name, n -> Strip.of(looks, n));
    }

    /** How much of the picture is to be drawn, 0 to 1; 0 also when a frame has been drawn instead of it. */
    float draw(GuiGraphics g, MenuPart p, int left, int top) {
        if (state == State.STAYS) return 1;
        if (state == State.WAITS && Minecraft.getInstance().getOverlay() == null) turn(State.COMES);
        boolean goes = state == State.GOES;
        String how = goes ? p.outro() : p.intro();
        float all = length(how), now = state == State.WAITS ? 0 : (Util.getMillis() - since) / 1000f;
        if (all == 0) return 1;
        if (trial && now >= all + 0.4f) stay();
        if (now >= all) return goes ? 0 : 1;
        if (how.equals(SOFT)) return goes ? 1 - now / all : now / all;
        if (state == State.WAITS) return 0;
        RenderSystem.enableBlend();
        strip(how).ifPresent(s -> s.draw(g, p, left, top, now));
        return 0;
    }
}
