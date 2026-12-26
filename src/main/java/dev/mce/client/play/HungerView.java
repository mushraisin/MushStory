package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.runtime.play.HungerRun;
import dev.mce.runtime.play.MealKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** What the client knows of {@link HungerRun}; {@link BeltView} shows it. */
final class HungerView extends PlayView {
    /** Something the player has eaten that still helps, and how much of its time is left. */
    record Fed(ItemStack of, float left) {}

    final List<Fed> fed = new ArrayList<>();
    private final List<ResourceLocation> meals = new ArrayList<>();
    private boolean on, warm, mends, hot, gives;
    private int full;

    @Override
    void on(JsonObject o) {
        if (o.has("type")) {
            on = !o.has("on") || o.get("on").getAsBoolean();
            gives = !o.has("gives") || o.get("gives").getAsBoolean();
            hot = !o.has("warm") || o.get("warm").getAsBoolean();
            return;
        }
        if (o.has("growls")) {
            MceSounds.play("stomach", 0.95f + (float) Math.random() * 0.1f, 0.5f);
            return;
        }
        full = o.get("full").getAsInt();
        warm = o.get("warm").getAsInt() > 0;
        mends = o.get("mends").getAsBoolean();
        fed.clear();
        for (var e : o.getAsJsonArray("gives")) {
            JsonObject f = e.getAsJsonObject();
            var item = BuiltInRegistries.ITEM.get(
                    ResourceLocation.parse(f.get("item").getAsString()));
            fed.add(new Fed(new ItemStack(item), f.get("left").getAsFloat()));
        }
        meals.clear();
        o.getAsJsonArray("meals").forEach(m -> meals.add(ResourceLocation.parse(m.getAsString())));
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        on = warm = mends = false;
        fed.clear();
        meals.clear();
    }

    /** The last meal still warms. */
    boolean warm() {
        return on && warm;
    }

    /** Health comes back now. */
    boolean mends() {
        return on && mends;
    }

    /** How full the player is, 0 to 1. */
    float full(int food) {
        return on ? full / 100f : food / (float) HungerRun.FULL;
    }

    void onTooltip(ItemTooltipEvent e) {
        var of = e.getItemStack();
        if (!on || e.getEntity() == null || of.getFoodProperties(e.getEntity()) == null) return;
        if (hot && of.is(HungerRun.HOT))
            e.getToolTip().add(Component.translatable("mce.hunger.hot").withStyle(ChatFormatting.GOLD));
        if (gives)
            MealKind.of(of)
                    .ifPresent(k -> e.getToolTip()
                            .add(Component.translatable("mce.hunger.gives", GrowCard.gift(k.gives, k.much), k.minutes)
                                    .withStyle(ChatFormatting.BLUE)));
        double worth = HungerRun.worth(meals, BuiltInRegistries.ITEM.getKey(of.getItem()));
        if (worth < 1)
            e.getToolTip()
                    .add(Component.translatable("mce.hunger.bored", Math.round(worth * 100))
                            .withStyle(ChatFormatting.GRAY));
    }
}
