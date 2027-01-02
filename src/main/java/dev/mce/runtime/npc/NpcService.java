package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.story.GeoFiles;
import dev.mce.runtime.story.PlayerContext;
import dev.mce.runtime.story.StoryAssets;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.variables.VariableStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server side of NPCs (M5): spawning, interaction, barks, leading and the per-player NPC table
 * that tells each client which name to show (D10).
 */
public final class NpcService {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Npc");
    static final int BARK_TICKS = 80;

    private final Supplier<StoryRegistry> registry;
    private final VariableStore variables;
    private final Acquaintances acquaintances;
    private final NpcTypes types;
    private final Set<String> warned = new HashSet<>();
    private DialogueService dialogues;
    private SceneDirector scenes;
    private MinecraftServer server;

    public NpcService(
            Supplier<StoryRegistry> registry, VariableStore variables, Acquaintances acquaintances, NpcTypes types) {
        this.registry = registry;
        this.variables = variables;
        this.acquaintances = acquaintances;
        this.types = types;
        acquaintances.onReveal(this::revealed);
    }

    public void connect(DialogueService dialogues, SceneDirector scenes) {
        this.dialogues = dialogues;
        this.scenes = scenes;
    }

    private final Pairs pairs = new Pairs(this);

    /** Who does something together with whom. */
    public Pairs pairs() {
        return pairs;
    }

    private final NpcTurns turns = new NpcTurns(this);

    /** Which talk and which look a character has now. */
    public NpcTurns turns() {
        return turns;
    }

    Map<ResourceLocation, NpcDef> all() {
        return registry.get().npcs();
    }

    private final Reach reach = new Reach();

    /** What is done where nobody is. */
    public Reach reach() {
        return reach;
    }

    public NpcTypes types() {
        return types;
    }

    public Acquaintances acquaintances() {
        return acquaintances;
    }

    public Optional<NpcDef> def(ResourceLocation id) {
        return Optional.ofNullable(registry.get().npcs().get(id));
    }

    public PlayerContext context(ServerPlayer player) {
        return new PlayerContext(
                player.getUUID(),
                () -> Optional.ofNullable(player.server.getPlayerList().getPlayer(player.getUUID())),
                variables,
                acquaintances,
                this::warnOnce);
    }

    /** The same, or looks into a window of their own, when the story waits. Not for what is asked from such a window. */
    public boolean busy(UUID player) {
        return dev.mce.runtime.story.StoryPause.on(player) || held(player);
    }

    /** Stands in a dialogue or watches a scene: no barks, no new conversations. A talk on the way is none of this. */
    public boolean held(UUID player) {
        return dialogues != null && dialogues.held(player)
                || scenes != null && scenes.watching(player).isPresent();
    }

    // --- spawning and finding ---

    public NpcEntity spawn(ServerLevel level, ResourceLocation id, Vec3 pos, float yaw) {
        NpcEntity npc = types.npc().create(level);
        if (npc == null) throw new IllegalStateException("mce:npc could not be created");
        npc.setNpcId(id);
        npc.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setHome(pos);
        npc.begins(dev.mce.runtime.save.Beginning.get(level.getServer()).turn(), new NpcEntity.Spot(level.dimension(), pos, yaw));
        level.addFreshEntity(npc);
        return npc;
    }

    /** Somebody who looks like this player and stands there for them (D91). */
    public NpcEntity likeness(ServerLevel level, ServerPlayer of, Vec3 pos, float yaw) {
        NpcEntity npc = spawn(level, ResourceLocation.fromNamespaceAndPath("mce", "likeness"), pos, yaw);
        npc.lookLike(of.getUUID());
        return npc;
    }

