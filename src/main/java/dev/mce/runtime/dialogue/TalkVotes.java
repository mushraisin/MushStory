package dev.mce.runtime.dialogue;

import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Vote;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.VotePayload;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.vote.Ballot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Votes on a choice of a talk (D204). Whoever has the same talk is asked in it; the others who stand near see the
 * question over the hotbar and go on as they were.
 */
final class TalkVotes {
    private static final class Poll {
        final ResourceLocation talk;
        final DialogueNode.Choice node;
        final DialoguePayloads.Choice asked;
        final UUID first;
        final Ballot ballot;
        /** The question of each on the screen. */
        final Map<UUID, Integer> tokens = new HashMap<>();
        /** Those who have the talk and are at the choice. */
        final Map<UUID, DialogueRunner> askers = new HashMap<>();

        Poll(ResourceLocation talk, DialogueNode.Choice node, DialoguePayloads.Choice asked, UUID first, Vote rules) {
            this.talk = talk;
            this.node = node;
            this.asked = asked;
            this.first = first;
            this.ballot = new Ballot(rules, first, asked.timeoutTicks());
        }
    }

    private final DialogueService talks;
    private final List<Poll> polls = new ArrayList<>();
    /** Decided already, for those of the same talk who still come to the choice. */
    private final Map<UUID, Poll> late = new HashMap<>();
    /** Below every token of a talk and {@link DialoguePayloads#PASSING}. */
    private int guests = -1000;

    TalkVotes(DialogueService talks) {
        this.talks = talks;
    }

    int token(UUID who) {
        return polls.stream().map(p -> p.tokens.getOrDefault(who, 0)).filter(t -> t != 0).findFirst().orElse(0);
    }

    void clear() {
        polls.clear();
        late.clear();
    }

    /** A player has come to a choice. */
    void show(ServerPlayer p, ResourceLocation talk, DialogueNode.Choice c, DialoguePayloads.Choice shown) {
        MceNetwork.send(p, shown);
        ask(p, talk, c, shown);
    }

    private void ask(ServerPlayer p, ResourceLocation talk, DialogueNode.Choice c, DialoguePayloads.Choice shown) {
        DialogueRunner r = talks.session(p.getUUID()).orElse(null);
        if (c.vote().isEmpty() || r == null || late.containsKey(p.getUUID())) return;
        Poll poll = polls.stream()
                .filter(x -> x.talk.equals(talk) && x.node.id().equals(c.id()) && x.ballot.voters().contains(p.getUUID()))
                .findFirst()
                .orElse(null);
        if (poll == null) {
            poll = new Poll(talk, c, shown, p.getUUID(), c.vote().get());
            poll.ballot.here(near(poll, p));
            if (poll.ballot.voters().size() < 2) return;
            polls.add(poll);
        }
        poll.askers.put(p.getUUID(), r);
        poll.tokens.put(p.getUUID(), shown.token());
        invite(poll, r.words());
        tell(poll);
    }

    /** Everybody with a voice: near the one who was asked first and not in the middle of something else. */
    private Set<UUID> near(Poll poll, ServerPlayer first) {
        double reach = poll.node.vote().map(Vote::reach).orElse(0.0);
        Set<UUID> out = new LinkedHashSet<>();
        for (ServerPlayer q : first.serverLevel().players()) {
            boolean busy = talks.session(q.getUUID())
                    .filter(r -> !r.id().equals(poll.talk))
                    .isPresent();
            if (q != first && (q.isSpectator() || !q.isAlive() || busy || q.distanceTo(first) > reach)) continue;
            out.add(q.getUUID());
        }
        return out;
    }

    private void invite(Poll poll, String words) {
        DialoguePayloads.Choice c = poll.asked;
        for (UUID id : poll.ballot.voters()) {
            if (poll.tokens.containsKey(id) || talks.inDialogue(id)) continue;
            poll.tokens.put(id, --guests);
            var prompt = c.promptKey().or(() -> java.util.Optional.of(words).filter(w -> !w.isEmpty()));
            var shown = new DialoguePayloads.Choice(
                    guests, prompt, -1, false, true, c.options(), c.signs(), c.asks());
            talks.player(id).ifPresent(q -> MceNetwork.send(q, shown));
        }
    }

