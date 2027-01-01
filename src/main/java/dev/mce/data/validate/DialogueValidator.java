package dev.mce.data.validate;

import dev.mce.data.model.ChoiceOption;
import dev.mce.data.model.Cue;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.DialogueNode.*;
import dev.mce.data.model.Gesture;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Graph checks for one dialogue: duplicate ids, dangling edges,
 * unreachable nodes, instant loops, choices that can show nothing, and every reference.
 */
final class DialogueValidator {
    private final Checks c;
    private final IssueSink.FileScope f;
    private final ResourceLocation id;
    private final DialogueDef d;
    private final Map<String, Integer> index = new HashMap<>();

    DialogueValidator(Checks c, IssueSink.FileScope f, ResourceLocation id, DialogueDef d) {
        this.c = c;
        this.f = f;
        this.id = id;
        this.d = d;
    }

    void run() {
        List<DialogueNode> nodes = d.nodes();
        for (int i = 0; i < nodes.size(); i++) {
            if (index.putIfAbsent(nodes.get(i).id(), i) != null) {
                f.error(
                        at(i) + ".id",
                        "duplicate_id",
                        "node id '" + nodes.get(i).id() + "' is used twice");
            }
        }
        if (!index.containsKey(d.entry()))
            f.error("entry", "dangling_ref", "entry node '" + d.entry() + "' does not exist");
        for (int i = 0; i < d.participants().size(); i++) {
            c.ref(
                    f,
                    "participants[" + i + "]",
                    "npc",
                    c.reg.npcs(),
                    d.participants().get(i));
        }
        texts("settings.calls", d.settings().calls());
        for (int i = 0; i < nodes.size(); i++) node(i, nodes.get(i));
        reachability();
        instantLoops();
    }

    private void node(int i, DialogueNode n) {
        String p = at(i);
        switch (n) {
            case Line l -> {
                c.key(f, id.getNamespace(), p + ".text", l.text());
                boolean hero = l.speaker().filter(DialogueNode.HERO::equals).isPresent();
                Optional<ResourceLocation> who = hero ? Optional.empty() : l.speaker();
                who.ifPresent(s -> c.ref(f, p + ".speaker", "npc", c.reg.npcs(), s));
                if (hero) l.anim().ifPresent(a -> AnimChecks.player(c, f, p + ".anim", a));
                who.ifPresent(s -> l.anim().ifPresent(a -> AnimChecks.npc(c, f, p + ".anim", s, a)));
                if (l.introduce() && l.speaker().isEmpty())
                    f.warn(p + ".introduce", "invalid_value", "introduce needs a speaker");
                if (l.to().filter(t -> !t.equals(Cue.PLAYER)).isPresent()) body(p + ".to", l.to());
                acts(p, who, l.acts());
                for (int k = 0; k < l.instead().size(); k++) {
                    DialogueNode.Other o = l.instead().get(k);
                    String op = p + ".instead[" + k + "]";
                    c.condition(f, op + ".if", o.when());
                    c.key(f, id.getNamespace(), op + ".text", o.text());
                    acts(op, who, o.acts());
                }
                edge(p + ".next", l.next());
            }
            case Choice ch -> choice(p, ch);
            case Branch b -> {
                for (int k = 0; k < b.cases().size(); k++) {
                    String cp = p + ".cases[" + k + "]";
                    c.condition(f, cp + ".if", b.cases().get(k).when());
                    edge(cp + ".next", b.cases().get(k).next());
                }
                edge(p + ".else", b.otherwise());
            }
            case SetVar s -> {
                c.write(f, p, s.var(), s.op(), s.value());
                edge(p + ".next", s.next());
            }
            case Give g -> {
                c.item(f, p + ".item", g.item());
                edge(p + ".next", g.next());
            }
            case Quest q -> {
                c.ref(f, p + ".quest", "quest", c.reg.quests(), q.quest());
                q.objective().ifPresent(o -> c.objective(f, p + ".objective", q.quest(), o));
                edge(p + ".next", q.next());
            }
            case Scene s -> {
                c.ref(f, p + ".scene", "scene", c.reg.scenes(), s.scene());
                edge(p + ".next", s.next());
            }
            case Lead l -> {
                c.ref(f, p + ".npc", "npc", c.reg.npcs(), l.npc());
                edge(p + ".next", l.next());
            }
            case Reveal r -> {
                c.ref(f, p + ".npc", "npc", c.reg.npcs(), r.npc());
                edge(p + ".next", r.next());
            }
            case Spawn s -> {
                c.ref(f, p + ".npc", "npc", c.reg.npcs(), s.npc());
                edge(p + ".next", s.next());
            }
            case Camera cam -> {
                cam.npc().ifPresent(who -> c.ref(f, p + ".npc", "npc", c.reg.npcs(), who));
                if (d.settings().presentation() == dev.mce.data.model.Enums.Presentation.HUD)
                    f.warn(p, "camera_hud", "the camera does not move while the player walks (presentation hud)");
                edge(p + ".next", cam.next());
            }
            case Animation a -> {
                if (a.target() instanceof dev.mce.data.model.Target.Player)
                    AnimChecks.player(c, f, p + ".anim", a.anim());
                else if (a.target() instanceof dev.mce.data.model.Target.Actor t) {
                    for (DialogueNode other : d.nodes()) {
                        if (other instanceof Spawn s && s.actor().equals(t.name()))
                            AnimChecks.npc(c, f, p + ".anim", s.npc(), a.anim());
                    }
                }
                edge(p + ".next", a.next());
            }
            case Until u -> {
                c.condition(f, p + ".when", u.when());
                u.npc().ifPresent(who -> c.ref(f, p + ".npc", "npc", c.reg.npcs(), who));
                texts(p + ".says", u.says());
                u.timeoutNext().ifPresent(t -> edge(p + ".timeoutNext", t));
                edge(p + ".next", u.next());
            }
            case Mime m -> {
                acts(p, Optional.empty(), m.acts());
                edge(p + ".next", m.next());
            }
            case Do a -> {
                c.actions(f, p + ".do", a.actions());
                edge(p + ".next", a.next());
            }
            case Linear l -> edge(p + ".next", l.next());
            case End e -> {}
        }
    }

