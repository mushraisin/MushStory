package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiCard;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A new event begins with one question: when does it happen (D137)? */
final class WhenScreen extends Screen {
    /** Gets the kind of event and, for a deed, what the player does. */
    interface Then {
        void take(String when, String does, String name);
    }

    private static final Map<String, Icon> ICONS = Map.of(
            "join", Icon.START,
            "enter", Icon.REACH,
            "exit", Icon.LEAVE,
            "inside", Icon.FIELD,
            "look", Icon.EYE,
            "use", Icon.POINTER,
            "has", Icon.COLLECT,
            "hour", Icon.WAIT,
            "says", Icon.TALK);

    /** What the player does, shown by things of the game. */
    private static final Map<String, Item> THINGS = Map.ofEntries(
            Map.entry("sleep", Items.RED_BED),
            Map.entry("eat", Items.BREAD),
            Map.entry("get", Items.BUNDLE),
            Map.entry("craft", Items.CRAFTING_TABLE),
            Map.entry("mine", Items.IRON_PICKAXE),
            Map.entry("build", Items.BRICKS),
            Map.entry("kill", Items.IRON_SWORD),
            Map.entry("edge", Items.TOTEM_OF_UNDYING),
            Map.entry("giant", Items.WITHER_SKELETON_SKULL),
            Map.entry("breed", Items.WHEAT),
            Map.entry("target", Items.TARGET),
            Map.entry("tame", Items.BONE),
            Map.entry("trade", Items.EMERALD),
            Map.entry("treat", Items.GLISTERING_MELON_SLICE),
            Map.entry("die", Items.SKELETON_SKULL),
            Map.entry("lose", Items.NAME_TAG),
            Map.entry("break", Items.WOODEN_AXE),
            Map.entry("hurt", Items.ARROW),
            Map.entry("place", Items.COMPASS),
            Map.entry("chest", Items.CHEST),
            Map.entry("walk", Items.LEATHER_BOOTS),
            Map.entry("world", Items.OBSIDIAN),
            Map.entry("harvest", Items.CARROT),
            Map.entry("use", Items.LEVER),
            Map.entry("drop", Items.HOPPER),
            Map.entry("smelt", Items.FURNACE),
            Map.entry("hit", Items.WOODEN_SWORD),
            Map.entry("ride", Items.SADDLE),
            Map.entry("fish", Items.FISHING_ROD));

    private final Screen back;
    private final Then then;
    private final CardList list = new CardList();
    /** All other conditions. */
    private final SuggestBox box = new SuggestBox();

    WhenScreen(Screen back, Then then) {
        super(Component.translatable("mce.editor.when"));
        this.back = back;
        this.then = then;
    }

    @Override
    protected void init() {
        list.begin(14, 28, width, height - 30);
        for (String w : TriggerPieces.WHEN.split(" ")) {
            if (w.matches("does|fact|signal")) continue; // below, with what they are about
            String name = DocWords.large(EditorText.value("when", w));
            list.add(new UiCard(
                    ICONS.getOrDefault(w, Icon.TRIGGER),
                    Component.literal(name),
                    I18n.get("mce.editor.when." + w),
                    0,
                    0,
                    list.wide,
                    CardList.BIG - 10,
                    () -> take(w, "", name)));
        }
        list.head(I18n.get("mce.editor.when.happens"));
        for (String d : TriggerPieces.DOES.split(" ")) {
            String name = DocWords.deed(d);
            small(Component.literal(name), () -> take("does", d, name)).thing(new ItemStack(THINGS.getOrDefault(d, Items.PAPER)));
        }
        list.head(I18n.get("mce.editor.when.deeds"));
        WhenFacts.ALL.forEach((about, facts) -> {
            for (WhenFacts.Fact f : facts) {
                String key = "mce.editor.when.if." + f.name();
                Item shown = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(f.shown()));
                small(Component.translatable(key), () -> take("fact", f.name(), I18n.get(key)))
                        .thing(new ItemStack(shown));
            }
            list.head(I18n.get("mce.editor.when." + about));
        });
        small(Component.translatable("mce.editor.when.any"), () -> box.which(Pieces.CONDITIONS, p -> take(
                        "fact", p.label(), AddMenu.words(p))))
                .thing(new ItemStack(Items.COMPARATOR));
        small(Component.translatable("mce.editor.when.signal"), () -> take("signal", "", I18n.get("mce.editor.when.signal")))
                .thing(new ItemStack(Items.BELL));
        list.head(I18n.get("mce.editor.when.other"));
        list.show(this::addWidget, "");
        addRenderableWidget(
                new UiButton(Component.translatable("gui.cancel"), width - 94, height - 24, 80, 18, this::onClose));
    }

    private UiCard small(Component name, Runnable then) {
        UiCard c = new UiCard(Icon.TRIGGER, name, "", 0, 0, list.wide, CardList.SMALL, then);
        list.add(c);
        return c;
    }

    private void take(String when, String does, String name) {
        Minecraft.getInstance().setScreen(back);
        then.take(when, does, name);
    }

    /**
     * What was chosen, written into a new event.
     *
     * @param does what the player does, or for a fact its name in {@link WhenFacts} or that of a condition
     */
    static void put(DocTree tree, String when, String does, Suggest.Known known) {
        tree.doc.addProperty("when", when);
        if (when.equals("fact") && !does.isEmpty())
            tree.doc.add("require", Pieces.make(WhenFacts.piece(does), tree, known, null));
        else if (!does.isEmpty()) tree.doc.addProperty("does", does);
        TriggerPieces.fit(tree);
        if (when.matches("hour|inside|key")) return;
        tree.doc.remove("repeat"); // once for each player
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return box.click(mx, my) || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        return box.key(key) || super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return box.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (box.scroll(mx, my, -(int) Math.signum(dy) * 3)) return true;
        list.scroll(-dy * 24, true);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.backdrop(g, width, height);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawString(font, title, 14, 10, Ui.gold());
        list.render(g, font, box.visible() ? -1 : mx, box.visible() ? -1 : my, partial);
        box.render(g, font, mx, my, width - 10, height - 26);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
