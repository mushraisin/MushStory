package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.runtime.bag.Carried;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** The window of the bag in place of the one of the game (D102). */
final class BagView extends PlayView {
    final BeltView belt;
    final KeyMapping turn;
    private final BagWindow window = new BagWindow(this);
    private final BeltKeys keys = new BeltKeys();
    private boolean on;

    private final PurseView money;
    final InventoryDoors doors = new InventoryDoors();

    BagView(BeltView belt, PurseView money, KeyMapping turn) {
        this.belt = belt;
        this.money = money;
        this.turn = turn;
        belt.inBag = () -> Minecraft.getInstance().screen instanceof BagScreen || window.on();
    }

    void listen(IEventBus bus) {
        bus.addListener(ClientTickEvent.Pre.class, e -> keys.before());
        bus.addListener(RenderGuiLayerEvent.Post.class, belt::onLayerDone);
        bus.addListener(ScreenEvent.Opening.class, this::onOpening);
        bus.addListener(ScreenEvent.Init.Pre.class, window::onBefore);
        bus.addListener(ScreenEvent.Init.Post.class, window::onAfter);
        bus.addListener(ScreenEvent.Init.Post.class, doors::onInit);
        bus.addListener(ScreenEvent.Closing.class, window::onClosing);
        bus.addListener(ScreenEvent.Render.Pre.class, window::onDraw);
        bus.addListener(ContainerScreenEvent.Render.Foreground.class, window::onSlots);
        bus.addListener(ScreenEvent.Render.Post.class, window::onDrawn);
        bus.addListener(ScreenEvent.MouseButtonPressed.Pre.class, window::onClick);
        bus.addListener(ScreenEvent.MouseButtonReleased.Pre.class, window::onRelease);
        bus.addListener(ScreenEvent.KeyPressed.Pre.class, window::onKey);
    }

    /** The player has a purse, and it is to be seen beside the bag. */
    boolean purse() {
        return money.there();
    }

    boolean active() {
        var p = Minecraft.getInstance().player;
        return on && p != null && Carried.of(p).rules() != null;
    }

    @Override
    void tick(net.minecraft.client.player.LocalPlayer p, boolean free) {
        window.tick();
        keys.tick(p);
    }

    @Override
    void on(JsonObject o) {
        on = !o.has("on") || o.get("on").getAsBoolean();
    }

    @Override
    void off(JsonObject o) {
        on = false;
    }

    @Override
    void reset() {
        on = false;
        window.forget();
    }

    private void onOpening(ScreenEvent.Opening e) {
        Minecraft mc = Minecraft.getInstance();
        if (!active()) return;
        if (e.getNewScreen() instanceof InventoryScreen && !mc.player.hasInfiniteMaterials())
            e.setNewScreen(new BagScreen(this, null, e.getNewScreen().getTitle()));
        else if (e.getNewScreen() instanceof ContainerScreen s)
            e.setNewScreen(new BagScreen(this, s.getMenu(), s.getTitle()));
    }
}
