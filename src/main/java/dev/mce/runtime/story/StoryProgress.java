package dev.mce.runtime.story;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.Show;
import dev.mce.data.model.StoryRef;
import dev.mce.runtime.fight.Companions;
import dev.mce.runtime.fight.Defence;
import dev.mce.runtime.fight.Duels;
import dev.mce.runtime.fight.StoryFights;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.play.OwnPart;
import dev.mce.runtime.play.OwnParts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * How far each player is in the stories (D54): which have begun, the chapters they reached and the
 * endings they found. A chapter or an ending is named {@code <story>:<id>}. Saved with the story.
 */
public final class StoryProgress {
    /** The world is there and the eyes are open before a story begins. */
    private static final int ARRIVE = 40;

    private record Later(UUID player, StoryRef what, int tick) {}

    private final Supplier<StoryRegistry> registry;
    private final BiConsumer<ServerPlayer, StoryRef> run;
    private final Map<UUID, Set<ResourceLocation>> begun = new HashMap<>(), reached = new HashMap<>();
    private final List<Later> later = new ArrayList<>();
    private final StoryPictures pictures = new StoryPictures();
    private final StoryMusic music = new StoryMusic();
    private final StoryHearts hearts = new StoryHearts();
    private final StoryClothes clothes = new StoryClothes();
    private final StoryLater putOff = new StoryLater();
    private final StoryTimers timers = new StoryTimers();
    private final StoryShops shops = new StoryShops();
    private final StoryMoves moves = new StoryMoves();
    private final StoryFights fights = new StoryFights();
    private final StoryChases chases = new StoryChases();
    private final Defence defence = new Defence();
    private final Companions companions = new Companions();
    private final Duels duels = new Duels();
    private final StoryOnce once = new StoryOnce();
    private final StoryTold told = new StoryTold();
    private final dev.mce.runtime.folk.Folks folks = new dev.mce.runtime.folk.Folks();
    private final Map<String, OwnPart<?>> own = OwnParts.all();
    private final Map<String, StoryPart> parts = new LinkedHashMap<>(
            Map.of("fights", fights, "chases", chases, "defence", defence, "companions", companions, "duels", duels));
    private final StoryWorld world = new StoryWorld();
    private final ProgressParts saved = new ProgressParts();
    private boolean dirty;

    public StoryProgress(Supplier<StoryRegistry> registry) {
        this(registry, StoryProgress::run);
    }

    /** @param run what is done with what a story begins with */
    public StoryProgress(Supplier<StoryRegistry> registry, BiConsumer<ServerPlayer, StoryRef> run) {
        this.registry = registry;
        this.run = run;
        parts.putAll(own);
        parts.put("once", once);
        parts.put("told", told);
        parts.put("folks", folks);
        saves();
    }

    public boolean reached(UUID player, ResourceLocation id) {
        return reached.getOrDefault(player, Set.of()).contains(id);
    }

    /** Begins a story from its start; false when there is no such story or nothing it starts with. */
    public boolean start(ServerPlayer p, String namespace) {
        for (ProjectDef story : of(namespace)) {
            if (story.start().isEmpty()) continue;
            begin(p, story);
            run.accept(p, story.start().get());
            return true;
        }
        return false;
    }

    /** Shows the name of a chapter and goes on with what it begins with; false when it stays closed. */
    public boolean chapter(ServerPlayer p, ResourceLocation id) {
        for (ProjectDef story : of(id.getNamespace())) {
            for (ProjectDef.Chapter c : story.chapters()) {
                if (!c.id().equals(id.getPath())) continue;
                var context = MceServices.get().npcs().context(p);
                if (c.unlock().filter(u -> !Evaluator.test(u, context)).isPresent()) return false;
                if (!begun.getOrDefault(p.getUUID(), Set.of()).contains(story.id())) dress(p, story);
                mark(begun, p, story.id());
                mark(reached, p, id);
                tune(p, c);
                int begins = Titles.chapter(p, story, c);
                later.add(new Later(p.getUUID(), c.entry(), p.server.getTickCount() + begins));
                return true;
            }
        }
        return false;
    }

    public boolean ending(ServerPlayer p, ResourceLocation id) {
        for (ProjectDef story : of(id.getNamespace())) {
            for (ProjectDef.Ending e : story.endings()) {
                if (!e.id().equals(id.getPath())) continue;
                mark(reached, p, id);
                Titles.ending(p, story, e);
                return true;
            }
        }
        return false;
    }

    /** The chapter that begins with the same is reached with the start of the story. */
    private void begin(ServerPlayer p, ProjectDef story) {
        mark(begun, p, story.id());
        dress(p, story);
        for (ProjectDef.Chapter c : story.chapters())
            if (story.start().filter(c.entry()::equals).isPresent()) {
                mark(reached, p, story.id().withPath(c.id()));
                tune(p, c);
            }
    }

