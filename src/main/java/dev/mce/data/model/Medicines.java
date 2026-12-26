package dev.mce.data.model;

import dev.mce.data.model.Wounds.Cure;
import dev.mce.data.model.Wounds.Kind;
import dev.mce.data.model.Wounds.Part;
import dev.mce.data.model.Wounds.Way;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** The medicines of the mod and what each does (D98). An author can give other rules to any of them. */
public final class Medicines {
    private Medicines() {}

    public static final List<Cure> KIT = List.of(
            // on a cut: from what is at hand to what is best
            on("rag", Kind.CUT, Way.WIND, 3, 1).lasts(120).done(),
            on("plaster", Kind.CUT, Way.HOLD, 1, 1).done(),
            on("bandage", Kind.CUT, Way.WIND, 3, 2).done(),
            on("dressing", Kind.CUT, Way.HOLD, 2.5, 3).done(),
            on("needle", Kind.CUT, Way.STITCH, 4, 3).done(),
            on("tourniquet", Kind.CUT, Way.TURN, 1.5, 3)
                    .part(Part.LIMBS)
                    .lasts(60)
                    .done(),
            on("antiseptic", null, Way.RUB, 2, 0).clean().done(),
            on("salve", Kind.BURN, Way.RUB, 3, 2).done(),
            on("splint", Kind.BROKEN, Way.WIND, 5, 3).done(),
            on("first_aid_kit", null, Way.HOLD, 4, 3).clean().done(),
            // to take
            on("painkiller", null, Way.DRINK, 1.5, 0).numb(120).done(),
            on("adrenaline", null, Way.DRINK, 1, 0).numb(25).potion("speed", 25).done(),
            on("sedative", null, Way.DRINK, 1.5, 0)
                    .calm(60)
                    .potion("slowness", 10)
                    .done(),
            on("smelling_salts", null, Way.DRINK, 1, 0)
                    .part(Part.HEAD)
                    .numb(60)
                    .calm(15)
                    .done(),
            on("herbal_tea", null, Way.DRINK, 2, 1).calm(25).hearts(4).done());

    private static Make on(String item, Kind kind, Way way, double seconds, int power) {
        Make m = new Make();
        m.item = item;
        m.kind = Optional.ofNullable(kind);
        m.way = way;
        m.seconds = seconds;
        m.power = power;
        return m;
    }

    private static final class Make {
        private String item;
        private Optional<Part> part = Optional.empty();
        private Optional<Kind> kind;
        private Way way;
        private double seconds, lasts, time = 60;
        private int power, calm, hearts;
        private boolean clean, numb;
        private Optional<ResourceLocation> potion = Optional.empty();

        Make part(Part p) {
            part = Optional.of(p);
            return this;
        }

        Make lasts(double s) {
            lasts = s;
            return this;
        }

        Make clean() {
            clean = true;
            return this;
        }

        Make numb(double s) {
            numb = true;
            time = s;
            return this;
        }

        Make calm(int much) {
            calm = much;
            return this;
        }

        Make hearts(int halves) {
            hearts = halves;
            return this;
        }

        Make potion(String id, double s) {
            potion = Optional.of(ResourceLocation.withDefaultNamespace(id));
            time = s;
            return this;
        }

        Cure done() {
            var id = ResourceLocation.fromNamespaceAndPath("mce", item);
            return new Cure(
                    id, part, kind, way, seconds, power, lasts, clean, numb, calm, hearts, potion, time, List.of());
        }
    }
}
