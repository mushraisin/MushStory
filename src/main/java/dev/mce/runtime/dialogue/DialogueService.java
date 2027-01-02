package dev.mce.runtime.dialogue;

import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import dev.mce.runtime.story.StoryPause;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.variables.VariableStore;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dialogue cursors per player (ARCHITECTURE §3). Server thread only. A session survives logout
 * while the server runs, so a reconnect resumes at the current line. Persistence across restarts
 * (attachments) comes with SaveService in M7.
 */
public final class DialogueService implements SceneDirector.DialoguePort {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Dialogue");
    /** Replies rejected per player before further rejections are only counted, not logged. */
    private static final int LOGGED_REJECTS = 5;

    private final Supplier<StoryRegistry> registry;
    private final VariableStore variables;
    private final Acquaintances acquaintances;
    final Map<UUID, DialogueRunner> sessions = new HashMap<>();
    final Map<UUID, List<DialogueRunner>> aside = new HashMap<>();
    final Map<UUID, ArrayDeque<ResourceLocation>> queued = new HashMap<>();
    private final PickedAnswers picked = new PickedAnswers();
    public final Them them = new Them();
    private final Map<UUID, String> checkpoints = new HashMap<>();
    private final Map<UUID, Integer> rejects = new HashMap<>();
    private final Set<String> warned = new HashSet<>();
    private MinecraftServer server;
    private BiPredicate<ServerPlayer, ResourceLocation> scenes = (p, s) -> false;
    private NpcService npcs;
    private int tokens;
    final TalkVotes votes = new TalkVotes(this);
    /** Which of several talks goes on, and what is left of them when the player goes. */
    public final TalkTurns turns = new TalkTurns(this);

    public DialogueService(Supplier<StoryRegistry> registry, VariableStore variables, Acquaintances acquaintances) {
        this.registry = registry;
        this.variables = variables;
        this.acquaintances = acquaintances;
    }

    /** Connects scene playback (set once at startup; avoids a construction cycle). */
    public void connectScenes(BiPredicate<ServerPlayer, ResourceLocation> scenes) {
        this.scenes = scenes;
    }

    public void connectNpcs(NpcService npcs) {
        this.npcs = npcs;
    }

    boolean lead(ServerPlayer player, DialogueNode.Lead lead) {
        if (npcs == null) return false;
        Optional<AnchorFrame> frame = lead.anchor()
                .flatMap(a -> AnchorStore.get(player.server).find(a))
                .map(AnchorStore.Anchor::frame);
        if (lead.anchor().isPresent() && frame.isEmpty())
            warnOnce("anchor_missing", "lead uses unset anchor " + lead.anchor().get());
        UUID id = player.getUUID();
        DialogueRunner mine = sessions.get(id); // it may be put aside when they arrive
        boolean ok = npcs.lead(player, lead.npc(), lead.path(), frame, lead.speed(), lead.distance(), () -> {
            if (mine == null) return;
            mine.resumeAfterLead();
            afterChange(id, mine);
        });
        if (!ok) warnOnce("lead_no_npc", lead.npc() + " is not near the player; lead skipped");
        return ok;
    }

    /** Where somebody of a talk is, also far away. */
    Optional<Living.Body> body(ServerPlayer p, ResourceLocation id) {
        if (npcs == null) return Optional.empty();
        return npcs.speaker(p, id)
                .map(n -> new Living.Body(n.level(), n.position()))
                .or(() -> NpcPlaces.far(p, id).map(f -> new Living.Body(f.level(), f.at())));
    }

    boolean playScene(ServerPlayer player, ResourceLocation scene) {
        return scenes.test(player, scene);
    }

    // --- SceneDirector.DialoguePort ---

    @Override
    public boolean startDialogue(ServerPlayer player, ResourceLocation dialogue) {
        return start(player, dialogue) == StartResult.STARTED;
    }

    @Override
    public boolean inDialogue(UUID player) {
        return sessions.containsKey(player);
    }

    /** Stands and talks; a talk on the way leaves the player free. */
    public boolean held(UUID player) {
        DialogueRunner r = sessions.get(player);
        return r != null && !r.definition().settings().alive();
    }

    /** The character who spoke last to this player, "" without one. */
    public String talker(UUID player) {
        DialogueRunner r = sessions.get(player);
        return r != null && r.host() instanceof PlayerHost h ? h.talker() : "";
    }

    /** They are in the middle of a talk with this one. */
    public boolean speaksWith(UUID player, NpcEntity npc) {
        DialogueRunner r = sessions.get(player);
        return r != null && r.host() instanceof PlayerHost h && h.acting.has(npc);
    }

    @Override
    public void sceneFinished(UUID player) {
        List<DialogueRunner> all = new ArrayList<>(aside.getOrDefault(player, List.of()));
        if (sessions.containsKey(player)) all.add(sessions.get(player));
        for (DialogueRunner r : all) {
            r.resumeAfterScene();
            afterChange(player, r);
        }
    }

