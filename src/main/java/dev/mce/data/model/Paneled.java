package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import net.minecraft.resources.ResourceLocation;

/** What an author has drawn on the screen (D236). */
public sealed interface Paneled extends Own {

    /** A {@link PanelDef} is shown or goes away; one that is always there stays away until it is shown again. */
    record Panel(ResourceLocation panel, boolean on) implements Paneled {
        public String type() {
            return "panel";
        }

        @Override
        public String name() {
            return panel.toString();
        }

        @Override
        public boolean stays() {
            return true;
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "panel",
                RecordCodecBuilder.<Panel>mapCodec(i -> i.group(
                                req("panel", Primitives.ID).forGetter(Panel::panel),
                                opt("on", Codec.BOOL, true).forGetter(Panel::on))
                        .apply(i, Panel::new)));
    }
}
