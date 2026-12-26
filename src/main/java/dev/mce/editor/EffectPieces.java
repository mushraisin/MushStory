package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.data.model.EffectDef;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.language.I18n;

/** The parts of an effect (D61); same notation as {@link Pieces}. */
final class EffectPieces {
    private EffectPieces() {}

    /** One for each shape, with numbers that show it well. */
    static final List<Piece> LAYERS = Arrays.stream(EffectDef.Shape.values())
            .map(s -> p("shape_" + s.id, "{'shape':'" + s.id + "'," + like(s) + "}"))
            .toList();

    private static String like(EffectDef.Shape s) {
        return switch (s) {
            case SOFT ->
                "'color':'#8fd0ff','size':0.4,'sizeEnd':0.05,'glow':true,'life':30,'area':[0.6,0.2,0.6],'way':[0,1,0]";
            case STAR -> "'color':'#ffe9a8','size':0.25,'sizeEnd':0.05,'glow':true,'life':30,'area':[1,1,1],'wild':0.3";
            case RING -> "'color':'#bfe6ff','size':0.2,'sizeEnd':2,'flat':true,'glow':true,'count':2,'life':20";
            case SMOKE ->
                "'color':'#8a8a90','alpha':0.4,'size':0.5,'sizeEnd':1.6,'spin':20,'count':12,'life':50,'area':[0.4,0.1,0.4],'way':[0,1,0],'wild':0.2";
            case FLAME ->
                "'color':'#ffd36b','colorEnd':'#e2401c','size':0.5,'sizeEnd':0.1,'glow':true,'count':30,'life':16,'area':[0.5,0,0.5],'way':[0,1.4,0]";
            case LEAF, PETAL ->
                "'color':'" + (s == EffectDef.Shape.LEAF ? "#c98a2b" : "#ffc4dc")
                        + "','size':0.2,'spin':110,'count':10,'life':60,'area':[3,1,3],'way':[0.3,-0.7,0],'sway':0.4";
            case FLAKE ->
                "'size':0.15,'spin':50,'count':30,'life':60,'from':'box','area':[4,0.5,4],'way':[0,-1,0],'sway':0.2";
            case HEART, NOTE, CROSS ->
                "'color':'"
                        + (s == EffectDef.Shape.HEART ? "#ff6b86" : s == EffectDef.Shape.NOTE ? "#7fd8ff" : "#8dffa0")
                        + "','size':0.25,'count':6,'life':34,'area':[0.8,0.4,0.8],'way':[0,0.9,0],'sway':0.12";
            case DROP ->
                "'color':'#8cc8ff','size':0.14,'count':30,'life':20,'area':[0.3,0,0.3],'way':[0,3,0],'wild':1.2,'fall':10";
            case STREAK ->
                "'color':'#fff0b0','size':0.3,'sizeEnd':0.1,'glow':true,'count':40,'burst':true,'every':30,'life':20,'way':[0,2,0],'wild':4,'fall':8";
            case BUBBLE ->
                "'color':'#cfeeff','size':0.1,'sizeEnd':0.3,'count':8,'life':50,'area':[0.8,0.2,0.8],'way':[0,0.7,0],'sway':0.15";
            default -> "'size':0.15,'life':30,'area':[0.6,0.2,0.6],'way':[0,1,0],'wild':0.3";
        };
    }

    static List<Suggest.Option> offers() {
        return LAYERS.stream()
                .map(p -> new Suggest.Option(p.label(), I18n.get("mce.editor.piece." + p.label())))
                .toList();
    }

    /** A ready effect: they are in the mod itself. */
    static JsonObject ready(String name) {
        try (InputStream in = EffectPieces.class.getResourceAsStream("/data/mce/mce/effects/" + name + ".json")) {
            if (in != null)
                return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject();
        } catch (IOException e) {
            // then there is none
        }
        return new JsonObject();
    }

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:heart",
            List.of(p("rate", "100"), p("power", "0.8"), p("ticks", "200"), p("faint", "true"), p("sound", "false")),
            "doc:effect",
            List.of(p("ticks", "effect_ticks", "40")),
            "layer",
            List.of(
                    p("shape", "'soft'"),
                    p("picture", "'@picture'"),
                    p("color", "'#7ec8ff'"),
                    p("colorEnd", "'#c79bff'"),
                    p("alpha", "0.8"),
                    p("size", "0.3"),
                    p("sizeEnd", "0.1"),
                    p("spin", "90"),
                    p("frames", "2"),
                    p("glow", "true"),
                    p("flat", "true"),
                    p("count", "20"),
                    p("burst", "true"),
                    p("every", "30"),
                    p("delay", "10"),
                    p("life", "30"),
                    p("from", "'ring'"),
                    p("area", "[1,1,1]"),
                    p("way", "[0,1,0]"),
                    p("wild", "0.5"),
                    p("out", "1.0"),
                    p("fall", "4.0"),
                    p("swirl", "0.5"),
                    p("slow", "1.0"),
                    p("sway", "0.2"),
                    p("follow", "true")),
            "key:effect",
            List.of(
                    p("ticks", "60"),
                    p("on", "'player'"),
                    p("at", "'right_hand'"),
                    p("pos", "[0,0,0]"),
                    p("scale", "1.5"),
                    p("turn", "90")),
            "action:effect",
            List.of(
                    p("npc", "'@npc'"),
                    p("at", "'right_hand'"),
                    p("pos", "[0,0,0]"),
                    p("anchor", "'@anchor'"),
                    p("ticks", "60"),
                    p("scale", "1.5")));
}