    /** The windows look as this story wants it, unless an action has chosen something else since. */
    private void dress(ServerPlayer p, ProjectDef story) {
        own(
                p,
                new Show.Style(story.style().isPresent(), story.style().orElse("")),
                story.id().toString());
    }

    /** The music of a chapter plays until another one or an action changes it. */
    private void tune(ServerPlayer p, ProjectDef.Chapter c) {
        c.music().ifPresent(m -> music(p, new Action.Music(Optional.of(m), 1, 60)));
    }

    /** The story the player has begun last. */
    public Optional<ProjectDef> plays(UUID who) {
        ProjectDef last = null;
        for (var id : begun.getOrDefault(who, Set.of()))
            last = registry.get().projects().getOrDefault(id, last);
        return Optional.ofNullable(last);
    }

    private List<ProjectDef> of(String namespace) {
        return registry.get().projects().values().stream()
                .filter(s -> s.id().getNamespace().equals(namespace))
                .toList();
    }

    private void mark(Map<UUID, Set<ResourceLocation>> where, ServerPlayer p, ResourceLocation id) {
        if (!where.computeIfAbsent(p.getUUID(), k -> new LinkedHashSet<>()).add(id)) return;
        dirty = true;
        send(p);
    }

    private static void run(ServerPlayer p, StoryRef what) {
        MceServices s = MceServices.get();
        switch (what) {
            case StoryRef.SceneRef r -> s.scenes().start(r.id(), p, List.of(p));
            case StoryRef.DialogueRef r -> s.dialogues().startOrQueue(p, r.id());
            case StoryRef.QuestRef r -> s.quests().start(p, r.id());
        }
    }

    /** How the game looks for a player from now on. */
    public void picture(ServerPlayer p, Action.Filter f) {
        dirty |= pictures.show(p, f);
    }

    /** What a player hears from now on. */
    public void music(ServerPlayer p, Action.Music m) {
        dirty |= music.play(p, m);
    }

    void heart(ServerPlayer p, Action.Heart h) {
        dirty |= hearts.start(p, h);
    }

    void heartStop(ServerPlayer p, int blend) {
        dirty |= hearts.stop(p, blend);
    }

    /** The heart of the player is heard until the story calms it. */
    public boolean heartBeats(UUID who) {
        return hearts.beats(who);
    }

    /** What people wear since the story changed it. */
    public StoryClothes clothes() {
        return clothes;
    }

    /** What the story has changed in the world. */
    public StoryWorld world() {
        return world;
    }

    void after(ServerPlayer p, List<Action> what, String where) {
        putOff.after(p, what, where);
    }

    void later(ServerPlayer p, Action.Later l, String where) {
        putOff.add(p, l, where);
        dirty = true;
    }

    void timer(ServerPlayer p, Action.Timer t, String where) {
        timers.start(p, t, where);
        dirty = true;
    }

    void timerStop(ServerPlayer p, String name, String where) {
        dirty |= timers.stop(p, name, where);
    }

    public StoryMoves moves() {
        return moves;
    }

    /** What counts only once, or once a day. */
    public StoryOnce once() {
        return once;
    }

    /** With whom they have talked, and what they answered. */
    public StoryTold told() {
        return told;
    }

    /** What those who belong together think of the players. */
    public dev.mce.runtime.folk.Folks folks() {
        return folks;
    }

    public Companions companions() {
        return companions;
    }

    public void own(ServerPlayer p, Own what, String where) {
        if (!dev.mce.core.Ready.action(what.type())) return;
        if (!dev.mce.runtime.play.ForceRun.now(p, what)) own.get(what.type()).begin(p, what, where);
    }

    /** A kind of {@link Own} by the type of its action; null when there is none. */
    public OwnPart<?> own(String type) {
        return own.get(type);
    }

    public Duels duels() {
        return duels;
    }

    public Defence defence() {
        return defence;
    }

    public StoryChases chases() {
        return chases;
    }

    public StoryFights fights() {
        return fights;
    }

    public StoryShops shops() {
        return shops;
    }

    public void tick(MinecraftServer server) {
        dirty |= timers.tick(server);
        moves.tick(server);
        parts.values().forEach(x -> x.tick(server));
        dirty |= putOff.tick(server);
        if (later.isEmpty()) return;
        int now = server.getTickCount();
        List<Later> due = later.stream().filter(l -> l.tick <= now).toList();
        later.removeAll(due);
        for (Later l : due) {
            ServerPlayer p = server.getPlayerList().getPlayer(l.player);
            if (p != null) run.accept(p, l.what);
        }
    }