    private void texts(String p, List<String> keys) {
        for (int k = 0; k < keys.size(); k++) c.key(f, id.getNamespace(), p + "[" + k + "]", keys.get(k));
    }

    /** Remarks (D147). */
    private void acts(String p, Optional<ResourceLocation> speaker, List<Cue> acts) {
        for (int k = 0; k < acts.size(); k++) {
            Cue a = acts.get(k);
            String ap = p + ".acts[" + k + "]";
            boolean me = a.who().filter(Cue.PLAYER::equals).isPresent();
            Optional<ResourceLocation> who =
                    a.who().isEmpty() ? speaker : me ? Optional.empty() : body(ap + ".who", a.who());
            if (a.to().filter(t -> !Set.of(Cue.PLAYER, Cue.AWAY, Cue.DOWN).contains(t)).isPresent())
                body(ap + ".to", a.to());
            a.anim().ifPresent(id -> {
                if (me) AnimChecks.player(c, f, ap + ".anim", id);
                else who.ifPresent(npc -> AnimChecks.npc(c, f, ap + ".anim", npc, id));
            });
            a.item().ifPresent(id -> c.item(f, ap + ".item", id));
            boolean aim = a.to().isPresent() || a.pos().isPresent() || a.anchor().isPresent();
            if (a.act() == Cue.Act.GO && !aim)
                f.warn(ap, "nothing", "it is not said to whom or where");
            if (me && a.act() == Cue.Act.GIVE && a.item().isEmpty()) f.warn(ap, "nothing", "it is not said what is given");
            if (a.act() == Cue.Act.TAKE && a.item().isEmpty() && a.to().orElse(Cue.PLAYER).equals(Cue.PLAYER))
                f.warn(ap, "nothing", "it is not said what is taken");
            if (a.act() == Cue.Act.MOVE && a.anim().isEmpty())
                f.warn(ap, "nothing", "it is not said which movement");
            c.actions(f, ap + ".do", a.does());
        }
    }

