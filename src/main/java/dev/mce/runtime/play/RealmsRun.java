package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Crossing;
import dev.mce.data.model.RealmDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.stage.GateEntity;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** The player chooses where to go (D233). Pictures of the places come one after another, as their land is loaded. */
public final class RealmsRun extends OwnRun<Crossing.Choose> {
    /** The way back to the gate one came from. */
    private static final String HOME = "home";
    /** So near to a place one is there already. */
    private static final double HERE = 40;
    /** Fewer blocks than this are no land to look at. */
    private static final int BARE = 60;

    private GateEntity.Sign gate;
    private final Map<String, JsonObject> isles = new HashMap<>();
    private final Set<String> asked = new HashSet<>(), sent = new HashSet<>();
    private final List<Travel.Spot> spots = new ArrayList<>();
    private boolean over;

    RealmsRun(Crossing.Choose what) {
        super(what);
    }

    /** At a gate. */
    public static void at(ServerPlayer p, GateEntity.Sign gate) {
        var part = MceServices.get().progress().own("realms");
        if (part.of(p.getUUID(), "") != null) return; // the player looks at it already
        MceServices.get().progress().own(p, new Crossing.Choose(gate.only(), Optional.empty()), "gate " + gate.place());
        if (part.of(p.getUUID(), "") instanceof RealmsRun r) r.gate = gate;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (gate != null) o.addProperty("title", gate.name());
        spots.clear();
        JsonArray list = new JsonArray(), pictures = new JsonArray();
        for (Realms.Seen s : Realms.all(p, what.only())) {
            RealmDef d = s.now();
            JsonObject e = new JsonObject();
            e.addProperty("id", s.id().toString());
            e.addProperty("name", d.name());
            d.about().ifPresent(x -> e.addProperty("about", x));
            d.shut().ifPresent(x -> e.addProperty("shut", x));
            d.item().ifPresent(x -> e.addProperty("item", x.toString()));
            d.color().ifPresent(x -> e.addProperty("color", x));
            boolean nowhere = d.anchor().flatMap(a -> AnchorStore.get(p.server).find(a)).isEmpty();
            e.addProperty("state", s.state().id);
            e.addProperty("nowhere", nowhere);
            e.addProperty("seen", Realms.seen(p.getUUID(), s.id()));
            if (nowhere) nowhere(p, d, e, pictures);
            else place(p, d.anchor().orElse(""), d.item(), e, pictures);
            list.add(e);
        }
        if (gate != null && !gate.home().isEmpty() && AnchorStore.get(p.server).find(gate.home()).isPresent()) home(p, list, pictures);
        o.add("list", list);
        o.add("isles", pictures);
        return true;
    }

    private void home(ServerPlayer p, JsonArray list, JsonArray pictures) {
        Travel.Spot back = Travel.spot(p, V3.ZERO, Optional.of(gate.home())).orElseThrow();
        if (spots.stream().anyMatch(s -> s.level() == back.level() && s.pos().distanceTo(back.pos()) < HERE)) return; // one of them is it
        JsonObject e = new JsonObject();
        e.addProperty("id", HOME);
        e.addProperty("name", GateEntity.called(p.server, gate.home()));
        e.addProperty("world", AnchorStore.get(p.server).find(gate.home()).orElseThrow().dimension().location().toString());
        e.addProperty("state", RealmDef.State.OPEN.id);
        e.addProperty("nowhere", false);
        e.addProperty("seen", true);
        place(p, gate.home(), Optional.empty(), e, pictures);
        list.add(e);
    }

    /** It has no place yet: a piece of land of the block that stands for it. */
    private void nowhere(ServerPlayer p, RealmDef d, JsonObject e, JsonArray pictures) {
        String id = e.get("id").getAsString();
        if (!sent.add(id)) return;
        JsonObject one = new JsonObject();
        one.addProperty("id", id);
        one.add("isle", Isle.made(p.level(), d.item(), id));
        pictures.add(one);
    }

    /** What is seen of a place: its blocks are sent once, as soon as they are there. */
    private void place(ServerPlayer p, String anchor, Optional<ResourceLocation> item, JsonObject e, JsonArray pictures) {
        String id = e.get("id").getAsString();
        var spot = anchor.isEmpty() ? Optional.<Travel.Spot>empty() : Travel.spot(p, V3.ZERO, Optional.of(anchor));
        if (spot.isEmpty()) return;
        spots.add(spot.get());
        if (spot.get().level() == p.serverLevel() && spot.get().pos().distanceTo(p.position()) < HERE) e.addProperty("here", true);
        if (asked.add(id))
            Corner.when(p, Optional.of(anchor), () -> {
                float yaw = AnchorStore.get(p.server).find(anchor).map(AnchorStore.Anchor::yaw).orElse(0f);
                JsonObject land = Isle.place(spot.get().level(), spot.get().pos(), yaw);
                boolean bare = land.getAsJsonArray("blocks").size() < 4 * BARE; // only a platform in the air is there
                isles.put(id, bare && item.isPresent() ? Isle.made(p.level(), item, id) : land);
                told = null;
            });
        if (!isles.containsKey(id) || !sent.add(id)) return;
        JsonObject one = new JsonObject();
        one.addProperty("id", id);
        one.add("isle", isles.get(id));
        pictures.add(one);
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        String id = o.has("go") ? o.get("go").getAsString() : "";
        over = true;
        if (id.isEmpty() || SkipRun.on(p.getUUID())) return;
        if (id.equals(HOME)) {
            if (gate != null && !gate.home().isEmpty()) MceServices.get().progress().own(p, RealmRun.way(gate.home()), where);
            return;
        }
        ResourceLocation to = ResourceLocation.parse(id);
        if (!what.only().isEmpty() && !what.only().contains(to)) return;
        Realms.of(p, to)
                .filter(s -> s.state() == RealmDef.State.OPEN && s.now().anchor().isPresent())
                .ifPresent(s -> RealmRun.go(p, s, gate));
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        return !over;
    }

    @Override
    protected void load(JsonObject o) {
        over = true; // the window is gone with the game
    }

    @Override
    protected void gone() {
        over = true;
    }
}
