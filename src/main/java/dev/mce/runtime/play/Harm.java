package dev.mce.runtime.play;

import dev.mce.data.model.Wounds;
import dev.mce.data.model.Wounds.Kind;
import dev.mce.data.model.Wounds.Part;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.phys.Vec3;

/** Which wounds come of a harm in the game (D99): by what did it, how hard it was and what the player wears. */
final class Harm {
    /** What becomes of one part. */
    record Hit(Part part, Kind kind, int power) {}

    /** What strikes without an edge: bones break, and a light blow leaves nothing. */
    private static final Set<EntityType<?>> BLUNT = Set.of(
            EntityType.IRON_GOLEM,
            EntityType.RAVAGER,
            EntityType.WARDEN,
            EntityType.HOGLIN,
            EntityType.ZOGLIN,
            EntityType.GOAT,
            EntityType.SLIME,
            EntityType.MAGMA_CUBE);

    /** What bites low. */
    private static final Set<EntityType<?>> LOW = Set.of(
            EntityType.WOLF, EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.SILVERFISH, EntityType.ENDERMITE);

    private static final List<Part> LEGS = List.of(Part.LEG_RIGHT, Part.LEG_LEFT);

    private Harm() {}

    /** What pricks or burns a little again and again; it counts together. */
    static Kind slow(DamageSource by) {
        if (by.is(DamageTypes.CACTUS) || by.is(DamageTypes.SWEET_BERRY_BUSH)) return Kind.CUT;
        boolean once = by.is(DamageTypeTags.IS_PROJECTILE) || by.is(DamageTypeTags.IS_EXPLOSION);
        return by.is(DamageTypeTags.IS_FIRE) && !once ? Kind.BURN : null;
    }

    /** Where fire or thorns get the player: what they stand on burns the feet. */
    static Part slowly(DamageSource by, Random random) {
        boolean low =
                by.is(DamageTypes.HOT_FLOOR) || by.is(DamageTypes.CAMPFIRE) || by.is(DamageTypes.SWEET_BERRY_BUSH);
        return low ? LEGS.get(random.nextInt(2)) : Part.EACH.get(random.nextInt(Part.EACH.size()));
    }

    /** The rule of the author for what did it: a character, the kind of damage or the creature. */
    static Optional<Wounds.Harm> rule(DamageSource by, Wounds rules) {
        if (rules.harms().isEmpty()) return Optional.empty();
        List<ResourceLocation> who = new ArrayList<>();
        by.typeHolder().unwrapKey().ifPresent(k -> who.add(k.location()));
        for (Entity e : new Entity[] {by.getEntity(), by.getDirectEntity()}) {
            if (e instanceof NpcEntity n) n.npcId().ifPresent(who::add);
            if (e != null) who.add(EntityType.getKey(e.getType()));
        }
        return rules.harms().stream().filter(h -> who.contains(h.by())).findFirst();
    }

    /** The author has said how often, armour does not change it. */
    static List<Hit> of(ServerPlayer p, DamageSource by, Wounds.Harm rule, Random random) {
        if (random.nextDouble() >= rule.chance()) return List.of();
        Part part = rule.part().orElseGet(() -> place(p, by, random));
        List<Part> all = Part.EACH.stream().filter(part::has).toList();
        return List.of(new Hit(all.get(random.nextInt(all.size())), rule.kind(), rule.power()));
    }

