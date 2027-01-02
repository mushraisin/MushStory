package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Enemies come in waves, and something has to stay whole (D270): a character, a block, or only the players themselves.
 *
 * @param called several with different names go on side by side
 * @param title what is written over the fence, a text key
 * @param npc who is guarded, {@code at} the place that is guarded; without both the players have to stay alive
 * @param anchor where the places are counted from
 * @param health how much of it can be taken
 * @param mends how much of a hundred it gets back after each wave
 * @param grows more enemies come when more players are in it
 * @param from where the enemies come from; without it from all around
 * @param then when all waves are beaten
 * @param lost when it is broken, or all players have fallen
 */
public record Defend(
        boolean on,
        String called,
        Optional<String> title,
        Optional<ResourceLocation> npc,
        Optional<V3> at,
        Optional<String> anchor,
        int health,
        int mends,
        boolean grows,
        List<V3> from,
        List<Wave> waves,
        List<Action> then,
        List<Action> lost)
        implements Own {
    /**
     * @param quiet how long it is quiet before it, in ticks
     * @param actions what the story does when it begins
     */
    public record Wave(List<Foe> foes, int quiet, List<Action> actions) {}

    /** @param item what they hold */
    public record Foe(ResourceLocation entity, int count, Optional<ResourceLocation> item) {}

    @Override
    public String type() {
        return "defend";
    }

    @Override
    public String name() {
        return called;
    }

    @Override
    public boolean endsAll() {
        return !on && called.isEmpty();
    }

    @Override
    public void look(Seen s) {
        npc.ifPresent(n -> s.npc("npc", n));
        title.ifPresent(t -> s.text("title", t));
        if (on && waves.isEmpty()) s.error("waves", "missing", "at least one wave");
        for (int i = 0; i < waves.size(); i++) {
            Wave w = waves.get(i);
            s.actions("waves[" + i + "].do", w.actions());
            for (int k = 0; k < w.foes().size(); k++) {
                int n = k;
                String at = "waves[" + i + "].foes[" + k + "].item";
                w.foes().get(n).item().ifPresent(h -> s.item(at, h));
            }
        }
        s.actions("then", then);
        s.actions("lost", lost);
    }

    private static final Codec<Foe> FOE = RecordCodecBuilder.create(i -> i.group(
                    req("entity", Primitives.ID).forGetter(Foe::entity),
                    opt("count", Primitives.intRange(1, 24), 3).forGetter(Foe::count),
                    opt("item", Primitives.ID).forGetter(Foe::item))
            .apply(i, Foe::new));

    private static final Codec<Wave> WAVE = RecordCodecBuilder.create(i -> i.group(
                    req("foes", IndexedListCodec.of(FOE, 1, 6)).forGetter(Wave::foes),
                    opt("wait", Primitives.intRange(0, 6000), 160).forGetter(Wave::quiet),
                    opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Wave::actions))
            .apply(i, Wave::new));

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "defend",
                RecordCodecBuilder.<Defend>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Defend::on),
                                opt("name", Codec.STRING, "").forGetter(Defend::called),
                                opt("title", Primitives.TEXT_KEY).forGetter(Defend::title),
                                opt("npc", Primitives.ID).forGetter(Defend::npc),
                                opt("at", V3.CODEC).forGetter(Defend::at),
                                opt("anchor", Primitives.ANCHOR).forGetter(Defend::anchor),
                                opt("health", Primitives.intRange(1, 10000), 100).forGetter(Defend::health),
                                opt("mends", Primitives.intRange(0, 100), 0).forGetter(Defend::mends),
                                opt("grows", Codec.BOOL, true).forGetter(Defend::grows),
                                opt("from", IndexedListCodec.of(V3.CODEC, 0, 16), List.<V3>of()).forGetter(Defend::from),
                                opt("waves", IndexedListCodec.of(WAVE, 0, 30), List.<Wave>of()).forGetter(Defend::waves),
                                opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Defend::then),
                                opt("lost", KitCodecs.NESTED, List.<Action>of()).forGetter(Defend::lost))
                        .apply(i, Defend::new)));
    }
}
