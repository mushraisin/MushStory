package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiCard;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Locations (D214): empty worlds beside the usual one, to build what a cutscene needs. */
final class StagesScreen extends Screen implements Side.On, TopBar.On {
    private static final int TOP = 40, ROW = 46;
    /** What a new one begins with; the names are those of the server. */
    private static final List<String> GROUNDS =
            List.of("COPY", "EMPTY", "FLAT", "PLAIN", "FOREST", "DESERT", "SNOW", "MOUNTAIN", "SHORE");

    private static final double[] HOURS = {6, 9, 12, 16, 18.5, 21, 0};

    private final Screen back;
    private final EditorSession session;
    private final CardList list = new CardList();
    private NameCard naming;
    private String message = "", sure = "";
    private int first;
    private TopBar bar;

    StagesScreen(Screen back, EditorSession session) {
        super(Component.translatable("mce.editor.home.stages"));
        this.back = back;
        this.session = session;
    }

    private static Item item(String ground) {
        return switch (ground) {
            case "COPY" -> Items.MAP;
            case "FLAT" -> Items.GRASS_BLOCK;
            case "PLAIN" -> Items.POPPY;
            case "FOREST" -> Items.OAK_SAPLING;
            case "DESERT" -> Items.CACTUS;
            case "SNOW" -> Items.SNOW_BLOCK;
            case "MOUNTAIN" -> Items.STONE;
            case "SHORE" -> Items.WATER_BUCKET;
            default -> Items.SMOOTH_STONE;
        };
    }

    private static String word(String ground, String of) {
        return I18n.get("mce.editor.stage." + of + "." + ground.toLowerCase(java.util.Locale.ROOT));
    }

    private int left() {
        return session.side.left(width);
    }

    @Override
    public void go(Runnable then) {
        then.run();
    }

    @Override
    public String here() {
        return "stages";
    }

    @Override
    public boolean busy() {
        return naming != null;
    }

    private int split() {
        return left() + Math.clamp((width - left()) / 2 - 20, 150, 250);
    }

