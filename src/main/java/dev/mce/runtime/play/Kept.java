package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.data.model.Hero;
import dev.mce.runtime.bag.BagRules;
import dev.mce.runtime.story.Inventories;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** One of the {@link HeroesRun}: where they are and what they have while somebody else is played. */
final class Kept {
    final Hero.One def;
    /** False for the player themselves when they are not among those to choose from. */
    final boolean listed;

    String level;
    Vec3 at;
    float yaw, health;
    int food = 20, slot;
    /** Everybody has a purse of their own. */
    private int purse;
    /** Null until they are played for the first time. */
    String items;
    /** The backpack and the belt; null for none. */
    String bag;
    /** The character that stands there for them. */
    UUID body;
    /** Where this character stood before the story took them; null for one who came with the story. */
    Vec3 home;
    /** On the way from somewhere far. */
    boolean coming;

    Kept(Hero.One def, boolean listed) {
        this.def = def;
        this.listed = listed;
        health = def.health();
    }

    boolean me() {
        return def.hero().equals(Hero.ME);
    }

    ResourceLocation id() {
        return ResourceLocation.parse(def.hero());
    }

    void stands(ServerLevel in, Vec3 where, float turn) {
        level = in.dimension().location().toString();
        at = where;
        yaw = turn;
    }

    ServerLevel in(MinecraftServer server) {
        ServerLevel l = level == null
                ? null
                : server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(level)));
        return l != null ? l : server.overworld();
    }

    void keep(ServerPlayer p) {
        stands(p.serverLevel(), p.position(), p.getYRot());
        health = p.getHealth();
        food = p.getFoodData().getFoodLevel();
        slot = p.getInventory().selected;
        items = p.getInventory().save(new ListTag()).toString();
        bag = BagRules.keep(p);
        purse = Fragments.in(p);
    }

    /** The player has these things now, and no others. */
    void give(ServerPlayer p) {
        p.getInventory().clearContent();
        BagRules.wear(p, bag);
        Fragments.set(p, purse);
        if (items == null) {
            for (Hero.Thing t : def.items()) Inventories.give(p, t.item(), t.count(), false);
        } else {
            try {
                if (TagParser.parseTag("{all:" + items + "}").get("all") instanceof ListTag all)
                    p.getInventory().load(all);
            } catch (CommandSyntaxException e) {
                throw new IllegalStateException("The saved things cannot be read: " + items, e);
            }
        }
        p.getInventory().selected = slot;
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(slot));
        p.inventoryMenu.broadcastFullState();
        p.setHealth(Math.max(1, Math.min(health, p.getMaxHealth())));
        p.getFoodData().setFoodLevel(food);
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("hero", def.hero());
        o.addProperty("yaw", yaw);
        o.addProperty("health", health);
        o.addProperty("food", food);
        o.addProperty("slot", slot);
        o.addProperty("purse", purse);
        if (level != null) o.addProperty("level", level);
        if (items != null) o.addProperty("items", items);
        if (bag != null) o.addProperty("bag", bag);
        if (body != null) o.addProperty("body", body.toString());
        if (at != null) o.add("at", OwnRun.json(java.util.List.of(at)).get(0));
        if (home != null) o.add("home", OwnRun.json(java.util.List.of(home)).get(0));
        return o;
    }

    void load(JsonObject o) {
        yaw = o.get("yaw").getAsFloat();
        health = o.get("health").getAsFloat();
        food = o.get("food").getAsInt();
        slot = o.get("slot").getAsInt();
        purse = o.has("purse") ? o.get("purse").getAsInt() : 0;
        level = o.has("level") ? o.get("level").getAsString() : null;
        items = o.has("items") ? o.get("items").getAsString() : null;
        bag = o.has("bag") ? o.get("bag").getAsString() : null;
        body = o.has("body") ? UUID.fromString(o.get("body").getAsString()) : null;
        at = o.has("at") ? OwnRun.vec(o.getAsJsonArray("at")) : null;
        home = o.has("home") ? OwnRun.vec(o.getAsJsonArray("home")) : null;
    }
}
