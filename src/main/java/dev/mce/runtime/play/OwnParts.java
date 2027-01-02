package dev.mce.runtime.play;

import dev.mce.data.model.Comic;
import dev.mce.data.model.Force;
import dev.mce.data.model.Reel;
import dev.mce.data.model.Riddle;
import java.util.LinkedHashMap;
import java.util.Map;

/** Every kind of {@link dev.mce.data.model.Own} by the type of its action. */
public final class OwnParts {
    /** Those who come later have to be told about these. */
    static final java.util.List<String> SEEN = java.util.List.of("hook", "heroes", "wounds");

    private OwnParts() {}

    public static Map<String, OwnPart<?>> all() {
        Map<String, OwnPart<?>> m = new LinkedHashMap<>();
        m.put("climb", new OwnPart<>(ClimbRun::new));
        m.put("hook", new OwnPart<>(HookRun::new));
        m.put("air", new OwnPart<>(AirRun::new));
        m.put("current", new OwnPart<>(CurrentRun::new));
        m.put("ride", new OwnPart<>(RideRun::new));
        m.put("clue", new OwnPart<>(ClueRun::new));
        m.put("board", new OwnPart<>(BoardRun::new));
        m.put("inquiry", new OwnPart<>(InquiryRun::new));
        m.put("photo", new OwnPart<>(PhotoRun::new));
        m.put("focus", new OwnPart<>(FocusRun::new));
        m.put("vision", new OwnPart<>(VisionRun::new));
        m.put("beams", new OwnPart<>(BeamsRun::new));
        m.put("lock", new OwnPart<Riddle.Lock>(RiddleRun::new));
        m.put("melody", new OwnPart<Riddle.Melody>(RiddleRun::new));
        m.put("shadow", new OwnPart<Riddle.Shadow>(RiddleRun::new));
        m.put("unearth", new OwnPart<Riddle.Unearth>(UnearthRun::new));
        m.put("rune", new OwnPart<Riddle.Rune>(RiddleRun::new));
        m.put("skip", new OwnPart<>(SkipRun::new));
        m.put("time", new OwnPart<>(TimeRun::new));
        m.put("loop", new OwnPart<>(LoopRun::new));
        m.put("twin", new OwnPart<>(TwinRun::new));
        m.put("build", new OwnPart<>(BuildRun::new));
        m.put("land_wave", new OwnPart<>(WaveRun::new));
        m.put("rift", new OwnPart<>(RiftRun::new));
        m.put("weightless", new OwnPart<>(PowerRun<dev.mce.data.model.Power.Weightless>::new));
        m.put("ray", new OwnPart<>(PowerRun<dev.mce.data.model.Power.Ray>::new));
        m.put("dome", new OwnPart<>(PowerRun<dev.mce.data.model.Power.Dome>::new));
        m.put("gun", new OwnPart<>(PowerRun<dev.mce.data.model.Gun>::new));
        m.put("effort", new OwnPart<>(PowerRun<dev.mce.data.model.Effort>::new));
        m.put("haunt", new OwnPart<>(PowerRun<dev.mce.data.model.Haunt>::new));
        m.put("tape", new OwnPart<>(PowerRun<dev.mce.data.model.Tape>::new));
        m.put("dolls", new OwnPart<>(PowerRun<dev.mce.data.model.Dolls>::new));
        m.put("loose", new OwnPart<>(PowerRun<dev.mce.data.model.Loose>::new));
        m.put("shove", new OwnPart<>(PowerRun<dev.mce.data.model.Shove>::new));
        m.put("disaster", new OwnPart<>(DisasterRun::new));
        m.put("heroes", new OwnPart<>(HeroesRun::new));
        m.put("fear", new OwnPart<>(FearRun::new));
        m.put("wounds", new OwnPart<>(WoundsRun::new));
        m.put("bag", new OwnPart<>(BagRun::new));
        m.put("hunger", new OwnPart<>(HungerRun::new));
        m.put("dream", new OwnPart<>(DreamRun::new));
        m.put("lights", new OwnPart<>(LightsRun::new));
        m.put("scare", new OwnPart<>(ScareRun::new));
        m.put("unseen", new OwnPart<>(UnseenRun::new));
        m.put("errand", new OwnPart<>(ErrandRun::new));
        m.put("chat", new OwnPart<>(ChatRun::new));
        m.put("statue", new OwnPart<>(StatueRun::new));
        m.put("corridor", new OwnPart<>(CorridorRun::new));
        m.put("glass", new OwnPart<>(GlassRun::new));
        m.put("handlight", new OwnPart<>(HandlightRun::new));
        m.put("offer", new OwnPart<>(OfferRun::new));
        m.put("ask", new OwnPart<>(AskRun::new));
        m.put("lens", new OwnPart<>(LensRun::new));
        m.put("hunt", new OwnPart<>(HuntRun::new));
        m.put("hide", new OwnPart<>(HideRun::new));
        m.put("noise", new OwnPart<>(NoiseRun::new));
        m.put("camp", new OwnPart<>(CampRun::new));
        m.put("bond", new OwnPart<>(BondRun::new));
        m.put("device", new OwnPart<>(DeviceRun::new));
        m.put("call", new OwnPart<>(CallRun::new));
        m.put("map", new OwnPart<>(ChartRun::new));
        m.put("map_place", new OwnPart<>(MarkRun::new));
        m.put("moment", new OwnPart<>(MomentRun::new));
        m.put("purse", new OwnPart<>(PurseRun::new));
        m.put("scatter", new OwnPart<>(ScatterRun::new));
        m.put("previously", new OwnPart<Reel.Previously>(ReelRun::new));
        m.put("comic", new OwnPart<Comic>(ReelRun::new));
        m.put("credits", new OwnPart<Reel.Credits>(ReelRun::new));
        m.put("growth", new OwnPart<>(GrowRun::new));
        m.put("memory_moth", new OwnPart<>(FindRun::new));
        m.put("growth_open", new OwnPart<>(GrowOpenRun::new));
        m.put("belt", new OwnPart<>(BeltRun::new));
        m.put("outdoors", new OwnPart<>(OutdoorsRun::new));
        m.put("zone", new OwnPart<>(ZoneRun::new));
        m.put("summon", new OwnPart<>(SummonRun::new));
        m.put("defend", new OwnPart<>(DefendRun::new));
        m.put("happening", new OwnPart<>(HappeningRun::new));
        m.put("revive", new OwnPart<>(ReviveRun::new));
        m.put("style", new OwnPart<>(StyleRun::new));
        m.put("realm", new OwnPart<>(RealmRun::new));
        m.put("panel", new OwnPart<>(PanelRun::new));
        m.put("role", new OwnPart<>(RoleRun::new));
        m.put("roles", new OwnPart<>(RolesRun::new));
        m.put("realms", new OwnPart<>(RealmsRun::new));
        return m;
    }
}
