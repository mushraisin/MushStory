package dev.mce.runtime.dialogue;

import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Value;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Enums;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Target;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Typing;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.play.SkipRun;
import dev.mce.runtime.story.Inventories;
import dev.mce.runtime.story.PlayerContext;
import dev.mce.runtime.story.StorySounds;
import dev.mce.runtime.story.StoryTold;
import dev.mce.runtime.story.Travel;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;

/**
 * {@link DialogueHost} bound to one player. Looks the player up by UUID on every call, so a
 * reconnect (new {@link ServerPlayer} object) keeps working. Offline player → presentation is
 * dropped; the runner keeps its cursor and {@link DialogueRunner#represent()} resends on login.
 */
final class PlayerHost extends PlayerContext implements DialogueHost {
    private final DialogueService service;
    private final ResourceLocation dialogue;
    private final DialogueDef def;
    private final StoryRegistry registry;

    /** A scene has begun out of this talk. */
    private boolean shows;

    /** The line that is said now. */
    private int says;

    final Acting acting;
    final Living living;

    PlayerHost(
            DialogueService service, UUID player, ResourceLocation dialogue, DialogueDef def, StoryRegistry registry) {
        super(player, () -> service.player(player), service.variables(), service.acquaintances(), service::warnOnce);
        this.service = service;
        this.dialogue = dialogue;
        this.def = def;
        this.registry = registry;
        this.living = new Living(def.settings(), id -> online().flatMap(p -> service.body(p, id)));
        this.acting = new Acting(dialogue, def, () -> service.player(player), new Acting.Shots() {
            @Override
            public void show(Enums.TalkView view, String about) {
                if (hud()) return;
                shots.told();
                shot(view, about.isEmpty() ? shots.talker() : about, 8);
            }

            @Override
            public void goOn(int mark) {
                online().ifPresent(p -> MceNetwork.send(p, new DialoguePayloads.GoOn(says, mark)));
            }
        });
    }

    /** NPCs this dialogue spawned, by actor name, for {@code despawn}. */
    private final TalkActors actors = new TalkActors();

    private void teleport(ServerPlayer p, V3 pos, Optional<V3> rot, Optional<String> anchor) {
        if (!Travel.go(p, pos, rot, anchor))
            warnOnce("anchor_missing", "teleport to unset anchor " + anchor.orElse("") + " in " + dialogue);
    }

    @Override
    public void teleport(V3 pos, Optional<V3> rot, Optional<String> anchor) {
        online().ifPresent(p -> teleport(p, pos, rot, anchor));
    }

    private VariableStore variables() {
        return service.variables();
    }

    /** The camera of this talk (D63). */
    private final TalkShots shots = new TalkShots();

    private void shot(Enums.TalkView view, String about, int blend) {
        online().ifPresent(p -> {
            int who = Optional.ofNullable(ResourceLocation.tryParse(about))
                    .filter(id -> !about.isEmpty())
                    .flatMap(id -> MceServices.get().npcs().speaker(p, id))
                    .map(net.minecraft.world.entity.Entity::getId)
                    .orElse(-1);
            // nobody is there to look at: a letter, a voice
            if (who < 0 && view != Enums.TalkView.ME && view != Enums.TalkView.EYES) return;
            MceNetwork.send(p, new DialoguePayloads.Shot(view, who, blend));
        });
    }

    @Override
    public void showLine(int token, DialogueNode.Line line) {
        boolean hero = line.speaker().filter(DialogueNode.HERO::equals).isPresent();
        Optional<ResourceLocation> who = hero ? dev.mce.runtime.story.PlayerContext.played(player) : line.speaker();
        Optional<NpcDef> npc = who.map(registry.npcs()::get);
        Optional<String> portrait =
                line.portrait().flatMap(p -> npc.map(n -> n.portraits().get(p))).map(ResourceLocation::toString);
        int auto = line.ticks().orElse(def.settings().autoAdvance() ? 40 : -1);
        var payload = new DialoguePayloads.Line(
                token,
                dialogue + "#" + line.id(),
                hero
                        ? npc.map(NpcDef::name)
                                .or(() -> online().map(p -> p.getGameProfile().getName()))
                        : who.flatMap(id -> npc.map(n -> displayName(id, n))),
                npc.map(NpcDef::nameColor).orElse(0xFFFFFF),
                line.text(),
                portrait,
                hero ? Optional.of(DialoguePayloads.OWN_SKIN) : npc.flatMap(NpcService::skin),
                line.voice().map(ResourceLocation::toString),
                auto,
                def.settings().typewriterCps(),
                def.settings().skippable(),
                hud(),
                line.speaker().map(ResourceLocation::toString),
                line.mood().or(() -> line.portrait().flatMap(Enums.Mood::named)).orElse(Enums.Mood.NEUTRAL).id,
                line.acts().stream()
                        .map(c -> new Typing.Mark(c.at(), c.holds() ? Typing.UNTIL : c.pause()))
                        .toList(),
                def.settings().letters().of(npc.filter(NpcDef::high).isPresent()));
        String before = shots.talker();
        Optional<Enums.TalkView> view =
                hero ? Optional.of(Enums.TalkView.ME) : shots.line(line.speaker().map(ResourceLocation::toString));
        // the first view comes softly, the others change at once, as in a film
        if (def.settings().film() && !hud()) view.ifPresent(v -> shot(v, shots.talker(), before.isEmpty() ? 14 : 0));
        online().ifPresent(p -> {
            MceNetwork.send(p, payload);
            service.said(player, line.text());
            if (!hud())
                line.speaker()
                        .flatMap(id -> MceServices.get().npcs().speaker(p, id))
                        .ifPresent(e -> MceServices.get().npcs().turnTo(e, p));
        });
        says = token;
        acting.line(line);
    }