    /** A story that begins by itself does so once, when the player comes for the first time. */
    public void onLogin(ServerPlayer p) {
        defence.onLogin(p);
        send(p);
        folks.send(p);
        pictures.onLogin(p);
        music.onLogin(p);
        hearts.onLogin(p);
        timers.send(p);
        moves.again(p);
        plays(p.getUUID()).ifPresent(s -> Titles.back(p, s));
        for (ProjectDef story : registry.get().projects().values()) {
            if (!story.autoStart() || story.start().isEmpty()) continue;
            if (begun.getOrDefault(p.getUUID(), Set.of()).contains(story.id())) continue;
            begin(p, story);
            later.add(new Later(p.getUUID(), story.start().get(), p.server.getTickCount() + ARRIVE));
        }
    }

    public void onRebuild(MinecraftServer server, StoryRegistry ignored) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            send(p);
            folks.send(p);
            var on = own.get("style").of(p.getUUID(), "");
            for (ProjectDef s : registry.get().projects().values()) // its author has chosen another one
            if (begun.getOrDefault(p.getUUID(), Set.of()).contains(s.id())
                        && (on == null ? s.style().isPresent() : on.from(s.id().toString()))) dress(p, s);
        }
    }

    /** Only what the player has seen has a name; of the rest they learn that it is there. */
    private void send(ServerPlayer p) {
        UUID who = p.getUUID();
        var all = StoryMarks.of(
                registry.get().projects().values(),
                begun.getOrDefault(who, Set.of()),
                reached.getOrDefault(who, Set.of()));
        MceNetwork.send(p, new KitPayloads.Stories(all));
    }

    /** One story begins anew for a player. */
    public void forget(ServerPlayer p, String namespace) {
        boolean any = false;
        for (var where : List.of(begun, reached))
            any |= where.getOrDefault(p.getUUID(), new LinkedHashSet<>())
                    .removeIf(id -> id.getNamespace().equals(namespace));
        later.removeIf(
                l -> l.player.equals(p.getUUID()) && l.what.id().getNamespace().equals(namespace));
        dirty |= putOff.forget(p.getUUID(), namespace) | timers.forget(p, namespace);
        moves.forget(p, namespace);
        StoryOpen.forget(p.getUUID(), namespace);
        parts.values().forEach(x -> x.forget(p, namespace));
        shops.forget(p.getUUID(), namespace);
        world.restore(p.server, namespace);
        dev.mce.MceServices.get().npcs().forget(p, namespace);
        dirty |= pictures.forget(p) | music.forget(p) | clothes.forget(p, namespace);
        dirty |= hearts.stop(p, 20);
        folks.send(p);
        if (!any) return;
        dirty = true;
        send(p);
    }

    public void clear() {
        later.clear();
        saved.clear();
    }

    // --- save ---

    private void saves() {
        saved.map("begun", () -> PlayerSets.write(begun), o -> PlayerSets.read(o, begun), begun::clear)
                .told(this::send);
        saved.map("reached", () -> PlayerSets.write(reached), o -> PlayerSets.read(o, reached), reached::clear)
                .told(this::send);
        saved.list("later", putOff::save, putOff::load, putOff::clear);
        saved.list("timers", timers::save, timers::load, timers::clear).told(timers::send);
        saved.list("moves", moves::save, moves::load, moves::clear).told(p -> moves.stop(p, 0), p -> {});
        parts.forEach((name, x) -> saved.list(name, x::save, x::load, x::clear));
        saved.map("bought", shops::save, shops::load, shops::clear);
        saved.map("world", world::save, world::load, world::clear);
        saved.map("pictures", pictures::save, pictures::load, pictures::clear)
                .told(pictures::forget, pictures::onLogin);
        saved.map("music", music::save, music::load, music::clear).told(music::forget, music::onLogin);
        saved.map("clothes", clothes::save, clothes::load, clothes::clear);
        saved.map("hearts", hearts::save, hearts::load, hearts::clear).told(p -> hearts.stop(p, 0), hearts::onLogin);
    }

    public boolean takeDirty() {
        boolean d = dirty | world.takeDirty() | shops.takeDirty() | moves.takeDirty() | clothes.takeDirty();
        for (StoryPart x : parts.values()) d |= x.takeDirty();
        dirty = false;
        return d;
    }

    public JsonObject save() {
        return saved.save();
    }

    public void load(JsonObject o) {
        clear();
        saved.load(o);
    }

    /** An author goes to another moment (D189). */
    public void back(MinecraftServer server, JsonObject to) {
        later.clear();
        saved.back(server.getPlayerList().getPlayers(), to, (name, then) -> {
            if (own.get(name) != null) own.get(name).back(server, then.getAsJsonArray());
            else if (name.equals("world")) world.back(server, then.getAsJsonObject());
            else return false;
            return true;
        });
        server.getPlayerList().getPlayers().forEach(folks::send);
        dirty = true;
    }
}
