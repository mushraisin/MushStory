package dev.mce.client.scene;

import dev.mce.data.model.Prop;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.CarryPayloads;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Things of a live scene that the player can strike (D278): what is left of them, and how they take a blow. */
public final class Targets {
    private static final int SHAKES = 8;

    /** Where one of them is in this tick. */
    record Seen(Prop prop, Vec3 at, double wide) {}

    private int scene = -1;
    private final Map<String, Integer> left = new HashMap<>(), hit = new HashMap<>();
    private List<Seen> seen = List.of();
    private final List<CarryPayloads.Struck> news = new ArrayList<>();

    /** The news may come before the scene does. */
    public void onStruck(CarryPayloads.Struck s) {
        if (s.scene() != scene) {
            scene = s.scene();
            left.clear();
            hit.clear();
        }
        left.put(s.prop(), s.left());
        if (s.now()) news.add(s);
    }

    /** @param now those of the scene that plays; {@code of} is its number */
    void tick(int of, List<Seen> now) {
        if (of != scene) {
            scene = of;
            left.clear();
            hit.clear();
        }
        for (CarryPayloads.Struck s : news) seen.stream().filter(x -> x.prop.id().equals(s.prop())).findFirst().ifPresent(x -> shows(x, s.left()));
        news.clear();
        seen = now;
        hit.values().removeIf(t -> t <= 0);
        hit.replaceAll((k, t) -> t - 1);
    }

    void clear() {
        seen = List.of();
        news.clear();
        left.clear();
        hit.clear();
        scene = -1;
    }

    boolean broken(String prop) {
        return left.getOrDefault(prop, 1) <= 0;
    }

    /** How near it is to breaking, 0 to 1. */
    float worn(Prop p) {
        int all = p.target().orElseThrow().hits();
        return 1 - Math.clamp(left.getOrDefault(p.id(), all) / (float) all, 0, 1);
    }

    /** It trembles after a blow: 1 at once, 0 when it is over. */
    float shakes(String prop, float partial) {
        return Math.max(0, hit.getOrDefault(prop, 0) - partial) / SHAKES;
    }

    private void shows(Seen s, int left) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        boolean over = left <= 0;
        if (!over) hit.put(s.prop.id(), SHAKES);
        ParticleOptions dust = dust(s.prop);
        var r = level.random;
        int n = over ? (int) Math.min(160, 40 + s.wide * 30) : 10;
        for (int i = 0; i < n; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize(), at = s.at.add(d.scale(s.wide * (over ? r.nextDouble() : 0.9)));
            double fast = over ? 0.25 + r.nextDouble() * 0.3 : 0.15;
            level.addAlwaysVisibleParticle(over && i % 4 == 1 ? ParticleTypes.POOF : i % 3 == 0 ? ParticleTypes.CRIT : dust, true, at.x, at.y, at.z, d.x * fast, d.y * fast + 0.05, d.z * fast);
        }
        // near the eyes a burst of the game would cover everything
        if (over && s.wide > 2) level.addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, true, s.at.x, s.at.y, s.at.z, 0, 0, 0);
        level.playLocalSound(s.at.x, s.at.y, s.at.z, over ? SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, over ? 2 : 1.4f, over ? 0.8f : 1, false);
        if (over) level.playLocalSound(s.at.x, s.at.y, s.at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.4f, 1.3f, false);
    }

    private static ParticleOptions dust(Prop p) {
        try {
            if (p.block().isPresent())
                return new BlockParticleOption(
                        ParticleTypes.BLOCK,
                        BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), p.block().get(), false).blockState());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return ParticleTypes.POOF;
        }
        ItemStack item = p.item().map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i))).orElse(ItemStack.EMPTY);
        return item.isEmpty() ? ParticleTypes.POOF : new ItemParticleOption(ParticleTypes.ITEM, item);
    }

    /** The player strikes: the nearest of them that is before them, and not behind a wall. */
    public void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!e.isAttack() || e.isCanceled() || p == null || p.isSpectator() || seen.isEmpty()) return;
        Vec3 eye = p.getEyePosition(), way = p.getViewVector(1);
        double reach = p.entityInteractionRange(), best = reach + 1;
        var wall = Minecraft.getInstance().hitResult;
        if (wall != null && wall.getType() != net.minecraft.world.phys.HitResult.Type.MISS) best = wall.getLocation().distanceTo(eye) + 0.4;
        Seen to = null;
        for (Seen s : seen) {
            if (broken(s.prop.id())) continue;
            Vec3 d = s.at.subtract(eye);
            double along = d.dot(way), aside = Math.sqrt(Math.max(0, d.lengthSqr() - along * along)), wide = s.wide + 0.1;
            if (aside > wide || along < -wide) continue;
            double at = Math.max(0, along - Math.sqrt(wide * wide - aside * aside)); // where the look goes into it
            if (at >= Math.min(best, reach + 0.5)) continue;
            best = at;
            to = s;
        }
        if (to == null) return;
        PacketDistributor.sendToServer(new CarryPayloads.Struck(scene, to.prop.id(), 0, true));
        e.setCanceled(true); // the block behind it is not broken
        e.setSwingHand(true);
    }

    static V3 shaken(V3 at, float much, double time) {
        return new V3(at.x() + Math.sin(time * 2.9) * 0.09 * much, at.y() + Math.sin(time * 3.7) * 0.05 * much, at.z() + Math.cos(time * 3.3) * 0.09 * much);
    }
}
