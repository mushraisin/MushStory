package dev.mce.runtime.scene;

import dev.mce.data.model.Control;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.net.VotePayload;
import dev.mce.runtime.vote.Ballot;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerPlayer;

/** Votes on a choice of a scene (D204): everybody who watches has a voice. */
final class SceneVotes {
    private final BiConsumer<SceneInstance, VotePayload> tell;

    SceneVotes(BiConsumer<SceneInstance, VotePayload> tell) {
        this.tell = tell;
    }

    /** The vote of a question: which control it belongs to. */
    record Open(int control, Ballot ballot) {}

    /** Before the clock goes on; {@code watching} are those who can answer. */
    void tick(SceneInstance s, List<ServerPlayer> watching) {
        TrackKey.Control c = s.clock.waits().filter(w -> w.vote().isPresent() && w.mode() == Control.Mode.CHOOSE).orElse(null);
        if (c == null) {
            s.vote = null;
            return;
        }
        int control = s.clock.active().getAsInt();
        if (s.vote == null || s.vote.control != control) {
            if (watching.size() < 2) return;
            // it has to be decided and seen before the time of the question itself is over
            int limit = c.time() > 0 ? Math.max(1, s.clock.left() - Ballot.SHOWN - 2) : -1;
            s.vote = new Open(control, new Ballot(c.vote().get(), watching.getFirst().getUUID(), limit));
        }
        Ballot b = s.vote.ballot;
        boolean news = b.here(watching.stream().map(ServerPlayer::getUUID).collect(Collectors.toSet()));
        if (b.voters().size() < 2 && b.voices().isEmpty()) {
            tell(s);
            s.vote = null;
            return;
        }
        if (b.tick(ThreadLocalRandom.current()) || news) tell(s);
        if (b.over() || b.won() >= 0 && s.clock.left() == 1) s.clock.input(control, b.won(), true);
    }

    /** {@code true} when the key is a voice and does not decide alone. */
    boolean takes(SceneInstance s, UUID who, ScenePayloads.Press p) {
        if (s.vote == null || s.vote.control != p.control()) return false;
        if (p.down() && p.key() >= 0 && p.key() < s.clock.waits().map(c -> c.inputs().size()).orElse(0))
            if (s.vote.ballot.say(who, p.key())) tell(s);
        return true;
    }

    private void tell(SceneInstance s) {
        tell.accept(s, VotePayload.of(true, s.id, s.vote.ballot));
    }
}