    Acquaintances acquaintances() {
        return acquaintances;
    }

    public enum StartResult {
        STARTED,
        UNKNOWN_DIALOGUE
    }

    public StartResult start(ServerPlayer player, ResourceLocation id) {
        return start(player, id, "");
    }

    /** @param from the node to begin with, for an author who tries a part of the talk; empty for its beginning */
    public StartResult start(ServerPlayer player, ResourceLocation id, String from) {
        return start(player, id, from, from.isEmpty());
    }

    StartResult start(ServerPlayer player, ResourceLocation id, String from, boolean keep) {
        server = player.server;
        StoryRegistry r = registry.get();
        DialogueDef def = r.dialogues().get(id);
        if (def == null) return StartResult.UNKNOWN_DIALOGUE;
        def = them.of(player, def);
        UUID uuid = player.getUUID();
        MceServices.get().scenes().rewind.point(player, "dialogue", id);
        aside(uuid, id, keep);
        // tokens are unique across sessions so a reply to an old dialogue never matches a new one
        PlayerHost host = new PlayerHost(this, uuid, id, def, r);
        DialogueRunner runner = new DialogueRunner(id, def, host, tokens += 1000);
        sessions.put(uuid, runner);
        host.acting.begin(player);
        begins.accept(player, id);
        runner.start(from);
        afterChange(uuid, runner);
        return StartResult.STARTED;
    }

    /** A talk on the way waits while they talk with somebody else; any other is broken off. */
    private void aside(UUID uuid, ResourceLocation next, boolean keep) {
        DialogueRunner old = sessions.remove(uuid);
        List<DialogueRunner> all = aside.computeIfAbsent(uuid, k -> new ArrayList<>());
        if (old != null) all.add(old);
        all.removeIf(r -> {
            boolean stays = keep && r.definition().settings().alive() && !r.id().equals(next);
            if (stays) {
                r.hold();
                waits(r, true);
            } else r.stop();
            return !stays;
        });
    }

    static void waits(DialogueRunner r, boolean aside) {
        if (r.host() instanceof PlayerHost h) h.acting.aside = aside;
    }

    /** What was put aside goes on, the last one first. */
    private void goOn(UUID uuid) {
        List<DialogueRunner> all = aside.getOrDefault(uuid, List.of());
        if (all.isEmpty() || sessions.containsKey(uuid)) return;
        DialogueRunner back = all.remove(all.size() - 1);
        sessions.put(uuid, back);
        waits(back, false);
        if (player(uuid).filter(p -> TalkTurns.waitsFar(p, back)).isEmpty()) back.goOn();
        afterChange(uuid, back);
    }

    /** All talks of this player are over. */
    public boolean stop(ServerPlayer player) {
        aside.getOrDefault(player.getUUID(), List.of()).forEach(DialogueRunner::stop);
        aside.remove(player.getUUID());
        DialogueRunner runner = sessions.remove(player.getUUID());
        queued.remove(player.getUUID());
        if (runner == null) return false;
        runner.stop();
        return true;
    }

    public Optional<DialogueRunner> session(UUID player) {
        return Optional.ofNullable(sessions.get(player));
    }

    // --- payloads (main thread, see MceNetwork) ---

    public void onAdvance(ServerPlayer player, DialoguePayloads.Advance p) {
        DialogueRunner runner = sessions.get(player.getUUID());
        if (runner == null) return;
        if (p.leave()) {
            if (runner.definition().settings().skippable() && p.token() == runner.token()) {
                sessions.remove(player.getUUID());
                runner.stop();
                goOn(player.getUUID());
            } else reject(player, "leave", DialogueRunner.Reply.NOT_OFFERED);
            return;
        }
        DialogueRunner.Reply reply = runner.advance(p.token());
        if (reply != DialogueRunner.Reply.ACCEPTED) reject(player, "advance", reply);
        afterChange(player.getUUID(), runner);
    }

    public void onActed(ServerPlayer player, DialoguePayloads.Acted p) {
        DialogueRunner runner = sessions.get(player.getUUID());
        if (runner != null) runner.acted(p.token(), p.count());
    }

    public void onChoose(ServerPlayer player, DialoguePayloads.Choose p) {
        DialogueRunner runner = sessions.get(player.getUUID());
        if (votes.takes(player, p) || runner == null) return;
        Optional<String> said = runner.offered(p.index());
        // before what is answered to it
        if (p.token() == runner.token()) said.ifPresent(key -> heard.said(player.getUUID(), true, key));
        DialogueRunner.Reply reply = runner.choose(p.token(), p.index());
        if (reply != DialogueRunner.Reply.ACCEPTED) reject(player, "choice " + p.index(), reply);
        afterChange(player.getUUID(), runner);
    }

