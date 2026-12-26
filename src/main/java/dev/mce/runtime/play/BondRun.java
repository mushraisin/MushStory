package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Camp;
import dev.mce.data.model.Stars;
import dev.mce.runtime.story.Needs;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** How close one character is to the player, 0 to 100 (D104); one run for each of them. */
public final class BondRun extends OwnRun<Camp.Bond> implements Measured {
    private double much;
    /** What the player was told last. */
    private double known;

    private boolean quiet;

    BondRun(Camp.Bond what) {
        super(what);
        much = known = Needs.ties(what.npc()).start();
        change(what);
    }

    private void change(Camp.Bond by) {
        much = Math.clamp(by.set().orElse(much) + by.add(), 0, Camp.CLOSE);
        quiet = by.quiet();
    }

    @Override
    protected boolean again(Camp.Bond now) {
        change(now);
        told = null;
        return true;
    }

    @Override
    public int level(String what) {
        return (int) Math.round(much);
    }

    /** How close this character is to the player; what it begins with when nothing has happened yet. */
    public static double of(UUID player, ResourceLocation npc) {
        return MceServices.get().progress().own("bond").of(player, npc.toString()) instanceof BondRun r
                ? r.much
                : Needs.ties(npc).start();
    }

    /** The constellation of a character, written out. */
    static String sign(ResourceLocation npc) {
        return MceServices.get().npcs().def(npc).flatMap(d -> d.sign()).orElseGet(() -> Stars.usual(npc));
    }

    /** What this player calls them. */
    static String called(UUID player, ResourceLocation npc) {
        var npcs = MceServices.get().npcs();
        return npcs.def(npc).map(d -> npcs.nameKey(player, npc, d)).orElse(npc.getPath());
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("much", much);
        o.addProperty("was", quiet ? much : known);
        String step = Needs.ties(what.npc()).called(much);
        o.addProperty("step", step);
        o.addProperty("other", !quiet && !step.equals(Needs.ties(what.npc()).called(known)));
        o.addProperty("sign", sign(what.npc()));
        o.addProperty("called", called(p.getUUID(), what.npc()));
        known = much;
        return true;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("much", much);
        o.addProperty("known", known);
    }

    @Override
    protected void load(JsonObject o) {
        much = o.get("much").getAsDouble();
        known = o.get("known").getAsDouble();
    }
}
