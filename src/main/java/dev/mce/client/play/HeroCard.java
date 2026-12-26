package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Hero;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * What the client knows about one of those who can be played (D91).
 *
 * @param doing what they are busy with
 * @param near what they do when the moth has come to them
 * @param taken what they do when they are chosen
 */
record HeroCard(
        int index,
        String hero,
        String name,
        String about,
        Optional<ResourceLocation> doing,
        Optional<ResourceLocation> near,
        Optional<ResourceLocation> taken,
        JsonObject isle) {

    static HeroCard of(JsonObject h, int i, UnaryOperator<String> text) {
        String hero = h.get("hero").getAsString();
        String name = hero.equals(Hero.ME)
                ? Minecraft.getInstance().player.getGameProfile().getName()
                : h.has("name") ? text.apply(h.get("name").getAsString()) : hero;
        return new HeroCard(
                i,
                hero,
                name,
                h.has("about") ? text.apply(h.get("about").getAsString()) : "",
                id(h, "doing"),
                id(h, "near"),
                id(h, "taken"),
                h.has("isle") ? h.getAsJsonObject("isle") : null);
    }

    private static Optional<ResourceLocation> id(JsonObject h, String field) {
        return Optional.ofNullable(h.get(field)).map(d -> ResourceLocation.parse(d.getAsString()));
    }
}
