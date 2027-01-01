package dev.mce.runtime.dialogue;

import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.ChoiceOption;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Server-side cursor through one dialogue graph for one player. Pure state machine: no world
 * access except through {@link DialogueHost}. Every presentation gets a fresh token; client
 * replies must echo it, so stale or forged replies are rejected (ARCHITECTURE §6 "Trust").
 */
public final class DialogueRunner {
    /** Guard against graphs that loop without a blocking node (validator reports them too). */
    static final int MAX_STEPS = 10_000;

    public enum State {
        RUNNING,
        AWAIT_ADVANCE,
        AWAIT_CHOICE,
        WAITING,
        /** Waiting for a scene started with {@code "wait": true} to end. */
        AWAIT_SCENE,
        /** Waiting for an NPC lead with {@code "wait": true} to arrive. */
        AWAIT_LEAD,
        /** Until something is so (D148). */
        AWAIT_UNTIL,
        DONE
    }

    public enum Reply {
        ACCEPTED,
        NOT_WAITING,
        STALE_TOKEN,
        NOT_OFFERED
    }

    private final ResourceLocation id;
    private final DialogueDef def;
    private final DialogueHost host;
    private final Map<String, DialogueNode> nodes = new HashMap<>();
    private State state = State.RUNNING;
    private DialogueNode node;
    private int token;
    private int waitTicks;
    private int timeoutLeft = -1;
    private Awaits awaits;

    private boolean held;
    /** What it waited for has come while it was held. */
    private boolean arrived;

    private List<DialogueHost.Offer> offers = List.of();

    public DialogueRunner(ResourceLocation id, DialogueDef def, DialogueHost host, int firstToken) {
        this.id = id;
        this.def = def;
        this.host = host;
        this.token = firstToken;
        def.nodes().forEach(n -> nodes.putIfAbsent(n.id(), n));
    }

    public ResourceLocation id() {
        return id;
    }

    public DialogueDef definition() {
        return def;
    }

    public State state() {
        return state;
    }

    public int token() {
        return token;
    }

    public Optional<DialogueNode> node() {
        return Optional.ofNullable(node);
    }

    public void start() { start(""); }

    /** Begins with this node; without it, or when there is none, with the first one. */
    public void start(String from) {
        jump(def.nodes().stream().anyMatch(n -> n.id().equals(from)) ? from : def.entry());
    }

    /** Continues after a line. */
    public Reply advance(int replyToken) {
        if (state != State.AWAIT_ADVANCE || held) return Reply.NOT_WAITING;
        if (replyToken != token) return Reply.STALE_TOKEN;
        host.said();
        if (host.going()) { // the next words come when they are there
            state = State.WAITING;
            waitTicks = 1;
            host.suspend(++token);
        } else jump(((DialogueNode.Line) node).next());
        return Reply.ACCEPTED;
    }

    /** So many remarks of the line have come on the screen of the player (D147). */
    public Reply acted(int replyToken, int count) {
        if (state != State.AWAIT_ADVANCE) return Reply.NOT_WAITING;
        if (replyToken != token) return Reply.STALE_TOKEN;
        host.acted(count);
        return Reply.ACCEPTED;
    }

    /** The words of an option that is offered now. */
    Optional<String> offered(int index) {
        return offers.stream()
                .filter(o -> o.index() == index)
                .map(o -> o.option().words())
                .findFirst();
    }

    /** Picks an option; only enabled offers of the current presentation are accepted. */
    public Reply choose(int replyToken, int index) {
        if (state != State.AWAIT_CHOICE || held) return Reply.NOT_WAITING;
        if (replyToken != token) return Reply.STALE_TOKEN;
        DialogueHost.Offer offer = offers.stream()
                .filter(o -> o.index() == index && o.enabled())
                .findFirst()
                .orElse(null);
        // conditions are checked again: the world may have changed while the menu was open
        if (offer == null || !Offers.allowed(offer.option(), host)) return Reply.NOT_OFFERED;
        take(offer.option(), index);
        return Reply.ACCEPTED;
    }

    private void take(ChoiceOption option, int index) {
        if (option.once()) host.markPicked(onceKey(index));
        host.chose(option.words());
        host.apply(option.consequences(), node.id() + "#" + index);
        jump(option.next());
    }