    /** @return nothing when they were lucky or the armour held */
    static List<Hit> of(ServerPlayer p, DamageSource by, float much, Wounds rules, Random random) {
        double chance = rules.chance();
        if (by.is(DamageTypeTags.IS_FALL)) {
            if (!rules.falls()) return List.of();
            boolean spike = by.is(DamageTypes.STALAGMITE);
            int power = much >= 14 ? 3 : much >= 8 ? 2 : 1;
            if (random.nextDouble() > (much - 2) / 6 * chance) return List.of();
            Part leg = LEGS.get(random.nextInt(2)), other = leg == Part.LEG_LEFT ? Part.LEG_RIGHT : Part.LEG_LEFT;
            if (spike) return List.of(new Hit(leg, Kind.CUT, Math.min(3, power + 1)));
            Hit first = new Hit(leg, Kind.BROKEN, power);
            return power == 3 ? List.of(first, new Hit(other, Kind.BROKEN, 1)) : List.of(first);
        }
        if (by.is(DamageTypes.LIGHTNING_BOLT)
                || by.is(DamageTypes.FIREBALL)
                || by.is(DamageTypes.UNATTRIBUTED_FIREBALL))
            return rules.burns() ? one(p, by, much + 3, Kind.BURN, chance, random) : List.of();
        if (!rules.hits()) return List.of();
        if (by.is(DamageTypeTags.IS_EXPLOSION)) return blast(p, by, much, rules, random);
        if (by.is(DamageTypes.FLY_INTO_WALL) || by.is(DamageTypes.FALLING_ANVIL) || by.is(DamageTypes.FALLING_BLOCK))
            return kept(
                    p,
                    new Hit(random.nextInt(3) == 0 ? Part.HEAD : arm(random), Kind.BROKEN, power(much)),
                    chance,
                    random);
        if (by.is(DamageTypes.FALLING_STALACTITE))
            return kept(p, new Hit(Part.HEAD, Kind.CUT, power(much)), chance, random);
        Entity who = by.getDirectEntity();
        if (who == null || by.is(DamageTypes.THORNS) || by.is(DamageTypes.MAGIC) || by.is(DamageTypes.INDIRECT_MAGIC))
            return List.of();
        boolean blunt = BLUNT.contains(who.getType()) || by.is(DamageTypes.SONIC_BOOM);
        if (blunt && much < 6) return List.of();
        return one(p, by, much, blunt ? Kind.BROKEN : Kind.CUT, chance, random);
    }

    /** A graze seldom leaves a wound, a hard blow nearly always. */
    private static List<Hit> one(ServerPlayer p, DamageSource by, float much, Kind kind, double chance, Random random) {
        return kept(p, new Hit(place(p, by, random), kind, power(much)), chance * (much - 2) / 13, random);
    }

    /** Burns on the side of it, and something hard that flew around. */
    private static List<Hit> blast(ServerPlayer p, DamageSource by, float much, Wounds rules, Random random) {
        if (much < 3) return List.of();
        List<Hit> out = new ArrayList<>();
        double chance = rules.chance() * much / 10;
        if (rules.burns()) out.addAll(kept(p, new Hit(place(p, by, random), Kind.BURN, power(much)), chance, random));
        Part hit = place(p, by, random);
        if (out.stream().noneMatch(h -> h.part == hit))
            out.addAll(
                    kept(p, new Hit(hit, much >= 12 ? Kind.BROKEN : Kind.CUT, power(much - 3)), chance * 0.8, random));
        return out;
    }

    private static int power(float much) {
        return much >= 12 ? 3 : much >= 7 ? 2 : 1;
    }

    private static List<Hit> kept(ServerPlayer p, Hit hit, double chance, Random random) {
        return random.nextDouble() < chance * (1 - armour(p, hit.part)) ? List.of(hit) : List.of();
    }

    /** A helmet keeps the head, a chestplate the body and the arms, leggings and boots the legs. */
    private static double armour(ServerPlayer p, Part part) {
        int points = switch (part) {
            case HEAD -> points(p, EquipmentSlot.HEAD) * 2;
            case LEG_LEFT, LEG_RIGHT -> points(p, EquipmentSlot.LEGS) + points(p, EquipmentSlot.FEET) / 2;
            default -> points(p, EquipmentSlot.CHEST);
        };
        return Math.min(0.75, points * 0.1);
    }

    private static int points(ServerPlayer p, EquipmentSlot slot) {
        return p.getItemBySlot(slot).getItem() instanceof ArmorItem a ? a.getDefense() : 0;
    }

    private static Part arm(Random random) {
        return random.nextBoolean() ? Part.ARM_RIGHT : Part.ARM_LEFT;
    }

    /** An arrow hits where it comes to, a blow anywhere; the side is the one it comes from. */
    private static Part place(ServerPlayer p, DamageSource by, Random random) {
        Vec3 from = by.getSourcePosition();
        double turn = Math.toRadians(p.getYRot());
        boolean right = from == null || random.nextInt(4) == 0
                ? random.nextBoolean()
                : (from.x - p.getX()) * -Math.cos(turn) + (from.z - p.getZ()) * -Math.sin(turn) > 0;
        double high = by.getDirectEntity() instanceof Projectile a
                ? (a.getY() - p.getY()) / p.getBbHeight()
                : 0.2 + random.nextDouble() * 0.68;
        if (by.getEntity() != null && LOW.contains(by.getEntity().getType())) high = 0.2;
        if (high > 0.8) return Part.HEAD;
        if (high < 0.42) return right ? Part.LEG_RIGHT : Part.LEG_LEFT;
        return random.nextInt(5) < 2 ? Part.BODY : right ? Part.ARM_RIGHT : Part.ARM_LEFT;
    }
}