    /** Whoever says a line: the nearest character with this id, scene actors included. */
    public Optional<NpcEntity> speaker(ServerPlayer player, ResourceLocation id) {
        return player
                .serverLevel()
                .getEntitiesOfClass(
                        NpcEntity.class,
                        player.getBoundingBox().inflate(48),
                        n -> n.npcId().filter(id::equals).isPresent() && n.seenBy(player))
                .stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(player)));
    }

    /** Whoever says a line turns to the one they say it to, also when somebody else began the talk (D63). */
    public void turnTo(NpcEntity npc, ServerPlayer player) {
        if (npc.sceneActor() || npc.pair().isPresent() || npc.distanceToSqr(player) > 12 * 12) return;
        if (npc.talkingTo == null) npc.talkingTo = player.getUUID();
    }

    /** The nearest placed (non-actor) NPC with this id around the player. */
    public Optional<NpcEntity> find(ServerPlayer player, ResourceLocation id, double range) {
        return player
                .serverLevel()
                .getEntitiesOfClass(
                        NpcEntity.class,
                        player.getBoundingBox().inflate(range),
                        n -> !n.sceneActor() && n.npcId().filter(id::equals).isPresent() && n.seenBy(player))
                .stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(player)));
    }

    /** Whether a watcher around has spotted the player (D31). */
    public boolean seen(ServerPlayer player, Optional<ResourceLocation> id) {
        return !player.serverLevel()
                .getEntitiesOfClass(
                        NpcEntity.class,
                        player.getBoundingBox().inflate(64),
                        n -> n.senses.spotted(player.getUUID())
                                && (id.isEmpty() || n.npcId().equals(id)))
                .isEmpty();
    }

    /** The clock was turned: everybody is where they belong at this hour (D88). */
    public void settle(net.minecraft.server.level.ServerLevel level) {
        for (var e : level.getAllEntities())
            if (e instanceof NpcEntity n && !n.sceneActor()) n.motion().settle();
    }

    /** The story of this player begins anew: its characters know nothing of them any more (D119). */
    public void forget(ServerPlayer player, String story) {
        for (ServerLevel level : player.server.getAllLevels())
            for (var e : level.getAllEntities())
                if (e instanceof NpcEntity n
                        && n.npcId().filter(i -> i.getNamespace().equals(story)).isPresent())
                    n.reacts.forget(player.getUUID());
    }

    // --- interaction ---

    boolean interact(NpcEntity npc, ServerPlayer player) {
        Optional<NpcDef> def = npc.def();
        if (def.isEmpty()
                || busy(player.getUUID())
                || !npc.seenBy(player)
                || dev.mce.runtime.play.Lenses.hides(player, npc)) return false;
        Gifts.Taken taken = Gifts.quest(npc, player); // also in the middle of a living talk with it
        if (taken == Gifts.Taken.SOME) return true;
        if (dialogues.speaksWith(player.getUUID(), npc)) return taken != Gifts.Taken.NO;
        if (taken != Gifts.Taken.NO) return talk(npc, def.get(), player) || true;
        if (dev.mce.runtime.play.Overhear.join(player, npc)) return true;
        if (dev.mce.MceServices.get().progress().folks().caught(player, npc)) return true;
        if (Gifts.given(npc, def.get(), player)) return true;
        return talk(npc, def.get(), player);
    }

    private boolean talk(NpcEntity npc, NpcDef def, ServerPlayer player) {
        Optional<ResourceLocation> talk = NpcTurns.talk(player, def, Optional.of(npc));
        if (talk.isEmpty()) return false;
        var shuns = npc.npcId().flatMap(id -> dev.mce.MceServices.get().progress().folks().shuns(player, id));
        if (shuns.isPresent()) {
            shuns.get().says().ifPresent(t -> MceNetwork.send(player, new NpcPayloads.Bark(npc.getId(), t, BARK_TICKS)));
            npc.getLookControl().setLookAt(player);
            return true;
        }
        Optional<NpcDef.Interaction> in = def.interaction();
        if (in.isPresent()) {
            double r = in.get().range() + 1.0; // a little slack over the prompt range
            if (npc.distanceToSqr(player) > r * r) return false;
            if (in.get().require().isPresent()
                    && !(Evaluator.eval(in.get().require().get(), context(player)) instanceof Value.Bool(boolean ok)
                            && ok)) return false;
        }
        dialogues.them.meet(player, npc);
        if (dialogues.start(player, talk.get()) != DialogueService.StartResult.STARTED) {
            return false;
        }
        if (dialogues.held(player.getUUID())) npc.talkingTo = player.getUUID();
        npc.getLookControl().setLookAt(player);
        return true;
    }

    // --- leading (D12) ---

    /**
     * The NPC {@code id} near the player walks {@code points} (world positions), waiting when
     * the player falls more than {@code maxDistance} behind. False if no such NPC is near.
     */
    public boolean lead(
            ServerPlayer player,
            ResourceLocation id,
            List<V3> path,
            Optional<AnchorFrame> frame,
            double speed,
            double maxDistance,
            Runnable done) {
        Optional<NpcEntity> npc = find(player, id, 48);
        if (npc.isEmpty() || path.isEmpty()) return false;
        Vec3 from = npc.get().position();
        List<Vec3> points = path.stream()
                .map(p -> frame.map(f -> {
                            V3 w = f.toWorld(p);
                            return new Vec3(w.x(), w.y(), w.z());
                        })
                        .orElseGet(() -> from.add(p.x(), p.y(), p.z())))
                .toList();
        send(npc.get(), new NpcMotion.Lead(points, speed, maxDistance, player.getUUID(), done));
        return true;
    }

    /** The same without waiting for anybody (D65). */
    public boolean walk(ServerPlayer player, ResourceLocation id, Vec3 to, double speed, Runnable done) {
        Optional<NpcEntity> npc = find(player, id, 128);
        npc.ifPresent(n -> send(n, new NpcMotion.Lead(List.of(to), speed, Double.MAX_VALUE, player.getUUID(), done)));
        return npc.isPresent();
    }

    private static void send(NpcEntity npc, NpcMotion.Lead lead) {
        MceServices.get().progress().world().leaves(npc);
        npc.talkingTo = null;
        npc.motion().startLead(lead);
    }

    // --- barks ---

    void bark(NpcEntity npc, ServerPlayer player, NpcDef.Bark bark) {
        MceNetwork.send(player, new NpcPayloads.Bark(npc.getId(), bark.text(), BARK_TICKS));
        bark.voice().ifPresent(v -> {
            SoundEvent event = BuiltInRegistries.SOUND_EVENT
                    .getOptional(v)
                    .orElseGet(() -> SoundEvent.createVariableRangeEvent(v));
            player.playNotifySound(event, SoundSource.VOICE, 1f, 1f);
        });
    }

    // --- per-player table ---

    /** Face/skin value for player-model NPCs: texture id, or the built-in default skin. */
    public static Optional<String> skin(NpcDef n) {
        return skin(n.model());
    }

    static Optional<String> skin(NpcDef.Model of) {
        if (of instanceof NpcDef.PlayerModel m) {
            return Optional.of(m.skin().map(ResourceLocation::toString).orElse(m.slim() ? "default_slim" : "default"));
        }
        return Optional.empty();
    }

    /** The name this player sees for an NPC. */
    public String nameKey(UUID player, ResourceLocation id, NpcDef n) {
        return n.unknownName().isPresent() && !acquaintances.knows(player, id)
                ? n.unknownName().get()
                : n.name();
    }

    /** How tall somebody is; nothing for one like a player. */
    public Optional<Float> tall(ResourceLocation id) {
        return Optional.ofNullable(registry.get().npcs().get(id))
                .filter(n -> n.model() instanceof NpcDef.GeoModel || n.grown() != 1)
                .map(n -> size(n).height());
    }

    /** The name of somebody everybody knows. */
    public Optional<String> name(ResourceLocation id) {
        return Optional.ofNullable(registry.get().npcs().get(id)).map(NpcDef::name);
    }

    private final Map<ResourceLocation, GeoFiles.Size> sizes = new java.util.HashMap<>();

    /** Models may have changed: they are measured again. */
    public void forgetSizes() {
        sizes.clear();
    }

    /** How much room the body of a character takes (D59); a model only the players have counts as a person. */
    GeoFiles.Size size(NpcDef n) {
        GeoFiles.Size usual = GeoFiles.Size.USUAL;
        if (!(n.model() instanceof NpcDef.GeoModel g) || server == null)
            return new GeoFiles.Size(usual.width() * n.grown(), usual.height() * n.grown());
        GeoFiles.Size one = sizes.computeIfAbsent(
                g.model(),
                id -> StoryAssets.read(server, id)
                        .flatMap(GeoFiles::json)
                        .map(GeoFiles::size)
                        .orElse(GeoFiles.Size.USUAL));
        return new GeoFiles.Size(one.width() * (float) g.scale(), one.height() * (float) g.scale());
    }

    NpcPayloads.Table table(ServerPlayer player) {
        List<NpcPayloads.Entry> entries = new ArrayList<>();
        for (Map.Entry<ResourceLocation, NpcDef> e : registry.get().npcs().entrySet()) {
            NpcDef n = NpcTurns.seen(player, e.getKey(), e.getValue());
            boolean slim = n.model() instanceof NpcDef.PlayerModel m && m.slim();
            entries.add(new NpcPayloads.Entry(
                    e.getKey().toString(),
                    nameKey(player.getUUID(), e.getKey(), n),
                    n.nameColor(),
                    skin(n),
                    slim,
                    n.nameplate().ordinal(),
                    NpcTurns.speaks(player, n)
                            ? n.interaction().map(NpcDef.Interaction::prompt).or(() -> Optional.of("mce.npc.talk"))
                            : Optional.empty(),
                    n.interaction().map(NpcDef.Interaction::range).orElse(3.0).floatValue(),
                    n.model() instanceof NpcDef.GeoModel g
                            ? Optional.of(NpcPayloads.Geo.of(g))
                            : Optional.empty(),
                    n.bubbles(),
                    n.manner(),
                    n.model() instanceof NpcDef.PlayerModel m ? m.face() : dev.mce.data.model.FaceDef.USUAL,
                    n.light(),
                    n.aura().map(ResourceLocation::toString),
                    Gifts.wanted(player, e.getKey(), n),
                    NpcTurns.next(player, n).filter(NpcDef.Talk::mark).isPresent(),
                    n.figure(),
                    n.grown(),
                    n.held()));
        }
        entries.addAll(Dressed.all(player.server));
        return new NpcPayloads.Table(entries);
    }

    public void sendTable(ServerPlayer player) {
        MceNetwork.send(player, table(player));
    }

    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            server = p.server;
            sendTable(p);
        }
    }

    public void onRebuild(MinecraftServer server, StoryRegistry registry) {
        this.server = server;
        forgetSizes();
        server.getPlayerList().getPlayers().forEach(this::sendTable);
    }

    private void revealed(UUID player, ResourceLocation npc) {
        if (server == null) return;
        ServerPlayer p = server.getPlayerList().getPlayer(player);
        if (p != null) sendTable(p);
    }

    void warnOnce(String code, String detail) {
        if (warned.add(code + "|" + detail)) LOGGER.warn("[{}] {}", code, detail);
    }
}
