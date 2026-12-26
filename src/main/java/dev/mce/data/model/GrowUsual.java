package dev.mce.data.model;

import dev.mce.data.model.Grow.Gift;
import dev.mce.data.model.Grow.Kind;
import dev.mce.data.model.Grow.Skill;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Skills for a story that says nothing about them (D109, D130). */
public final class GrowUsual {
    private static final String COURAGE = "courage",
            KINDNESS = "kindness",
            LOSS = "loss",
            WONDER = "wonder",
            WORK = "work";

    public static final List<Kind> KINDS = List.of(
            kind(COURAGE, 0xFF8A3C, "blaze_powder"),
            kind(KINDNESS, 0x6FD08C, "glow_berries"),
            kind(LOSS, 0x6E9CFF, "ghast_tear"),
            kind(WONDER, 0xC98BFF, "ender_eye"),
            kind(WORK, 0xF2D35A, "iron_pickaxe"));

    /** Each skill has something else for each kind, and two memories together may give one thing more. */
    public static final List<Skill> SKILLS = List.of(
            skill(
                    "heart",
                    3,
                    one(COURAGE, "health", 2),
                    one(KINDNESS, "recover", 30),
                    one(LOSS, "armor", 2),
                    one(WONDER, "ward", 15),
                    one(WORK, "knock", 15),
                    two(COURAGE, LOSS, "second", 1),
                    two(KINDNESS, KINDNESS, "health", 2)),
            skill(
                    "blade",
                    3,
                    one(COURAGE, "power", 10),
                    one(KINDNESS, "crit", 8),
                    one(LOSS, "rage", 25),
                    one(WONDER, "arrow", 15),
                    one(WORK, "strike", 8),
                    two(COURAGE, LOSS, "leech", 1),
                    two(LOSS, WONDER, "back", 40)),
            skill(
                    "legs",
                    2,
                    one(COURAGE, "speed", 6),
                    one(KINDNESS, "fall", 2),
                    one(LOSS, "quiet", 25),
                    one(WONDER, "jump", 8),
                    one(WORK, "swim", 30),
                    two(WONDER, WORK, "step", 0.5),
                    two(LOSS, LOSS, "sneak", 40)),
            skill(
                    "hands",
                    2,
                    one(COURAGE, "climb", 35),
                    one(KINDNESS, "yield", 10),
                    one(LOSS, "push", 0.5),
                    one(WONDER, "reach", 0.5),
                    one(WORK, "mining", 12),
                    two(WORK, WORK, "yield", 15),
                    two(COURAGE, WONDER, "far", 0.5)),
            skill(
                    "eyes",
                    2,
                    one(COURAGE, "focus", 40),
                    one(KINDNESS, "light", 50),
                    one(LOSS, "back", 20),
                    one(WONDER, "luck", 1),
                    one(WORK, "learn", 20),
                    two(WONDER, WORK, "yield", 15),
                    two(COURAGE, COURAGE, "crit", 10)),
            skill(
                    "will",
                    2,
                    one(COURAGE, "fear", 30),
                    one(KINDNESS, "hunger", 25),
                    one(LOSS, "rage", 15),
                    one(WONDER, "breath", 1),
                    one(WORK, "burn", 30),
                    two(COURAGE, KINDNESS, "recover", 30),
                    two(LOSS, LOSS, "second", 1)),
            skill(
                    "care",
                    2,
                    one(COURAGE, "care", 25),
                    one(KINDNESS, "mend", 40),
                    one(LOSS, "dressing", 50),
                    one(WONDER, "recover", 20),
                    one(WORK, "health", 1),
                    two(KINDNESS, KINDNESS, "leech", 1),
                    two(KINDNESS, WORK, "care", 40)),
            skill(
                    "pack",
                    2,
                    one(COURAGE, "slot", 1),
                    one(KINDNESS, "trade", 15),
                    one(LOSS, "light", 30),
                    one(WONDER, "hunger", 15),
                    one(WORK, "bag", 1),
                    two(WONDER, WORK, "speed", 5),
                    two(KINDNESS, WORK, "trade", 15)));

    private GrowUsual() {}

    private static Kind kind(String id, int color, String item) {
        return new Kind(id, "mce.grow.kind." + id, color, ResourceLocation.withDefaultNamespace(item));
    }

    private static Gift one(String kind, String what, double much) {
        return new Gift(Optional.of(kind), Optional.empty(), what, much);
    }

    private static Gift two(String kind, String with, String what, double much) {
        return new Gift(Optional.of(kind), Optional.of(with), what, much);
    }

    /** What stands for a skill where there is no picture of it. */
    private static net.minecraft.resources.ResourceLocation sign(String id) {
        return net.minecraft.resources.ResourceLocation.withDefaultNamespace(
                switch (id) {
                    case "heart" -> "golden_apple";
                    case "blade" -> "iron_sword";
                    case "legs" -> "leather_boots";
                    case "hands" -> "iron_pickaxe";
                    case "eyes" -> "spyglass";
                    case "will" -> "clock";
                    case "care" -> "honey_bottle";
                    case "pack" -> "bundle";
                    default -> "nether_star";
                });
    }

    private static Skill skill(String id, int holds, Gift... gives) {
        String name = "mce.grow.skill." + id;
        return new Skill(id, name, Optional.of(name + ".about"), holds, List.of(gives), List.of(), Optional.of(sign(id)), Optional.empty());
    }
}
