package dev.mce.data.model;

import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What an investigation is made of (D85): clues, a board with threads, an inquiry, a camera, traces of the past. */
public sealed interface Sleuth extends Own {
    /** Something the player has found out; stays with them. */
    record Clue(boolean on, String id, String text, Optional<ResourceLocation> item) implements Sleuth {
        public String type() {
            return "clue";
        }

        @Override
        public String name() {
            return id;
        }

        @Override
        public void look(Seen s) {
            if (on) s.text("text", text);
            item.ifPresent(i -> s.item("item", i));
        }
    }

    /**
     * A board where clues are joined with threads.
     *
     * @param anchor before a wall the author has built (D172)
     * @param clues ids of clues; one not found yet is an empty card
     */
    record Board(
            boolean on,
            String title,
            List<String> clues,
            List<Link> links,
            Places.BoardLook look,
            Optional<String> anchor,
            List<Action> solved)
            implements Sleuth {
        public record Link(String a, String b) {
            public boolean is(String x, String y) {
                return a.equals(x) && b.equals(y) || a.equals(y) && b.equals(x);
            }
        }

        public String type() {
            return "board";
        }

        @Override
        public void look(Seen s) {
            if (!on) return;
            s.text("title", title);
            s.actions("solved", solved);
            for (int i = 0; i < links.size(); i++)
                if (!clues.contains(links.get(i).a) || !clues.contains(links.get(i).b))
                    s.error("links[" + i + "]", "board_link", "a thread joins two clues of the board");
        }
    }

    /**
     * Somebody is asked and may lie; the face tells.
     *
     * @param patience how many mistakes they bear
     */
    record Inquiry(
            ResourceLocation npc,
            Optional<String> intro,
            List<Claim> claims,
            int patience,
            List<Action> won,
            List<Action> lost)
            implements Sleuth {
        /**
         * @param proof the clue that shows it is a lie; without it seeing through is enough
         * @param truth what they say when caught
         */
        public record Claim(String text, boolean lie, Optional<String> proof, Optional<String> truth) {}

        public String type() {
            return "inquiry";
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
            intro.ifPresent(t -> s.text("intro", t));
            for (int i = 0; i < claims.size(); i++) {
                String at = "claims[" + i + "].";
                s.text(at + "text", claims.get(i).text);
                claims.get(i).truth.ifPresent(t -> s.text(at + "truth", t));
            }
            if (claims.stream().noneMatch(Claim::lie))
                s.error("claims", "inquiry_true", "at least one of the claims must be a lie");
            s.actions("won", won);
            s.actions("lost", lost);
        }
    }

    /** A camera in the hands; pictures of what matters become clues. */
    record Photo(boolean on, List<Subject> subjects) implements Sleuth {
        /** What matters: a character or a place. {@code id} is the clue it becomes. */
        public record Subject(
                String id,
                String text,
                Optional<ResourceLocation> npc,
                Optional<V3> pos,
                Optional<String> anchor,
                double far,
                List<Action> actions) {}

        public String type() {
            return "photo";
        }

        @Override
        public void look(Seen s) {
            for (int i = 0; i < subjects.size(); i++) {
                String at = "subjects[" + i + "].";
                Subject x = subjects.get(i);
                s.text(at + "text", x.text);
                x.npc.ifPresent(n -> s.npc(at + "npc", n));
                s.actions(at + "do", x.actions);
                if (x.npc.isEmpty() && x.pos.isEmpty())
                    s.error("subjects[" + i + "]", "photo_what", "'npc' or 'pos' is needed");
            }
        }
    }

    /**
     * The player can concentrate (D89): the tracks of everybody and living beings are seen while the store lasts.
     *
     * @param seconds how long it lasts; 0 for ever
     * @param refill how long it fills again
     * @param beings hearts are seen, also behind walls
     * @param slow the world goes slower meanwhile, when the player is alone in it
     * @param look the picture meanwhile
     */
    record Focus(boolean on, double seconds, double refill, boolean beings, boolean slow, Enums.Look look)
            implements Sleuth {
        public String type() {
            return "focus";
        }

        /** Without it there would be that of the world again. */
        @Override
        public boolean stays() {
            return true;
        }
    }

    /** The player can see what has been here: footprints and marks. */
    record Vision(boolean on, List<Trace> traces) implements Sleuth {
        /**
         * @param path footprints along it; a single point is a mark
         * @param actions run once when the player comes to its end while seeing it
         */
        public record Trace(
                List<V3> path,
                Optional<String> anchor,
                Optional<String> text,
                Optional<Integer> color,
                List<Action> actions) {}

        public String type() {
            return "vision";
        }

        @Override
        public void look(Seen s) {
            for (int i = 0; i < traces.size(); i++) {
                String at = "traces[" + i + "].";
                traces.get(i).text.ifPresent(t -> s.text(at + "text", t));
                s.actions(at + "do", traces.get(i).actions);
            }
        }
    }
}
