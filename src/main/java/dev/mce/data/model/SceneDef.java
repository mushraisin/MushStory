package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

/**
 * A cutscene timeline (DATA_FORMAT §7). All positions are anchor-local (D1).
 *
 * @param editor what steps it was made of (D121), only for the editor
 * @param players how the players look in it
 * @param site where it plays, and whether the players stay there (D214)
 * @param reach how far around a live scene is seen (D200)
 * @param always it goes on by itself at its anchor, over and over, while {@code when} holds (D76)
 */
public record SceneDef(
        int duration,
        Enums.SceneMode mode,
        Site site,
        boolean skippable,
        boolean restoreWorld,
        float letterbox,
        Players players,
        List<ActorBinding> actors,
        Optional<ResourceLocation> next,
        List<Track> tracks,
        List<Prop> props,
        boolean always,
        Optional<Expr> when,
        int reach,
        Optional<JsonElement> editor) {

    /** @param stays the players are not brought back from there */
    public record Site(Optional<String> anchor, boolean stays) {
        static final MapCodec<Site> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("anchor", Primitives.LOCAL).forGetter(Site::anchor),
                        opt("stays", Codec.BOOL, false).forGetter(Site::stays))
                .apply(i, Site::new));
    }

    /** @param ownHands the hero keeps in the hands what the player really holds, when the scene gives nothing */
    public record Players(Enums.Perspective perspective, Enums.Others others, boolean ownHands) {
        static final MapCodec<Players> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("perspective", Enums.Perspective.CODEC, Enums.Perspective.THIRD).forGetter(Players::perspective),
                        opt("others", Enums.Others.CODEC, Enums.Others.GHOST).forGetter(Players::others),
                        opt("ownHands", Codec.BOOL, false).forGetter(Players::ownHands))
                .apply(i, Players::new));
    }

    public Enums.Perspective perspective() {
        return players.perspective();
    }

    public Enums.Others others() {
        return players.others();
    }

    public Optional<String> anchor() {
        return site.anchor();
    }

    public record ActorBinding(String id, ResourceLocation npc, Optional<V3> spawn, boolean despawnAtEnd) {
        public static final Codec<ActorBinding> CODEC =
                StrictCodec.of(RecordCodecBuilder.<ActorBinding>mapCodec(i -> i.group(
                                req("id", Primitives.LOCAL).forGetter(ActorBinding::id),
                                req("npc", Primitives.ID).forGetter(ActorBinding::npc),
                                opt("spawn", V3.CODEC).forGetter(ActorBinding::spawn),
                                opt("despawnAtEnd", Codec.BOOL, true).forGetter(ActorBinding::despawnAtEnd))
                        .apply(i, ActorBinding::new)));
    }

    public static final Codec<SceneDef> CODEC = StrictCodec.of(RecordCodecBuilder.<SceneDef>mapCodec(i -> i.group(
                    req("duration", Primitives.intRange(1, 72000)).forGetter(SceneDef::duration),
                    opt("mode", Enums.SceneMode.CODEC, Enums.SceneMode.GLOBAL).forGetter(SceneDef::mode),
                    Site.MAP.forGetter(SceneDef::site),
                    opt("skippable", Codec.BOOL, true).forGetter(SceneDef::skippable),
                    opt("restoreWorld", Codec.BOOL, true).forGetter(SceneDef::restoreWorld),
                    opt("letterbox", Primitives.floatRange(0f, 0.25f), 0f).forGetter(SceneDef::letterbox),
                    Players.MAP.forGetter(SceneDef::players),
                    opt("actors", IndexedListCodec.of(ActorBinding.CODEC), List.<ActorBinding>of())
                            .forGetter(SceneDef::actors),
                    opt("next", Primitives.ID).forGetter(SceneDef::next),
                    req("tracks", IndexedListCodec.of(Track.CODEC)).forGetter(SceneDef::tracks),
                    opt("props", IndexedListCodec.of(Prop.CODEC), List.<Prop>of())
                            .forGetter(SceneDef::props),
                    opt("always", Codec.BOOL, false).forGetter(SceneDef::always),
                    opt("when", ExprCodec.CODEC).forGetter(SceneDef::when),
                    opt("reach", Primitives.intRange(16, 2000), 160).forGetter(SceneDef::reach),
                    opt("editor", ExtraCodecs.JSON).forGetter(SceneDef::editor))
            .apply(i, SceneDef::new)));
}