    private void reject(ServerPlayer player, String what, DialogueRunner.Reply reply) {
        int n = rejects.merge(player.getUUID(), 1, Integer::sum);
        // stale tokens happen normally (double click, lag); log only the first few per player
        String who = player.getGameProfile().getName();
        if (n <= LOGGED_REJECTS) LOGGER.warn("Rejected dialogue {} from {}: {}", what, who, reply);
    }

    /** The question of a vote on the screen of a player, or 0. */
    public int asked(UUID player) {
        return votes.token(player);
    }

    /** Most have said it (D204). */
    void voted(UUID player, DialogueRunner runner, int index) {
        runner.offered(index).ifPresent(key -> heard.said(player, true, key));
        runner.voted(index);
        afterChange(player, runner);
    }

    // --- events ---

    public void onServerTick(ServerTickEvent.Post event) {
        server = event.getServer();
        votes.tick();
        if (sessions.isEmpty()) return;
        for (Map.Entry<UUID, DialogueRunner> e : new ArrayList<>(sessions.entrySet())) {
            ServerPlayer p = player(e.getKey()).orElse(null);
            if (p == null || StoryPause.on(e.getKey())) continue; // paused while offline, or with a window open
            if (e.getValue().host() instanceof PlayerHost h) {
                h.acting.tick();
                if (!h.living.tick(p, e.getValue(), h.acting.speaker(), h.elsewhere(p), h::call))
                    e.getValue().stop();
            }
            if (!votes.counts(e.getValue())) e.getValue().tick();
            afterChange(e.getKey(), e.getValue());
            if (sessions.get(e.getKey()) == e.getValue()) turns.next(p, e.getValue());
        }
    }

    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            server = p.server;
            rejects.remove(p.getUUID());
            DialogueRunner runner = sessions.get(p.getUUID());
            if (runner != null) runner.represent();
        }
    }

    public void onServerStopped(ServerStoppedEvent event) {
        votes.clear();
        sessions.clear();
        aside.clear();
        queued.clear();
        picked.clear();
        checkpoints.clear();
        rejects.clear();
        warned.clear();
        server = null;
    }

    /** Drops finished sessions and starts a queued follow-up dialogue, if any. */
    void afterChange(UUID uuid, DialogueRunner runner) {
        if (runner.state() != DialogueRunner.State.DONE) return;
        if (sessions.get(uuid) == runner) sessions.remove(uuid);
        if (runner.completed()) player(uuid).ifPresent(p -> endListener.accept(p, runner.id()));
        ArrayDeque<ResourceLocation> q = queued.get(uuid);
        ResourceLocation next = q == null ? null : q.poll();
        if (q != null && q.isEmpty()) queued.remove(uuid);
        if (next != null) {
            player(uuid).ifPresent(p -> {
                if (start(p, next) != StartResult.STARTED) warnOnce("unknown_dialogue", next.toString());
            });
        } else goOn(uuid);
    }

    // --- used by PlayerHost ---

    Optional<ServerPlayer> player(UUID uuid) {
        return server == null
                ? Optional.empty()
                : Optional.ofNullable(server.getPlayerList().getPlayer(uuid));
    }

    VariableStore variables() {
        return variables;
    }

    Logger log() {
        return LOGGER;
    }

    private BiConsumer<ServerPlayer, ResourceLocation> endListener = (p, d) -> {};

    /** Hears of every talk before its first word. */
    public BiConsumer<ServerPlayer, ResourceLocation> begins = (p, d) -> {};

    /** Called when a dialogue reaches an end node (talk objectives). */
    public void onCompleted(BiConsumer<ServerPlayer, ResourceLocation> listener) {
        this.endListener = listener;
    }

    private Heard heard = (p, me, key) -> {};

    public void onSaid(Heard who) {
        heard = who;
    }

    void said(UUID player, String key) {
        heard.said(player, false, key);
    }

    /** Starts now, or after the current dialogue of this player ends. */
    public void startOrQueue(ServerPlayer player, ResourceLocation dialogue) {
        DialogueRunner now = sessions.get(player.getUUID());
        if (now != null && !TalkTurns.waitsFar(player, now)) queue(player.getUUID(), dialogue);
        else if (start(player, dialogue) == StartResult.UNKNOWN_DIALOGUE)
            warnOnce("unknown_dialogue", dialogue.toString());
    }

    void queue(UUID player, ResourceLocation dialogue) {
        queued.computeIfAbsent(player, k -> new ArrayDeque<>()).add(dialogue);
    }

    void checkpoint(UUID player, String name) { checkpoints.put(player, name); }

    public Optional<String> lastCheckpoint(UUID player) {
        return Optional.ofNullable(checkpoints.get(player));
    }

    public PickedAnswers picked() {
        return picked;
    }

    void warnOnce(String code, String detail) {
        if (warned.add(code + "|" + detail)) LOGGER.warn("[{}] {}", code, detail);
    }

    /** For commands and tests: ids of all loaded dialogues. */
    public List<ResourceLocation> known() {
        return registry.get().dialogues().keySet().stream().sorted().toList();
    }
}