    private void tell(Poll poll) {
        poll.tokens.forEach((id, token) -> talks.player(id)
                .ifPresent(q -> MceNetwork.send(q, VotePayload.of(false, token, poll.ballot))));
    }

    /** {@code true} when the answer is a voice and does not decide alone. */
    boolean takes(ServerPlayer p, DialoguePayloads.Choose c) {
        for (Poll poll : polls) {
            if (!Integer.valueOf(c.token()).equals(poll.tokens.get(p.getUUID()))) continue;
            boolean open = poll.asked.options().stream().anyMatch(o -> o.index() == c.index() && o.enabled());
            if (open && poll.ballot.say(p.getUUID(), c.index())) tell(poll);
            return true;
        }
        return c.token() < DialoguePayloads.PASSING; // a question that is gone
    }

    /** The time of the choice itself stands still: somebody has a voice in it already. */
    boolean counts(DialogueRunner r) {
        return polls.stream().anyMatch(p -> p.askers.containsValue(r) && !p.ballot.voices().isEmpty());
    }

    void tick() {
        late.entrySet().removeIf(e -> {
            DialogueRunner r = talks.session(e.getKey()).orElse(null);
            if (r == null || !r.id().equals(e.getValue().talk)) return true;
            if (!r.asks(e.getValue().node.id())) return false;
            talks.voted(e.getKey(), r, e.getValue().ballot.won());
            return true;
        });
        for (Poll poll : new ArrayList<>(polls)) if (!goes(poll)) polls.remove(poll);
    }

    private boolean goes(Poll poll) {
        poll.askers.entrySet().removeIf(e -> {
            DialogueRunner r = e.getValue();
            boolean gone = talks.session(e.getKey()).orElse(null) != r || r.token() != poll.tokens.get(e.getKey());
            if (gone) poll.tokens.remove(e.getKey());
            return gone;
        });
        if (poll.askers.isEmpty()) {
            dismiss(poll);
            return false;
        }
        UUID middle = poll.askers.containsKey(poll.first) ? poll.first : poll.askers.keySet().iterator().next();
        ServerPlayer p = talks.player(middle).orElse(null);
        if (p == null) return true; // everything waits for them
        if (poll.ballot.won() < 0) here(poll, p);
        if (poll.ballot.voters().size() < 2 && poll.ballot.voices().isEmpty()) {
            tell(poll); // of one: an ordinary choice again
            return false;
        }
        if (poll.ballot.tick(ThreadLocalRandom.current())) tell(poll);
        if (!poll.ballot.over()) return true;
        settle(poll);
        return false;
    }

    private void here(Poll poll, ServerPlayer middle) {
        if (!poll.ballot.here(near(poll, middle))) return;
        Set<UUID> now = poll.ballot.voters();
        poll.tokens.entrySet().removeIf(e -> {
            if (now.contains(e.getKey())) return false;
            if (!talks.inDialogue(e.getKey())) close(e.getKey(), e.getValue());
            return true;
        });
        invite(poll, poll.askers.values().iterator().next().words());
        tell(poll);
    }

    /** Those who were only asked see it no more. */
    private void dismiss(Poll poll) {
        poll.tokens.forEach((id, token) -> {
            if (!poll.askers.containsKey(id) && !talks.inDialogue(id)) close(id, token);
        });
    }

    private void close(UUID id, int token) {
        talks.player(id).ifPresent(q -> MceNetwork.send(q, new DialoguePayloads.Close(token)));
    }

    /** It happens to everybody who was asked; the talk goes on for those who have it. */
    private void settle(Poll poll) {
        int won = poll.ballot.won();
        dismiss(poll);
        String where = poll.talk + "#" + poll.node.id() + "#" + won;
        for (UUID id : new HashSet<>(poll.ballot.voters())) {
            DialogueRunner r = poll.askers.get(id);
            if (r != null) talks.voted(id, r, won);
            else if (talks.inDialogue(id)) late.put(id, poll);
            else
                talks.player(id)
                        .ifPresent(q -> Actions.run(q, poll.node.options().get(won).consequences(), where));
        }
    }
}