    @Override
    public boolean left(Optional<ResourceLocation> npc) {
        return online().filter(p -> living.left(p, npc.orElse(null))).isPresent();
    }

    /** They are dead, or watch something this talk has not begun. */
    boolean elsewhere(ServerPlayer p) {
        return p.isDeadOrDying()
                || !shows && MceServices.get().scenes().watching(player).isPresent();
    }

    @Override
    public void acted(int count) {
        acting.acted(count);
    }

    @Override
    public boolean going() { return acting.going(); }

    @Override
    public void said() {
        acting.said();
    }

    @Override
    public void mime(int token, DialogueNode.Mime m) {
        acting.mime(m);
    }

    @Override
    public int mimes() {
        return acting.mimes();
    }

    /** After a player who went away. */
    void call(NpcEntity who, String text) {
        remind(who.npcId(), text);
    }

    /** Said by the way: nobody has to answer it and nothing waits for it. */
    @Override
    public void remind(Optional<ResourceLocation> who, String text) {
        Optional<NpcDef> npc = who.map(registry.npcs()::get);
        online().ifPresent(p -> MceNetwork.send(
                p,
                DialoguePayloads.Line.passing(
                        dialogue + "#",
                        who.flatMap(id -> npc.map(n -> displayName(id, n))),
                        npc.map(NpcDef::nameColor).orElse(0xFFFFFF),
                        text,
                        npc.flatMap(NpcService::skin),
                        who.map(ResourceLocation::toString),
                        def.settings(),
                        npc.filter(NpcDef::high).isPresent())));
    }

    @Override
    public int animate(DialogueNode.Animation a) {
        int length = Optional.ofNullable(registry.animations().get(a.anim()))
                .map(dev.mce.data.model.AnimDef::length)
                .orElse(0);
        if (a.target() instanceof Target.Player) {
            online().ifPresent(p -> MceServices.get().animations().play(p, a.anim(), false, 1));
            return length;
        }
        NpcEntity npc = a.target() instanceof Target.Actor t ? actor(t.name()) : null;
        if (npc == null || npc.isRemoved()) {
            warnOnce("animation_target", "animation target must be the player or an actor spawned by " + dialogue);
            return 0;
        }
        npc.playAnimation(a.anim(), false, 1.0);
        return length;
    }

    /** Spawned by this talk, or a character that stands near, by its id. */
    private NpcEntity actor(String name) {
        NpcEntity mine = actors.get(name);
        return mine == null && name.contains(":") && acting.somebody(name) instanceof NpcEntity n ? n : mine;
    }

    String talker() {
        return shots.talker();
    }

    /** The body of the one who spoke last, or -1. */
    private int asks() {
        ResourceLocation id = shots.talker().isEmpty() ? null : ResourceLocation.tryParse(shots.talker());
        return online().flatMap(p ->
                        id == null ? Optional.empty() : MceServices.get().npcs().speaker(p, id))
                .map(NpcEntity::getId)
                .orElse(-1);
    }

    @Override
    public void showChoice(int token, DialogueNode.Choice choice, List<Offer> offers) {
        acting.asks();
        List<DialoguePayloads.Option> options = Offers.of(offers, this);
        var payload = new DialoguePayloads.Choice(
                token,
                choice.prompt(),
                choice.time().orElse(-1),
                def.settings().skippable(),
                hud(),
                options,
                choice.signs().id,
                asks());
        if (options.stream().anyMatch(o -> !o.by().isEmpty()) && !shots.talker().isEmpty()) // to see the answer
        online().ifPresent(p -> MceServices.get()
                .npcs()
                .speaker(p, ResourceLocation.parse(shots.talker()))
                .filter(n -> n.getNavigation().isDone())
                .ifPresent(n -> MceServices.get().npcs().turnTo(n, p)));
        if (def.settings().film() && !hud() && payload.byHead()) shot(Enums.TalkView.BOTH, shots.talker(), 8);
        online().ifPresent(p -> service.votes.show(p, dialogue, choice, payload));
    }

