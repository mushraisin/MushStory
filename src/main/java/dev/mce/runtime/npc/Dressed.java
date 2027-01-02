package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Manner;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Routine;
import dev.mce.runtime.net.NpcPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The clothes a story has put on players, told to everybody like characters with names of their own (D268). */
public final class Dressed {
    private static final FaceDef STILL = new FaceDef(false, false, false, FaceDef.Marks.NONE, FaceDef.USUAL.colors());

    private Dressed() {}

    static List<NpcPayloads.Entry> all(MinecraftServer server) {
        List<NpcPayloads.Entry> out = new ArrayList<>();
        var clothes = MceServices.get().progress().clothes();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID who = p.getUUID();
            clothes.on(who).ifPresent(m -> out.add(entry(NpcPayloads.WORN + who, m)));
            // the one who stands for them while they play somebody else
            clothes.of(who, Hero.ME).ifPresent(m -> out.add(entry(NpcPayloads.OWN + who, m)));
        }
        return out;
    }

    /** Somebody as they were told of, looking like this; for previews of the editor. */
    public static NpcPayloads.Entry as(Optional<NpcPayloads.Entry> was, String id, NpcDef.Model model) {
        NpcPayloads.Entry e = entry(id, model);
        return was.map(w -> new NpcPayloads.Entry(
                        id, w.nameKey(), w.color(), e.skin(), e.slim(), w.nameplate(), w.promptKey(), w.promptRange(),
                        e.geo(), w.bubbles(), w.manner(),
                        model instanceof NpcDef.PlayerModel m ? m.face() : FaceDef.USUAL,
                        w.light(), w.aura(), w.gifts(), w.mark(), e.figure(), e.grown(), w.held()))
                .orElse(e);
    }

    private static NpcPayloads.Entry entry(String id, NpcDef.Model model) {
        NpcDef.PlayerModel body = model instanceof NpcDef.PlayerModel m ? m : null;
        return new NpcPayloads.Entry(
                id,
                "",
                0xFFFFFF,
                NpcService.skin(model),
                body != null && body.slim(),
                2,
                Optional.empty(),
                0,
                model instanceof NpcDef.GeoModel g ? Optional.of(NpcPayloads.Geo.of(g)) : Optional.empty(),
                false,
                Manner.USUAL,
                // the face of a player stands still unless the author has said something about it
                body == null || body.face().equals(FaceDef.USUAL) ? STILL : body.face(),
                Optional.empty(),
                Optional.empty(),
                List.of(),
                false,
                body == null ? Figure.USUAL : body.figure(),
                body == null ? 1 : (float) (body.height() / NpcDef.TALL),
                new Routine.Held(Optional.empty(), Optional.empty(), List.of()));
    }
}