    /** Most have said so (D204), whatever this player could have picked. */
    void voted(int index) {
        if (state == State.AWAIT_CHOICE && !held)
            take(((DialogueNode.Choice) node).options().get(index), index);
    }

    boolean asks(String choice) {
        return state == State.AWAIT_CHOICE && !held && node.id().equals(choice);
    }

    private String words = "";
    /** What was said last. */
    String words() {
        return words;
    }

    /** One server tick: counts down waits and choice timeouts. */
    public void tick() {
        if (state == State.AWAIT_UNTIL) {
            if (held) arrived |= awaits.cameMeanwhile();
            else Optional.ofNullable(awaits.tick()).ifPresent(this::jump);
            return;
        }
        if (held) return;
        if (state == State.WAITING && --waitTicks <= 0) {
            if ((waitTicks = node instanceof DialogueNode.Mime ? host.mimes() : host.travels() || walks() ? 1 : 0) > 0) return;
            jump(((DialogueNode.Linear) node).next());
        } else if (state == State.AWAIT_CHOICE && timeoutLeft > 0 && --timeoutLeft == 0) {
            int silent = Offers.silent(offers);
            if (silent >= 0 && choose(token, silent) == Reply.ACCEPTED) return;
            Optional<String> next = ((DialogueNode.Choice) node).timeoutNext();
            if (next.isPresent()) jump(next.get());
        }
    }

    private boolean walks() { return node instanceof DialogueNode.Line && host.going(); }

    /** The player went away or listens to somebody else: nothing is said until {@link #goOn}. */
    public void hold() {
        if (held || state == State.DONE) return;
        held = true;
        host.suspend(++token);
    }

    /** Says again what they were at. */
    public void goOn() {
        if (!held) return;
        held = false;
        if (arrived) jump(((DialogueNode.Linear) node).next());
        else represent();
        arrived = false;
    }

    /** Something is said, asked or done right now, so it can be broken off. */
    boolean speaks() {
        return !held
                && (state == State.AWAIT_ADVANCE || state == State.AWAIT_CHOICE || state == State.WAITING);
    }

    DialogueHost host() {
        return host;
    }

    public boolean held() {
        return held;
    }

    /** The NPC this dialogue waited for has arrived. */
    public void resumeAfterLead() {
        resume(State.AWAIT_LEAD);
    }

    /** The scene this dialogue waited for has ended. */
    public void resumeAfterScene() {
        resume(State.AWAIT_SCENE);
    }

    private void resume(State from) {
        if (state != from) return;
        if (held) arrived = true;
        else jump(((DialogueNode.Linear) node).next());
    }

    /** Shows the current line or choice again with a new token (reconnect, reopened UI). */
    public void represent() {
        if (held) return;
        if (state == State.AWAIT_ADVANCE) {
            host.showLine(++token, (DialogueNode.Line) node);
        } else if (state == State.AWAIT_CHOICE) {
            offers = Offers.open((DialogueNode.Choice) node, host, this::onceKey);
            host.showChoice(++token, (DialogueNode.Choice) node, offers);
        }
    }

    /** Ends the dialogue without an ending. */
    public void stop() {
        if (state != State.DONE) finish(Optional.empty());
    }

    private void jump(String target) {
        state = State.RUNNING;
        node = nodes.get(target);
        if (node == null) {
            host.warnOnce("dialogue_missing_node", id + " has no node '" + target + "'");
            finish(Optional.empty());
            return;
        }
        run();
    }

    private void run() {
        int steps = 0;
        while (state == State.RUNNING) {
            if (++steps > MAX_STEPS) {
                host.warnOnce("instant_loop", id + " ran " + MAX_STEPS + " nodes without waiting; stopped");
                finish(Optional.empty());
                return;
            }
            String next = step(node);
            if (next != null) {
                node = nodes.get(next);
                if (node == null) {
                    host.warnOnce("dialogue_missing_node", id + " has no node '" + next + "'");
                    finish(Optional.empty());
                }
            }
        }
    }