    private Optional<ResourceLocation> body(String p, Optional<String> name) {
        Optional<ResourceLocation> id = name.map(ResourceLocation::tryParse);
        id.ifPresentOrElse(
                n -> c.ref(f, p, "npc", c.reg.npcs(), n),
                () -> f.error(p, "invalid_value", "not a character: " + name.orElse("")));
        return id;
    }

    private void choice(String p, Choice ch) {
        ch.prompt().ifPresent(k -> c.key(f, id.getNamespace(), p + ".prompt", k));
        boolean allGated = true;
        for (int k = 0; k < ch.options().size(); k++) {
            ChoiceOption o = ch.options().get(k);
            String op = p + ".options[" + k + "]";
            if (!o.text().isEmpty()) c.key(f, id.getNamespace(), op + ".text", o.text());
            o.disabledReason().ifPresent(r -> c.key(f, id.getNamespace(), op + ".disabledReason", r));
            o.require().ifPresent(r -> c.condition(f, op + ".require", r));
            c.actions(f, op + ".consequences", o.consequences());
            edge(op + ".next", o.next());
            if (o.require().isEmpty() && !o.once()) allGated = false;
        }
        boolean silence = ch.options().stream()
                .anyMatch(o -> o.by().filter(Gesture.SILENT::equals).isPresent()); // that is where the time leads
        if (ch.timeoutNext().isPresent() && ch.timeout().isEmpty()
                || ch.timeout().isPresent() && ch.timeoutNext().isEmpty() && !silence) {
            f.error(p, "invalid_value", "timeout and timeoutNext must be set together");
        }
        ch.timeoutNext().ifPresent(t -> edge(p + ".timeoutNext", t));
        if (allGated && ch.timeoutNext().isEmpty()) {
            f.warn(p + ".options", "choice_dead_end", "every option can be hidden and there is no timeoutNext");
        }
    }

    private void edge(String path, String target) {
        if (!index.containsKey(target)) f.error(path, "dangling_ref", "node '" + target + "' does not exist");
    }

    private void reachability() {
        if (!index.containsKey(d.entry())) return;
        Set<String> seen = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>();
        todo.add(d.entry());
        while (!todo.isEmpty()) {
            String n = todo.poll();
            Integer i = index.get(n);
            if (i == null || !seen.add(n)) continue;
            todo.addAll(d.nodes().get(i).successors());
        }
        for (int i = 0; i < d.nodes().size(); i++) {
            String nid = d.nodes().get(i).id();
            if (!seen.contains(nid) && index.get(nid) == i) {
                f.error(at(i), "unreachable_node", "node '" + nid + "' can never be reached from '" + d.entry() + "'");
            }
        }
    }

    /** A cycle through nodes that never wait for the player or time would spin forever in one tick. */
    private void instantLoops() {
        Map<String, Integer> state = new HashMap<>(); // 1 = on stack, 2 = done
        for (DialogueNode n : d.nodes()) {
            if (!state.containsKey(n.id()) && instant(n)) dfs(n.id(), state);
        }
    }

    private boolean dfs(String nid, Map<String, Integer> state) {
        state.put(nid, 1);
        Integer i = index.get(nid);
        if (i != null) {
            for (String s : d.nodes().get(i).successors()) {
                Integer si = index.get(s);
                if (si == null || !instant(d.nodes().get(si))) continue;
                Integer st = state.get(s);
                if (st != null && st == 1) {
                    f.error(at(si), "instant_loop", "loop through '" + s + "' never waits for the player");
                    state.put(nid, 2);
                    return true;
                }
                if (st == null && dfs(s, state)) {
                    state.put(nid, 2);
                    return true;
                }
            }
        }
        state.put(nid, 2);
        return false;
    }

    private static boolean instant(DialogueNode n) {
        return switch (n) {
            case Line l -> false;
            case Choice ch -> false;
            case Wait w -> false;
            case Until u -> false;
            case Mime m -> m.acts().stream().noneMatch(a -> a.pause() > 0 || a.holds());
            case End e -> false;
            case Scene s -> !s.await();
            case Animation a -> !a.await();
            default -> true;
        };
    }

    private static String at(int i) {
        return "nodes[" + i + "]";
    }
}
