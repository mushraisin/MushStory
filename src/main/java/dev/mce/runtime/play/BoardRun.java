package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Sleuth;
import dev.mce.data.model.Sleuth.Board.Link;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** A board of clues: which threads the player has made, and whether they are the right ones. */
final class BoardRun extends OwnRun<Sleuth.Board> {
    private final List<Link> made = new ArrayList<>();
    /** Opens on the screen with the next news. */
    private boolean open = true, solved;
    /** How many threads were right at the last look, or -1. */
    private int right = -1;

    /** The wall the author has built; null: not looked at yet, or it may have changed. */
    private String corner;

    private boolean asked;

    /** The threads shine for a while before the story goes on. */
    private int left = 50;

    BoardRun(Sleuth.Board what) {
        super(what);
    }

    @Override
    protected boolean again(Sleuth.Board now) {
        if (!now.equals(what)) return false;
        open = true;
        corner = null;
        told = null;
        return true;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (first || open) {
            if (corner == null) { // its land may have to be loaded first
                corner = "";
                asked = false;
                Corner.when(p, what.anchor(), () -> {
                    corner = Corner.board(p, what.anchor());
                    asked = true;
                });
            }
            if (!asked) return false;
            if (!corner.isEmpty()) o.addProperty("corner", corner);
        }
        o.addProperty("open", open);
        o.addProperty("solved", solved);
        o.addProperty("found", right);
        o.add("made", links());
        open = false;
        right = -1;
        return true;
    }

    private JsonArray links() {
        JsonArray out = new JsonArray();
        for (Link l : made) {
            JsonArray two = new JsonArray();
            two.add(l.a());
            two.add(l.b());
            out.add(two);
        }
        return out;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (solved) return;
        if (o.has("a")) {
            String a = o.get("a").getAsString(), b = o.get("b").getAsString();
            if (a.equals(b) || !has(p, a) || !has(p, b)) return;
            if (!made.removeIf(l -> l.is(a, b))) made.add(new Link(a, b));
        } else if (o.has("check")) {
            right = (int) made.stream().filter(this::right).count();
            solved = right == what.links().size() && made.size() == right;
        }
        told = null; // the board on the screen is drawn from the answer
    }

    private boolean right(Link l) {
        return what.links().stream().anyMatch(x -> x.is(l.a(), l.b()));
    }

    private boolean has(ServerPlayer p, String clue) {
        return what.clues().contains(clue)
                && MceServices.get().progress().own("clue").of(p.getUUID(), clue) != null;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        return !solved || --left > 0;
    }

    @Override
    protected List<Action> over() {
        return what.solved();
    }

    @Override
    protected void save(JsonObject o) {
        o.add("made", links());
    }

    @Override
    protected void load(JsonObject o) {
        open = false;
        for (JsonElement e : o.getAsJsonArray("made"))
            made.add(new Link(
                    e.getAsJsonArray().get(0).getAsString(),
                    e.getAsJsonArray().get(1).getAsString()));
    }
}