    /** Real name once introduced (or when the NPC has no unknownName), otherwise the stranger name. */
    private String displayName(ResourceLocation id, NpcDef n) {
        if (n.unknownName().isEmpty() || service.acquaintances().knows(player, id)) return n.name();
        return n.unknownName().get();
    }

    @Override
    public void message(String textKey) {
        online().ifPresent(p -> MceNetwork.send(
                p, new dev.mce.runtime.net.QuestPayloads.Notify(4, textKey, java.util.Optional.empty())));
    }

    @Override
    public void together(dev.mce.data.model.Action.Pair what) {
        online().ifPresent(p -> MceServices.get().npcs().pairs().start(p, what));
    }

    /** The place in the talk what is done now belongs to. */
    private String at = "";

    @Override
    public void apply(List<dev.mce.data.model.Action> all, String at) {
        this.at = at;
        all.forEach(this::apply);
    }

    @Override
    public void run(dev.mce.data.model.Action.Kit what) {
        online().ifPresent(p -> dev.mce.runtime.story.Actions.run(p, List.of(what), "dialogue " + dialogue + " " + at));
    }

    @Override
    public void reveal(ResourceLocation npc) {
        if (service.acquaintances().reveal(player, npc)) service.log().debug("{} met {}", player, npc);
    }

    private boolean hud() {
        return def.settings().presentation() == Enums.Presentation.HUD;
    }

    @Override
    public void close(int token, Optional<ResourceLocation> ending) {
        acting.end();
        online().ifPresent(p -> {
            MceNetwork.send(p, new DialoguePayloads.Close(token));
            MceServices.get().progress().told().over(p, dialogue, shots.spoke());
        });
        ending.ifPresent(e -> {
            service.log().info("{} reached ending {} in {}", player, e, dialogue);
            online().ifPresent(p -> dev.mce.MceServices.get().progress().ending(p, e));
        });
    }

    @Override
    public void setVariable(ResourceLocation var, Enums.SetOp op, Value value) {
        VariableStore.SetResult r = variables().apply(var, player, op, value);
        if (r != VariableStore.SetResult.OK) warnOnce("set_" + r.name().toLowerCase(), var + " in " + dialogue);
    }

    @Override
    public void give(ResourceLocation itemId, int count, boolean take) {
        Optional<ServerPlayer> p = online();
        if (p.isEmpty() || !Inventories.give(p.get(), itemId, count, take)) {
            warnOnce("give_failed", itemId + " in " + dialogue);
        }
    }

    @Override
    public void quest(ResourceLocation quest, Enums.QuestOp op, Optional<String> objective) {
        online().ifPresent(p -> MceServices.get().quests().apply(p, quest, op, objective));
    }

    @Override
    public boolean playScene(ResourceLocation scene) {
        shows = true;
        return online().map(p -> service.playScene(p, scene)).orElse(false);
    }

    @Override
    public boolean lead(DialogueNode.Lead lead) {
        return online().map(p -> service.lead(p, lead)).orElse(false);
    }

    @Override
    public UUID who() { return player; }

    @Override
    public boolean travels() { return SkipRun.on(player); }

    @Override
    public void suspend(int token) {
        online().ifPresent(p -> MceNetwork.send(p, new DialoguePayloads.Close(token)));
    }

    @Override
    public void openDialogue(ResourceLocation next) {
        service.queue(player, next);
    }

    @Override
    public void checkpoint(String name) {
        service.checkpoint(player, name);
    }

    @Override
    public void cosmetic(DialogueNode node) {
        if (node instanceof DialogueNode.Sound s) {
            SoundEvent event = BuiltInRegistries.SOUND_EVENT
                    .getOptional(s.sound())
                    .orElseGet(() -> SoundEvent.createVariableRangeEvent(s.sound()));
            online().ifPresent(p -> StorySounds.play(p, event, s.category(), s.volume()));
        } else if (node instanceof DialogueNode.Teleport t) {
            online().ifPresent(p -> teleport(p, t.pos(), t.rot(), t.anchor()));
        } else if (node instanceof DialogueNode.Spawn s) {
            online().ifPresent(p -> actors.bring(p, s));
        } else if (node instanceof DialogueNode.Animation a) {
            animate(a);
        } else if (node instanceof DialogueNode.Despawn d) {
            actors.take(d.actor());
        } else if (node instanceof DialogueNode.Camera c && !hud()) {
            shots.told();
            shot(c.view(), c.npc().map(ResourceLocation::toString).orElse(shots.talker()), c.blend());
        }
    }

    @Override
    public void chose(String words) {
        online().ifPresent(p -> MceServices.get().progress().told().chose(p, StoryTold.answer(words)));
    }

    @Override
    public boolean picked(String onceKey) {
        return service.picked().has(player, onceKey);
    }

    @Override
    public void markPicked(String onceKey) {
        service.picked().add(player, onceKey);
    }
}
