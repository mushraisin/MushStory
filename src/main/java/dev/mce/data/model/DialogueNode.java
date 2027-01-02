package dev.mce.data.model;

import dev.mce.data.expr.Expr;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Dialogue graph nodes (DATA_FORMAT §6). Codecs live in {@link DialogueCodecs}. */
public sealed interface DialogueNode {
    String id();

    String type();

    /** Outgoing edges in declaration order, for reachability and dangling-reference checks. */
    List<String> successors();

    /** Nodes with a single "next" output. */
    sealed interface Linear extends DialogueNode {
        String next();

        @Override
        default List<String> successors() {
            return List.of(next());
        }
    }

    record Start(String id, String next) implements Linear {
        public String type() {
            return "start";
        }
    }

    /** The player's own words. */
    ResourceLocation HERO = ResourceLocation.fromNamespaceAndPath("mce", "player");

    /** In a talk: whoever the player has spoken to, for one that many characters share (D281). */
    ResourceLocation THEM = ResourceLocation.fromNamespaceAndPath("mce", "them");

    /**
     * The same moment of a talk in other words (D176).
     *
     * @param when it is said so; the first that is true
     * @param acts remarks of these words; those of the line belong to its own
     */
    record Other(
            Expr when,
            String text,
            Optional<Enums.Mood> mood,
            Optional<ResourceLocation> anim,
            Optional<ResourceLocation> voice,
            List<Cue> acts) {
        public Other {
            acts = Cue.sorted(acts);
        }
    }

    /**
     * @param to to whom it is said: a character, else the player (D147)
     * @param instead other words for the same line
     */
    record Line(
            String id,
            Optional<ResourceLocation> speaker,
            String text,
            Optional<String> portrait,
            Optional<ResourceLocation> voice,
            Optional<Integer> ticks,
            boolean introduce,
            Optional<ResourceLocation> anim,
            Optional<Enums.Mood> mood,
            Optional<String> to,
            List<Cue> acts,
            List<Other> instead,
            String next)
            implements Linear {
        public Line {
            acts = Cue.sorted(acts);
        }

        public String type() {
            return "line";
        }

        /** As it is said now. */
        public Line now(java.util.function.Predicate<Expr> is) {
            for (Other o : instead)
                if (is.test(o.when))
                    return new Line(
                            id,
                            speaker,
                            o.text,
                            portrait,
                            o.voice.or(() -> voice),
                            ticks,
                            introduce,
                            o.anim.or(() -> anim),
                            o.mood.or(() -> mood),
                            to,
                            o.acts,
                            List.of(),
                            next);
            return this;
        }
    }

    /** Nobody says anything, but something is done, one remark after another (D147). */
    record Mime(String id, List<Cue> acts, String next) implements Linear {
        public String type() {
            return "act";
        }
    }

    /**
     * The talk goes on when something is so (D148): the player has come, has brought it, has done it.
     *
     * @param npc who reminds of it, after every {@code every} seconds, with the next of {@code says}
     * @param timeout in ticks; then it goes on at {@code timeoutNext}, or at {@code next} without one
     */
    record Until(
            String id,
            Expr when,
            Optional<ResourceLocation> npc,
            List<String> says,
            double every,
            Optional<Integer> timeout,
            Optional<String> timeoutNext,
            String next)
            implements Linear {
        public String type() {
            return "until";
        }

        @Override
        public List<String> successors() {
            return timeoutNext.map(t -> List.of(next, t)).orElse(List.of(next));
        }
    }

    /** Any actions one after another (D42). */
    /** @param await the talk goes on when the player is through with it (D215) */
    record Do(String id, List<Action> actions, boolean await, String next) implements Linear {
        public String type() {
            return "do";
        }
    }

