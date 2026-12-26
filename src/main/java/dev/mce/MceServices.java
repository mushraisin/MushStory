package dev.mce;

import dev.mce.core.Look;
import dev.mce.core.MceInfo;
import dev.mce.core.config.ServerConfig;
import dev.mce.runtime.anim.AnimationService;
import dev.mce.runtime.authoring.AuthoringService;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.effect.EffectService;
import dev.mce.runtime.net.ClientBridge;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.quest.QuestService;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.story.CodeLocks;
import dev.mce.runtime.story.NoteBook;
import dev.mce.runtime.story.StoryManager;
import dev.mce.runtime.story.StoryProgress;
import dev.mce.runtime.trigger.TriggerService;
import dev.mce.runtime.variables.VariableStore;
import java.util.Objects;
import java.util.Optional;

/**
 * The single service locator. Lives in the root
 * package because it wires every layer; only entry points (commands, event handlers) call
 * {@link #get()}, everything else receives services through constructors (DECISIONS D7).
 */
public final class MceServices {
    private static volatile MceServices instance;

    private final MceInfo info;
    private final ServerConfig serverConfig;
    private final StoryManager stories;
    private final VariableStore variables;
    private final DialogueService dialogues;
    private final SceneDirector scenes;
    private final NpcService npcs;
    private final QuestService quests;
    private final TriggerService triggers;
    private final AuthoringService authoring;
    private final AnimationService animations;
    private final NoteBook notes;
    private final CodeLocks locks;
    private final StoryProgress progress;
    private final EffectService effects;
    /** Set once by the client entry point on the physical client; empty on a dedicated server. */
    private volatile ClientBridge clientBridge;

    /** How the windows look; only the client changes it. */
    private volatile Look look = Look.USUAL;

    /** Both sides ask it, so that a game of one player has one. */
    private static final dev.mce.runtime.play.DarkLamps LAMPS = new dev.mce.runtime.play.DarkLamps();

    public MceServices(
            MceInfo info,
            ServerConfig serverConfig,
            StoryManager stories,
            VariableStore variables,
            DialogueService dialogues,
            SceneDirector scenes,
            NpcService npcs,
            QuestService quests,
            TriggerService triggers,
            AuthoringService authoring,
            AnimationService animations,
            NoteBook notes,
            CodeLocks locks,
            StoryProgress progress,
            EffectService effects) {
        this.info = Objects.requireNonNull(info, "info");
        this.serverConfig = Objects.requireNonNull(serverConfig, "serverConfig");
        this.stories = Objects.requireNonNull(stories, "stories");
        this.variables = Objects.requireNonNull(variables, "variables");
        this.dialogues = Objects.requireNonNull(dialogues, "dialogues");
        this.scenes = Objects.requireNonNull(scenes, "scenes");
        this.npcs = Objects.requireNonNull(npcs, "npcs");
        this.quests = Objects.requireNonNull(quests, "quests");
        this.triggers = Objects.requireNonNull(triggers, "triggers");
        this.authoring = Objects.requireNonNull(authoring, "authoring");
        this.animations = Objects.requireNonNull(animations, "animations");
        this.notes = Objects.requireNonNull(notes, "notes");
        this.locks = Objects.requireNonNull(locks, "locks");
        this.progress = Objects.requireNonNull(progress, "progress");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    /** The look that is on, the usual one before the game has started. */
    public static Look look() {
        MceServices s = instance;
        return s == null ? Look.USUAL : s.look;
    }

    /** Also before the game has started: the light engine does not wait. */
    public static dev.mce.runtime.play.DarkLamps lamps() {
        return LAMPS;
    }

    public void wear(Look next) {
        look = Objects.requireNonNull(next, "look");
    }

    public static void init(MceServices services) {
        Objects.requireNonNull(services, "services");
        if (instance != null) {
            throw new IllegalStateException("MceServices already initialised");
        }
        instance = services;
    }

    public static MceServices get() {
        MceServices current = instance;
        if (current == null) {
            throw new IllegalStateException("MceServices not initialised yet");
        }
        return current;
    }

    public MceInfo info() {
        return info;
    }

    public ServerConfig serverConfig() {
        return serverConfig;
    }

    public StoryManager stories() {
        return stories;
    }

    public VariableStore variables() {
        return variables;
    }

    public DialogueService dialogues() {
        return dialogues;
    }

    public SceneDirector scenes() {
        return scenes;
    }

    public QuestService quests() {
        return quests;
    }

    public AuthoringService authoring() {
        return authoring;
    }

    public AnimationService animations() {
        return animations;
    }

    public NoteBook notes() {
        return notes;
    }

    public StoryProgress progress() {
        return progress;
    }

    public EffectService effects() {
        return effects;
    }

    public CodeLocks locks() {
        return locks;
    }

    public TriggerService triggers() {
        return triggers;
    }

    public NpcService npcs() {
        return npcs;
    }

    public Optional<ClientBridge> clientBridge() {
        return Optional.ofNullable(clientBridge);
    }

    public void installClientBridge(ClientBridge bridge) {
        if (clientBridge != null) throw new IllegalStateException("client bridge already installed");
        clientBridge = Objects.requireNonNull(bridge, "bridge");
    }
}
