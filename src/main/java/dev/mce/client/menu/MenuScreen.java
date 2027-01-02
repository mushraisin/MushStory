package dev.mce.client.menu;

import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.LevelSummary;
import net.neoforged.neoforge.client.gui.ModListScreen;

/** The main menu of a story instead of the one of the game (D71). */
public final class MenuScreen extends Screen {
    private final MenuPaint paint;
    private final MenuDef menu;
    /** The world that was played last, once it is known. */
    private String last;

    private int age;
    /** What a button does once the pictures have gone. */
    private Runnable leaving;

    private long leaves;

    private final List<PartButton> waits = new ArrayList<>();

    public MenuScreen(MenuPaint paint, MenuDef menu) {
        super(Component.translatable("narrator.screen.title"));
        this.paint = paint;
        this.menu = menu;
    }

    @Override
    protected void init() {
        waits.clear();
        for (MenuPart p : menu.parts()) {
            if (!p.kind().equals(MenuPart.BUTTON)) continue;
            PartButton b = addRenderableWidget(new PartButton(p));
            if (!p.act().equals("continue")) continue;
            b.active = last != null;
            waits.add(b);
        }
        look();
    }

    /** Which world can be gone on with; one that has just been left is still being written. */
    private void look() {
        age = 0;
        if (waits.isEmpty()) return;
        Worlds.all()
                .thenAcceptAsync(
                        l -> {
                            last = l.stream()
                                    .filter(s -> !s.isLocked() && !Trial.is(minecraft.getLevelSource().getBaseDir().resolve(s.getLevelId())))
                                    .findFirst()
                                    .map(LevelSummary::getLevelId)
                                    .orElse(null);
                            waits.forEach(b -> b.active = last != null);
                        },
                        minecraft);
    }

    @Override
    public void added() {
        MenuScale.own(minecraft());
    }

    @Override
    public void resize(net.minecraft.client.Minecraft mc, int w, int h) {
        MenuScale.own(mc);
        super.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    private static net.minecraft.client.Minecraft minecraft() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    /** A game begins after the pictures have gone; a click or a key does not wait for them. */
    private void leave(Runnable then) {
        float seconds = paint.entrance.leave(menu.parts());
        leaving = then;
        leaves = net.minecraft.Util.getMillis() + (long) (seconds * 1000);
        if (seconds == 0) go();
    }

    private boolean go() {
        if (leaving == null) return false;
        Runnable then = leaving;
        leaving = null;
        paint.entrance.greet(); // for the next time
        then.run();
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return go() || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        return go() || super.keyPressed(code, scan, mods);
    }

    @Override
    public void tick() {
        if (leaving != null && net.minecraft.Util.getMillis() >= leaves) go();
        if (last == null && ++age == 40) look();
    }

    private void act(MenuPart p) {
        Runnable back = () -> minecraft.setScreen(this);
        switch (p.act()) {
            case "new_game" -> leave(() -> begin(p.arg(), back));
            case "continue" -> {
                if (last != null) leave(() -> Worlds.open(last, back));
            }
            case "worlds" -> minecraft.setScreen(new SelectWorldScreen(this));
            case "servers" -> minecraft.setScreen(new JoinMultiplayerScreen(this));
            case "server" -> {
                if (!ServerAddress.isValidAddress(p.arg())) return;
                ServerData to = new ServerData(MenuPaint.words(p), p.arg(), ServerData.Type.OTHER);
                ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(p.arg()), to, false, null);
            }
            case "options" -> minecraft.setScreen(new OptionsScreen(this, minecraft.options));
            case "language" ->
                minecraft.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager()));
            case "mods" -> minecraft.setScreen(new ModListScreen(this));
            case "credits" -> minecraft.setScreen(new CreditsAndAttributionScreen(this));
            case "link" -> {
                if (p.arg().startsWith("https://")) ConfirmLinkScreen.confirmLinkNow(this, p.arg());
            }
            case "quit" -> minecraft.stop();
            default -> {}
        }
    }

    private void begin(String world, Runnable back) {
        Optional<java.nio.file.Path> from = Worlds.template(world);
        if (from.isEmpty()) {
            CreateWorldScreen.openFresh(minecraft, this);
            return;
        }
        minecraft.setScreen(new GenericMessageScreen(Component.translatable("mce.menu.making")));
        Worlds.begin(from.get(), id -> {
            if (id == null) back.run();
            else Worlds.open(id, back);
        });
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        paint.back(g, menu, width, height, () -> renderPanorama(g, partial));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        for (MenuPart p : menu.parts())
            if (!p.kind().equals(MenuPart.BUTTON)) paint.part(g, p, width, height, true, false, 0);
        for (var r : renderables) r.render(g, mx, my, partial);
        // the game has to be named somewhere
        String version =
                "Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().getName();
        g.drawString(font, version, 3, height - 10, Ui.fade(Ui.muted(), 0.7f));
    }

    @Override
    public void removed() {
        paint.stop();
        MenuScale.back(minecraft());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private final class PartButton extends Button {
        private final MenuPart part;
        private float glow;

        PartButton(MenuPart p) {
            super(
                    p.left(MenuScreen.this.width),
                    p.top(MenuScreen.this.height),
                    p.w(),
                    p.h(),
                    Component.literal(MenuPaint.words(p)),
                    b -> act(p),
                    DEFAULT_NARRATION);
            part = p;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            boolean lit = active && isHoveredOrFocused();
            glow = Mth.clamp(glow + (lit ? 0.12f : -0.09f), 0, 1);
            paint.part(g, part, MenuScreen.this.width, MenuScreen.this.height, active, lit, Ui.settle(glow));
        }
    }
}