    record Choice(
            String id,
            Optional<String> prompt,
            Optional<Integer> timeout,
            Optional<String> timeoutNext,
            List<ChoiceOption> options,
            Gesture.Signs signs,
            Optional<Vote> vote)
            implements DialogueNode {
        /** Silence is an answer after so long, ticks. */
        private static final int SILENCE = 120;

        /** How long there is to answer; whoever may stay silent has no more than a while. */
        public Optional<Integer> time() {
            return timeout.or(() -> by(Gesture.SILENT) ? Optional.of(SILENCE) : Optional.empty());
        }

        private boolean by(Gesture g) {
            return options.stream().anyMatch(o -> o.by().filter(g::equals).isPresent());
        }

        public String type() {
            return "choice";
        }

        @Override
        public List<String> successors() {
            List<String> out = new java.util.ArrayList<>();
            options.forEach(o -> out.add(o.next()));
            timeoutNext.ifPresent(out::add);
            return out;
        }
    }

    record Case(Expr when, String next) {}

    record Branch(String id, List<Case> cases, String otherwise) implements DialogueNode {
        public String type() {
            return "branch";
        }

        /** The first way that is open now. */
        public String way(java.util.function.Predicate<Expr> open) {
            return cases.stream().filter(c -> open.test(c.when())).map(Case::next).findFirst().orElse(otherwise);
        }

        @Override
        public List<String> successors() {
            List<String> out = new java.util.ArrayList<>();
            cases.forEach(c -> out.add(c.next()));
            out.add(otherwise);
            return out;
        }
    }

    record SetVar(String id, ResourceLocation var, Enums.SetOp op, Expr value, String next) implements Linear {
        public String type() {
            return "set";
        }
    }

    record Give(String id, ResourceLocation item, int count, boolean take, String next) implements Linear {
        public String type() {
            return "give";
        }
    }

    record Quest(String id, ResourceLocation quest, Enums.QuestOp action, Optional<String> objective, String next)
            implements Linear {
        public String type() {
            return "quest";
        }
    }

    record Scene(String id, ResourceLocation scene, boolean await, String next) implements Linear {
        public String type() {
            return "scene";
        }
    }

    /**
     * An NPC leads the player along {@code path} (D12). Points are offsets from the NPC (world
     * axes), or anchor-space when {@code anchor} is set. The NPC waits when the player is more than
     * {@code distance} blocks behind. With {@code wait} the dialogue continues on arrival;
     * without it (default) the dialogue goes on at once, so lines play while walking.
     */
    record Lead(
            String id,
            ResourceLocation npc,
            List<V3> path,
            Optional<String> anchor,
            double speed,
            double distance,
            boolean await,
            String next)
            implements Linear {
        public String type() {
            return "lead";
        }
    }

    record Teleport(String id, V3 pos, Optional<V3> rot, Optional<String> anchor, String next) implements Linear {
        public String type() {
            return "teleport";
        }
    }

    record Wait(String id, int ticks, String next) implements Linear {
        public String type() {
            return "wait";
        }
    }

    /** What the camera shows from now on; without {@code npc} the one who spoke last. */
    record Camera(String id, Enums.TalkView view, java.util.Optional<ResourceLocation> npc, int blend, String next)
            implements Linear {
        public String type() {
            return "camera";
        }
    }

    record Sound(String id, ResourceLocation sound, Enums.AudioCategory category, float volume, String next)
            implements Linear {
        public String type() {
            return "sound";
        }
    }

    record Animation(String id, Target target, ResourceLocation anim, boolean await, String next) implements Linear {
        public String type() {
            return "animation";
        }
    }

    record Spawn(String id, ResourceLocation npc, String actor, V3 pos, String next) implements Linear {
        public String type() {
            return "spawn";
        }
    }

    record Despawn(String id, String actor, String next) implements Linear {
        public String type() {
            return "despawn";
        }
    }

    /** Introduces an NPC: from now on the player sees its real name. */
    record Reveal(String id, ResourceLocation npc, String next) implements Linear {
        public String type() {
            return "reveal";
        }
    }

    record Checkpoint(String id, String name, String next) implements Linear {
        public String type() {
            return "checkpoint";
        }
    }

    record End(String id, Optional<ResourceLocation> ending) implements DialogueNode {
        public String type() {
            return "end";
        }

        @Override
        public List<String> successors() {
            return List.of();
        }
    }
}
