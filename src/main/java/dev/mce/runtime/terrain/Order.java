package dev.mce.runtime.terrain;

import dev.mce.data.model.Realm;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** In which order the blocks of a place come or go (D90, D280). */
public final class Order {
    private Order() {}

    /**
     * @param seed the same place always goes the same way
     * @param air whether it only makes a place empty
     * @param eye where the player is
     */
    public static <T> void sort(List<T> all, Function<T, BlockPos> at, Predicate<T> air, Realm.How how, boolean gone, int seed, Vec3 eye) {
        if (all.isEmpty()) return;
        Collections.shuffle(all, new Random(seed));
        switch (how) {
            case RISE -> all.sort(Comparator.comparingInt(c -> gone ? -at.apply(c).getY() : at.apply(c).getY()));
            case FALL -> all.sort(Comparator.comparingInt(c -> gone ? -at.apply(c).getY() : at.apply(c).getY() + (air.test(c) ? 1000 : 0)));
            case SWEEP -> all.sort(Comparator.comparingDouble(c -> {
                BlockPos p = at.apply(c);
                return Math.hypot(p.getX() + 0.5 - eye.x, p.getZ() + 0.5 - eye.z) + 2 * Surface.chance(p.getX(), p.getY(), p.getZ());
            }));
            case SPREAD -> {
                BlockPos low = all.stream().map(at).reduce(BlockPos::min).orElseThrow(), high = all.stream().map(at).reduce(BlockPos::max).orElseThrow();
                Vec3 mid = low.getCenter().add(high.getCenter()).scale(0.5);
                all.sort(Comparator.comparingDouble(c -> mid.distanceToSqr(at.apply(c).getCenter())));
            }
            default -> {}
        }
    }
}
