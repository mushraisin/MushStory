package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Far;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A radio, a phone or a mirror the player has, with those who can be reached and what was said (D105). */
public final class DeviceRun extends OwnRun<Far.Device> {
    private static final int KEPT = 40;

    /** @param who "me", "them" or "missed" */
    private record Said(String who, String key) {}

    private final Map<String, List<Said>> log = new LinkedHashMap<>();
    private final Set<String> talked = new HashSet<>();
    /** With whom the player talks now. */
    private String with;

    private String known = "";
    private int age;
    private boolean given;

    DeviceRun(Far.Device what) {
        super(what);
    }

    @Override
    protected void after(OwnRun<Far.Device> was) {
        DeviceRun w = (DeviceRun) was;
        log.putAll(w.log);
        talked.addAll(w.talked);
    }

    static DeviceRun of(UUID player, Far.By by) {
        return MceServices.get().progress().own("device").of(player, by.id) instanceof DeviceRun r ? r : null;
    }

    /** It works only in a hand. */
    static boolean holds(ServerPlayer p, Far.By by) {
        return p.getMainHandItem().is(item(by)) || p.getOffhandItem().is(item(by));
    }

    private static Item item(Far.By by) {
        return BuiltInRegistries.ITEM.get(by.item());
    }

    /** Who has none gets one. */
    static void give(ServerPlayer p, Far.By by) {
        if (!p.getInventory().contains(s -> s.is(item(by))))
            p.getInventory().placeItemBackInInventory(new ItemStack(item(by)));
    }

    /** What is said is kept with those who said it. */
    public static void said(UUID player, boolean me, String key) {
        for (Far.By by : Far.By.values()) {
            DeviceRun r = of(player, by);
            if (r != null && r.with != null) r.keep(r.with, me ? "me" : "them", key);
        }
    }

    void keep(String contact, String who, String key) {
        List<Said> all = log.computeIfAbsent(contact, k -> new ArrayList<>());
        Said now = new Said(who, key);
        if (!all.isEmpty() && all.getLast().equals(now)) return; // said again to one who came back
        all.add(now);
        if (all.size() > KEPT) all.remove(0);
    }

    /** A call is answered with it. */
    void with(String contact) {
        with = contact;
        told = null;
    }

    private boolean there(ServerPlayer p, Far.Contact c) {
        return c.require().isEmpty()
                || Evaluator.test(c.require().get(), MceServices.get().npcs().context(p));
    }

    private String known(ServerPlayer p) {
        StringBuilder s = new StringBuilder();
        for (Far.Contact c : what.contacts()) s.append(there(p, c) ? '1' : '0');
        return s.toString();
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        known = known(p);
        JsonArray people = new JsonArray();
        for (int i = 0; i < what.contacts().size(); i++) {
            Far.Contact c = what.contacts().get(i);
            if (known.charAt(i) == '0') continue;
            JsonObject one = who(p.getUUID(), c.npc(), c.name());
            one.addProperty("i", i);
            one.addProperty("at", c.at().orElseGet(() -> Far.usual(c.key())));
            one.addProperty("talk", c.talk().isPresent());
            one.addProperty("talked", talked.contains(c.key()));
            if (c.placed())
                Travel.spot(p, c.pos().orElse(V3.ZERO), c.anchor()).ifPresent(s -> {
                    one.add("from", json(List.of(s.pos())).get(0));
                    one.addProperty("far", c.far());
                });
            people.add(one);
        }
        o.add("people", people);
        o.add("log", log());
        return true;
    }

    /** How they are called and what they look like. */
    static JsonObject who(UUID player, Optional<ResourceLocation> npc, Optional<String> name) {
        JsonObject o = new JsonObject();
        o.addProperty("key", Far.key(npc, name));
        o.addProperty(
                "called", name.or(() -> npc.map(n -> BondRun.called(player, n))).orElse("?"));
        npc.ifPresent(n -> {
            o.addProperty("npc", n.toString());
            MceServices.get().npcs().def(n).flatMap(NpcService::skin).ifPresent(s -> o.addProperty("skin", s));
        });
        return o;
    }

    private JsonObject log() {
        JsonObject all = new JsonObject();
        log.forEach((k, list) -> {
            JsonArray a = new JsonArray();
            for (Said s : list) {
                a.add(s.who);
                a.add(s.key);
            }
            all.add(k, a);
        });
        return all;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (!o.has("talk") || inTalk(p) || !holds(p, what.by())) return;
        Far.Contact c = what.contacts().get(o.get("talk").getAsInt());
        if (c.talk().isEmpty() || !there(p, c)) return;
        with = c.key();
        MceServices.get().dialogues().start(p, c.talk().get());
        MceServices.get().dialogues().turns.voice(p.getUUID());
        if (inTalk(p)) talked.add(with);
        else with = null;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (!given && what.gives()) give(p, what.by());
        given = true;
        if (with != null && !inTalk(p)) with(null);
        if (++age % 20 == 0 && told != null && !known.equals(known(p))) told = null;
        return true;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("given", given);
        o.add("log", log());
        JsonArray all = new JsonArray();
        talked.forEach(all::add);
        o.add("talked", all);
    }

    @Override
    protected void load(JsonObject o) {
        given = o.has("given") && o.get("given").getAsBoolean();
        o.getAsJsonObject("log").entrySet().forEach(e -> {
            JsonArray a = e.getValue().getAsJsonArray();
            for (int i = 0; i + 1 < a.size(); i += 2)
                keep(e.getKey(), a.get(i).getAsString(), a.get(i + 1).getAsString());
        });
        o.getAsJsonArray("talked").forEach(t -> talked.add(t.getAsString()));
    }
}
