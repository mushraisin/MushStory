package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * The opinion of a {@link FolkDef} changes (D281).
 *
 * @param add below 0: worse
 * @param set exactly so much
 * @param quiet nothing on the screen tells about it
 * @param hush whoever is on the way to tell about the player does not tell it
 * @param often without it once for each place in a talk or a scene, and every time anywhere else
 */
public record Standing(ResourceLocation folk, double add, Optional<Double> set, boolean quiet, boolean hush, Optional<Often> often)
        implements Play {
    public String type() {
        return "standing";
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "standing",
                RecordCodecBuilder.<Standing>mapCodec(i -> i.group(
                                req("folk", Primitives.ID).forGetter(Standing::folk),
                                opt("add", Primitives.doubleRange(-FolkDef.MOST, FolkDef.MOST), 0.0)
                                        .forGetter(Standing::add),
                                opt("set", Primitives.doubleRange(0, FolkDef.MOST)).forGetter(Standing::set),
                                opt("quiet", Codec.BOOL, false).forGetter(Standing::quiet),
                                opt("hush", Codec.BOOL, false).forGetter(Standing::hush),
                                opt("often", Often.CODEC).forGetter(Standing::often))
                        .apply(i, Standing::new)));
    }
}
