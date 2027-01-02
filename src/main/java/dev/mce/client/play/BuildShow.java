package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Realm;
import dev.mce.runtime.terrain.Flying;
import dev.mce.runtime.terrain.Order;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A saved place comes or goes again and again before the eyes of the author (D280); only this client sees it. */
final class BuildShow {
    private static final int RESTS = 30;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private record One(BlockPos at, BlockState state) {}

    private record Due(int tick, One one) {}

    private final BuildView blocks;
    private final SeenGround ground = new SeenGround();
    private final List<One> all = new ArrayList<>();
    private final ArrayDeque<Due> flying = new ArrayDeque<>();
    private JsonObject shown;
    private Realm.How how;
    private boolean gone;
    private int ticks, age, done;

    BuildShow(BuildView blocks) {
        this.blocks = blocks;
    }

    void on(JsonObject o) {
        if (o.equals(shown)) return;
        off();
        shown = o;
        how = Realm.How.CODEC.parse(JsonOps.INSTANCE, o.get("how")).result().orElse(Realm.How.RISE);
        gone = o.get("gone").getAsBoolean();
        ticks = (int) Math.round(o.get("seconds").getAsDouble() * 20);
        if (how == Realm.How.ONCE || how == Realm.How.UNSEEN) ticks = 0; // what nobody sees is only there
        JsonArray b = o.getAsJsonArray("blocks");
        for (int i = 0; i + 3 < b.size(); i += 4)
            all.add(new One(new BlockPos(b.get(i).getAsInt(), b.get(i + 1).getAsInt(), b.get(i + 2).getAsInt()), Block.stateById(b.get(i + 3).getAsInt())));
    }

    void off() {
        ground.back();
        all.clear();
        flying.clear();
        shown = null;
        age = done = 0;
    }

    void tick(LocalPlayer p) {
        if (all.isEmpty()) return;
        if (age == 0) {
            Order.sort(all, One::at, x -> false, how, gone, shown.get("seed").getAsInt(), p.position());
            for (One x : all) ground.put(x.at, gone ? x.state : AIR);
        }
        age++;
        int at = age - RESTS / 2, want = at < 0 ? 0 : ticks == 0 ? all.size() : (int) Math.ceil(all.size() * Mth.smoothstep(Mth.clamp(at / (double) ticks, 0, 1)));
        int from = done;
        int every = Math.max(1, (want - from) / (gone ? 45 : 90));
        for (; done < want; done++) {
            One x = all.get(done);
            if (gone) {
                if (ticks > 0 && done % every == 0) blocks.leaves(x.at, x.state, how.id);
                ground.put(x.at, AIR);
            } else if (ticks == 0) ground.put(x.at, x.state);
            else {
                if (done % every == 0) blocks.comes(x.at, x.state, how.id);
                flying.add(new Due(age + Flying.TICKS, x));
            }
        }
        while (!flying.isEmpty() && flying.peek().tick <= age) {
            One x = flying.poll().one;
            ground.put(x.at, x.state);
        }
        if (at > ticks + RESTS) age = done = 0;
    }
}