    /** Executes one node; returns the next node id, or null when the node blocks or ends. */
    private String step(DialogueNode n) {
        switch (n) {
            case DialogueNode.Start s -> { return s.next(); }
            case DialogueNode.Line l -> {
                if (l.introduce()) l.speaker().ifPresent(host::reveal);
                state = State.AWAIT_ADVANCE;
                node = l.now(w -> Evaluator.test(w, host));
                words = ((DialogueNode.Line) node).text();
                if (host.left(l.speaker())) { // it is said when they are back
                    held = true;
                    host.suspend(++token);
                    return null;
                }
                host.showLine(++token, (DialogueNode.Line) node);
                return null;
            }
            case DialogueNode.Choice c -> { return present(c); }
            case DialogueNode.Branch b -> {
                return b.way(w -> Evaluator.test(w, host));
            }
            case DialogueNode.SetVar s -> {
                host.setVariable(s.var(), s.op(), Evaluator.eval(s.value(), host));
                return s.next();
            }
            case DialogueNode.Give g -> {
                host.give(g.item(), g.count(), g.take());
                return g.next();
            }
            case DialogueNode.Quest q -> {
                host.quest(q.quest(), q.action(), q.objective());
                return q.next();
            }
            case DialogueNode.Scene s -> {
                boolean started = host.playScene(s.scene());
                if (!s.await() || !started) return s.next();
                state = State.AWAIT_SCENE;
                host.suspend(++token);
                return null;
            }
            case DialogueNode.Wait w -> {
                state = State.WAITING;
                waitTicks = w.ticks();
                return null;
            }
            case DialogueNode.Until u -> {
                if (Evaluator.test(u.when(), host)) return u.next();
                state = State.AWAIT_UNTIL;
                awaits = new Awaits(u, host);
                host.suspend(++token);
                return null;
            }
            case DialogueNode.Mime m -> {
                host.mime(++token, m);
                waitTicks = host.mimes();
                if (waitTicks <= 0) return m.next();
                host.suspend(++token);
                state = State.WAITING;
                return null;
            }
            case DialogueNode.Animation a
            when a.await() -> {
                waitTicks = host.animate(a);
                if (waitTicks <= 0) return a.next();
                state = State.WAITING;
                return null;
            }
            case DialogueNode.Lead l -> {
                boolean started = host.lead(l);
                if (!l.await() || !started) return l.next();
                state = State.AWAIT_LEAD;
                host.suspend(++token);
                return null;
            }
            case DialogueNode.Reveal r -> { host.reveal(r.npc()); return r.next(); }
            case DialogueNode.Checkpoint c -> { host.checkpoint(c.name()); return c.next(); }
            case DialogueNode.End e -> {
                completed = true;
                finish(e.ending());
                return null;
            }
            case DialogueNode.Do d -> {
                if (d.await()) awaits = new Awaits(d, host);
                else host.apply(d.actions(), d.id());
                if (!d.await() && !host.travels()) return d.next();
                state = d.await() ? State.AWAIT_UNTIL : State.WAITING;
                host.suspend(++token);
                return null;
            }
            case DialogueNode.Linear l -> {
                host.cosmetic(l);
                return l.next();
            }
        }
    }

    private String present(DialogueNode.Choice c) {
        List<DialogueHost.Offer> list = Offers.open(c, host, this::onceKey);
        if (list.stream().noneMatch(DialogueHost.Offer::enabled)) {
            if (c.timeoutNext().isEmpty()) host.warnOnce("choice_dead_end", id + " node '" + c.id() + "' has no available option");
            if (c.timeoutNext().isEmpty()) finish(Optional.empty());
            return c.timeoutNext().orElse(null);
        }
        offers = list;
        state = State.AWAIT_CHOICE;
        timeoutLeft = c.time().orElse(-1);
        host.showChoice(++token, c, offers);
        return null;
    }

    private String onceKey(int index) {
        return id + "#" + node.id() + "#" + index;
    }

    private boolean completed;
    /** True when the dialogue reached an {@code end} node (not stopped or broken off). */
    public boolean completed() {
        return completed;
    }

    private void finish(Optional<ResourceLocation> ending) {
        state = State.DONE;
        host.close(++token, ending);
    }
}
