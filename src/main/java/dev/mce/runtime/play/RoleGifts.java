package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.RealmDef.State;
import dev.mce.data.model.RoleDef;
import dev.mce.data.model.Roles;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What a character has learned helps while the player plays them (D257); also tells the client whether there is a window to open. */
public final class RoleGifts {
    private static final int LOOK = 20;
    private static final String LIFE = "mce_role_life";

    private static final class Of {
        private ServerPlayer p;
        private final Map<String, Double> gives = new HashMap<>();
        private String told = "";
    }

    private static final Map<UUID, Of> ALL = new HashMap<>();

    private RoleGifts() {}

    public static void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Of o = ALL.get(p.getUUID());
            boolean anew = o == null || o.p != p;
            if (!anew && (p.tickCount + p.getId()) % LOOK != 0) continue;
            count(p);
            o = ALL.get(p.getUUID());
            if (anew) { // the hearts are there again, and so is what was in them
                float was = p.getPersistentData().getFloat(LIFE);
                if (was > p.getHealth() && !p.isDeadOrDying() && p.tickCount < 100) p.setHealth(Math.min(was, p.getMaxHealth()));
                o.told = "";
            }
            if (o.gives.containsKey("health")) p.getPersistentData().putFloat(LIFE, p.getHealth());
            else p.getPersistentData().remove(LIFE);
            tell(p, o);
        }
    }

    /** All that the one who is played has learned. */
    static void count(ServerPlayer p) {
        Of o = ALL.computeIfAbsent(p.getUUID(), x -> new Of());
        boolean anew = o.p != p;
        o.p = p;
        Map<String, Double> now = new HashMap<>();
        String who = RoleBook.who(p);
        MceServices.get().progress().own("role").each(p.getUUID(), run -> {
            RoleRun r = (RoleRun) run;
            RoleBook.def(r.what.role()).filter(d -> d.hero().equals(who)).ifPresent(d -> {
                for (RoleDef.Step s : d.steps())
                    for (RoleDef.Gives g : s.gives())
                        if (r.learned(s.id()) > 0) now.merge(g.what(), g.much() * r.learned(s.id()), Double::sum);
            });
        });
        if (!anew && now.equals(o.gives)) return;
        GrowGifts.change(p, "role/", o.gives, now);
        for (String part : List.of("focus", "climb", "bag", "wounds")) MceServices.get().progress().own(part).again(p);
    }

    /** In the same measure as skills: 30 is 30 percent. */
    static double many(ServerPlayer p, String what) {
        Of o = ALL.get(p.getUUID());
        return o == null ? 0 : o.gives.getOrDefault(what, 0.0);
    }

    /** How many characters there are to look at, and whether something can be learned. */
    private static void tell(ServerPlayer p, Of o) {
        var all = RoleBook.all(p, List.of());
        boolean news = all.stream().filter(s -> s.state() == State.OPEN)
                .anyMatch(s -> s.now().steps().stream().anyMatch(x -> RoleBook.may(p, s.id(), s.now(), x).equals("can")));
        JsonObject j = new JsonObject();
        j.addProperty("any", all.size());
        j.addProperty("news", news);
        if (j.toString().equals(o.told)) return;
        o.told = j.toString();
        MceNetwork.send(p, new PlayPayloads.Told("roles", true, o.told));
    }

    /** The player opens the window by themselves. */
    public static void look(ServerPlayer p) {
        if (p.isSpectator() || p.isDeadOrDying() || RoleBook.all(p, List.of()).isEmpty()) return;
        MceServices.get().progress().own(p, new Roles.Look(List.of(), java.util.Optional.empty()), "roles");
    }

    public static void left(UUID who) {
        ALL.remove(who);
    }

    public static void clear() {
        ALL.clear();
    }
}