    @Override
    protected void init() {
        session.listen(l -> rebuildWidgets(), d -> {}, r -> message = EditorText.result(r));
        bar = new TopBar(this, left(), this::addRenderableWidget).back(this::onClose);
        list.begin(split() + 14, TOP, width - 4, height - 20);
        for (String g : GROUNDS) {
            UiCard c = new UiCard(Icon.PLANET, Component.translatable("mce.editor.stage.ground." + g.toLowerCase(java.util.Locale.ROOT)), word(g, "about"), 0, 0, list.wide, CardList.BIG, () -> make(g));
            list.add(c.thing(new ItemStack(item(g))));
        }
        list.head(I18n.get("mce.editor.stage.new"));
        list.show(this::addWidget, "");
        List<JsonObject> all = session.known.stages();
        first = Math.clamp(first, 0, Math.max(0, all.size() - fits()));
        for (int i = first; i < all.size() && i < first + fits(); i++) row(all.get(i), y(i));
        if (away()) {
            int w = Math.min(split() - left() - 12, 200);
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.stage.back"), left() + 12, height - 38, w, 18, () -> session.travel("", null))
                    .icon(Icon.BACK));
        }
        if (naming == null) return;
        for (var w : children()) if (w instanceof net.minecraft.client.gui.components.AbstractWidget b) b.active = false;
        naming.put(this::addRenderableWidget, font, width, height);
    }

    private static boolean away() {
        return Minecraft.getInstance().level.dimension().location().toString().startsWith("mce:stage");
    }

    private int fits() {
        return Math.max(1, (height - 40 - TOP - 14) / ROW);
    }

    private int y(int i) {
        return TOP + 14 + (i - first) * ROW;
    }

    private void row(JsonObject o, int y) {
        String id = o.get("id").getAsString();
        int right = split() - 4;
        UiButton bin = new UiButton(Component.translatable("mce.editor.delete"), right -= 18, y + 24, 18, 18, () -> {
            if (sure.equals(id)) session.request("stage", "delete", id);
            else {
                sure = id;
                message = I18n.get("mce.editor.stage.sure", o.get("label").getAsString());
            }
        });
        bin.setTooltip(Tooltip.create(Component.translatable("mce.editor.delete")));
        addRenderableWidget(bin.icon(Icon.TRASH));
        int now = o.get("weather").getAsInt();
        UiButton sky = new UiButton(Component.translatable("mce.editor.stage.weather." + now), right -= 62, y + 24, 60, 18,
                () -> session.request("stage", "weather", id + " " + (now + 1) % 3));
        sky.setTooltip(Tooltip.create(Component.translatable("mce.editor.stage.weather")));
        addRenderableWidget(sky);
        double hour = o.get("hour").getAsDouble();
        UiButton clock = new UiButton(Component.literal(clock(hour)), right -= 40, y + 24, 38, 18, () -> session.request("stage", "hour", id + " " + next(hour)));
        clock.setTooltip(Tooltip.create(Component.translatable("mce.editor.stage.hour")));
        addRenderableWidget(clock);
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.stage.go"), left() + 14, y + 24, right - left() - 16, 18, () -> session.travel(id, null))
                .icon(Icon.TELEPORT));
    }

    private static String clock(double hour) {
        int m = (int) Math.round(hour * 60) % 1440;
        return String.format("%d:%02d", m / 60, m % 60);
    }

    private static double next(double hour) {
        for (int i = 0; i < HOURS.length; i++) if (Math.abs(HOURS[i] - hour) < 0.01) return HOURS[(i + 1) % HOURS.length];
        for (double h : HOURS) if (h > hour) return h;
        return HOURS[0];
    }

    private void make(String ground) {
        String usual = word(ground, "ground");
        naming = new NameCard(I18n.get("mce.editor.stage.new") + ": " + usual, usual, null, session, (id, name) -> {
            naming = null;
            String made = NewVariable.id(name.replace(':', ' '), "x");
            String at = made == null ? "location" : made.substring(2);
            session.request("stage", "new", ground + " " + at + " " + (name.isBlank() ? usual : name.strip()));
            minecraft.setScreen(null); // the author is there next, or sees how it is copied
        }, () -> {
            naming = null;
            rebuildWidgets();
        });
        rebuildWidgets();
    }

    @Override
    public void tick() {
        if (naming != null) naming.tick(this);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        return naming != null && naming.key(code) || super.keyPressed(code, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (naming != null) return true;
        if (mx > split() + 8) list.scroll(-dy * 24, true);
        else {
            first -= (int) Math.signum(dy);
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        bar.render(g, Icon.PLANET, title.getString(), false);
        g.drawString(font, Ui.fit(font, I18n.get("mce.editor.stage.help"), width - left() - 24), left() + 12, 26, Ui.muted());
        g.drawString(font, I18n.get("mce.editor.stage.mine"), left() + 12, TOP, Ui.soft());
        g.fill(split() + 4, TOP, split() + 5, height - 20, Ui.line());
        List<JsonObject> all = session.known.stages();
        if (all.isEmpty()) {
            int y = TOP + 16;
            for (var l : font.split(Component.translatable("mce.editor.stage.empty"), split() - left() - 20)) {
                g.drawString(font, l, left() + 12, y, Ui.muted());
                y += 10;
            }
        }
        for (int i = first; i < all.size() && i < first + fits(); i++) about(g, all.get(i), y(i));
        list.render(g, font, naming == null ? mx : -1, naming == null ? my : -1, partial);
        if (!message.isEmpty()) {
            int from = left() + 12;
            g.drawString(font, Ui.fit(font, message, width - 12 - from), from, height - 14, message.startsWith("!") ? Ui.red() : Ui.gold());
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, naming == null ? 0 : 200);
        if (naming != null) naming.back(g, font);
        for (var w : renderables) if (naming == null || !(w instanceof UiButton b) || b.active) w.render(g, mx, my, partial);
        g.pose().popPose();
    }

    private void about(GuiGraphics g, JsonObject o, int y) {
        g.renderItem(new ItemStack(item(o.get("ground").getAsString())), left() + 14, y + 3);
        int room = split() - left() - 44;
        g.drawString(font, Ui.fit(font, o.get("label").getAsString(), room), left() + 36, y + 2, Ui.text());
        String used = StreamSupport.stream(o.getAsJsonArray("scenes").spliterator(), false)
                .map(JsonElement::getAsString)
                .map(s -> session.known.called("scene", s))
                .collect(Collectors.joining(", "));
        used = used.isEmpty() ? I18n.get("mce.editor.stage.unused") : I18n.get("mce.editor.stage.used", used);
        g.drawString(font, Ui.fit(font, used, room), left() + 36, y + 13, Ui.muted());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }
}
