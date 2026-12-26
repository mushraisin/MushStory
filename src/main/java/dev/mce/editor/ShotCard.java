package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/** What a shot is like, in the right column of a scene (D184): what the camera does, at whom it looks, how long. */
final class ShotCard {
    private static final int MOST = 400; // the longest shot the slider makes, in ticks

    private final TimelineScreen s;
    final Card card = new Card();
    /** All fields of the key are wanted under the card. */
    boolean more;

    private final Filming filming;

    ShotCard(TimelineScreen s, Filming filming) {
        this.s = s;
        this.filming = filming;
    }

    private static String t(String key, Object... with) {
        return I18n.get("mce.editor.cut.card." + key, with);
    }

    private JsonObject doc() {
        return s.tree.doc;
    }

    /** The shot as it is now, after what has been changed a moment ago. */
    private Shots.Shot now(int number) {
        return Shots.of(doc()).get(number - 1);
    }

    /** One change of the shot, with everything around it: undo, showing, picking. */
    private void change(int number, Consumer<Shots.Shot> how) {
        s.history.remember(s.tree);
        how.accept(now(number));
        s.picks.only(now(number).keys());
        s.changed();
    }

    void layout(int left, int top, Shots.Shot shot) {
        if (shot == null) {
            card.none();
            return;
        }
        int n = shot.number();
        Shots.Way way = Shots.way(shot);
        card.begin(left, top, t("shot", n), Icon.CAMERA);
        card.keep(s.keys::twice, s.keys::delete, () -> s.history.remember(s.tree));
        card.tile(Icon.HOLD, t("way.still"), way == Shots.Way.STILL, () -> still(n, way));
        card.tile(Icon.MOVE, t("way.go"), way == Shots.Way.GO, () -> go(n));
        card.tile(Icon.TURN, t("way.around"), way == Shots.Way.AROUND, () -> around(n, who(shot)));
        card.tile(Icon.LEAD, t("way.follow"), way == Shots.Way.FOLLOW, () -> follow(n, who(shot)));
        card.tile(Icon.EYE, t("way.eyes"), way == Shots.Way.EYES, () -> eyes(n, who(shot)));
        card.tile(Icon.RECORD, t("way.film"), false, () -> filming.start(n));
        ShotWalls.Wall wall = s.view.walls.of(shot);
        if (wall.bad()) {
            // one line only: the card has to stay above the time
            if (ShotWalls.moves(shot)) card.button(Icon.WARNING, t("wall.out"), () -> out(n));
            else card.line(t("wall"));
        }
        String who = ShotWords.who(s.tree, shot.first());
        String asks = way == Shots.Way.AROUND ? "whom.around" : way == Shots.Way.FOLLOW ? "whom.follow" : way == Shots.Way.EYES ? "whom.eyes" : "looks";
        card.choice(t(asks), who.isEmpty() ? t("looks.none") : who, () -> looks(n, way));
        int pass = Shots.passing(doc(), shot);
        if (pass >= 0) {
            card.choice(t("begins"), t(pass == 0 ? "begins.cut" : "begins.pass"), () -> change(n, x -> Shots.passing(doc(), x, pass == 0 ? Shots.PASSING : 0)));
            if (pass > 0)
                card.slider(t("passing"), Card.number(pass / 20.0), pass / 60.0, p -> pull(n, x -> Shots.passing(doc(), x, Math.max(2, (int) Math.round(p * 60)))));
        }
        int long_ = shot.till() - shot.from();
        card.slider(t("long"), Card.number(long_ / 20.0), Math.sqrt(long_ / (double) MOST), p -> pull(n, x -> length(x, p * p * MOST)));
        double fov = shot.first().has("fov") ? shot.first().get("fov").getAsDouble() : 70;
        card.slider(t("fov"), Card.number(Math.round(fov)), (fov - 20) / 90, p -> pull(n, x -> all(x, "fov", Math.round(20 + p * 90))));
        double sway = shot.first().has("sway") ? shot.first().get("sway").getAsDouble() : 0;
        card.slider(t("sway"), Card.number(sway), sway / 3, p -> pull(n, x -> all(x, "sway", Math.round(p * 30) / 10.0)));
        if (s.eye().free()) card.button(Icon.CAMERA, t("from_here"), () -> change(n, x -> Shots.free(doc(), x, s.eye().seen())));
        card.button(more ? Icon.OPEN : Icon.CLOSED, t("more"), () -> more = !more);
        card.end();
    }

    private void out(int n) {
        s.history.remember(s.tree);
        boolean done = s.view.walls.out(now(n));
        s.picks.only(now(n).keys());
        s.changed();
        s.told.say(t(done ? "wall.done" : "wall.none"));
    }

    /** While a slider is pulled: undo is remembered once by the card. */
    private void pull(int number, Consumer<Shots.Shot> how) {
        how.accept(now(number));
        s.picks.only(now(number).keys());
        s.changed();
    }

    private static void all(Shots.Shot shot, String field, double v) {
        for (JsonObject k : shot.keys()) {
            if (v == 0) k.remove(field);
            else k.add(field, new JsonPrimitive(v));
        }
    }

    private void length(Shots.Shot shot, double ticks) {
        List<Shots.Shot> all = Shots.of(doc());
        int till = shot.from() + Math.max(5, (int) (Math.round(ticks / 5) * 5));
        if (shot.number() < all.size()) Shots.border(doc(), shot, all.get(shot.number()), till);
        else SceneKeys.duration(doc(), till);
    }

    /** Whom the camera is about: whom it looks at already, or who is nearest to the middle of the picture. */
    private String who(Shots.Shot shot) {
        JsonObject k = shot.first();
        String now = k.has("target") && k.get("target").isJsonPrimitive() ? k.get("target").getAsString() : "";
        ShotKeys.View v = s.eye().seen();
        double p = Math.toRadians(v.pitch()), y = Math.toRadians(v.yaw()), least = Double.MAX_VALUE;
        String best = "player";
        for (Suggest.Option o : Suggest.bodies(s.tree)) {
            if (now.equals(StepBody.target(o.value()))) return o.value();
            if (o.value().equals("player") && !plays()) continue;
            V3 m = middle(o.value());
            double dx = m.x() - v.pos().x(), dy = m.y() - v.pos().y(), dz = m.z() - v.pos().z();
            double far = Math.max(0.1, Math.sqrt(dx * dx + dy * dy + dz * dz));
            double ahead = (dx * Math.cos(p) * Math.cos(y) - dy * Math.sin(p) + dz * Math.cos(p) * Math.sin(y)) / far;
            double off = Math.acos(Math.clamp(ahead, -1, 1)) + far * 0.03;
            if (off >= least) continue;
            least = off;
            best = o.value();
        }
        return best;
    }

    /** The player does something in this scene. */
    private boolean plays() {
        for (var t : SceneKeys.tracks(doc())) if (SceneClip.target(t.getAsJsonObject()).equals("player")) return true;
        return false;
    }

    private void eyes(int n, String who) {
        change(n, x -> Shots.eyes(doc(), x, StepBody.target(who)));
        s.told.say(I18n.get("mce.editor.cut.told.of_eyes", Script.who(s.tree, who)));
    }

    private V3 middle(String who) {
        V3 p = new StepBody(doc()).at(who, s.time).pos();
        return new V3(p.x(), p.y() + 1.4, p.z());
    }

    /** The view at the beginning of a shot, also of one through somebody's eyes. */
    private ShotKeys.View view(Shots.Shot shot) {
        ShotKeys.View v = s.eye().film(shot.from());
        return v == null ? s.eye().seen() : v;
    }

    private void still(int n, Shots.Way was) {
        change(n, x -> {
            if (was == Shots.Way.STILL) return;
            if (was == Shots.Way.GO) Shots.still(doc(), x);
            else Shots.free(doc(), x, view(x));
        });
        s.seek(now(n).from());
    }

    /** The end is shown at once, to be put where it should be. */
    private void go(int n) {
        change(n, x -> {
            ShotKeys.View v = view(x);
            if (Shots.way(x) != Shots.Way.STILL) Shots.free(doc(), x, v);
            Shots.go(doc(), now(n), v);
        });
        s.seek(Shots.time(now(n).last()));
        s.told.say(I18n.get("mce.editor.cut.told.go"));
    }

    private void around(int n, String who) {
        change(n, x -> {
            V3 m = middle(who);
            ShotKeys.View v = near(view(x), who);
            RoundWay way = RoundWay.best(s.place.frame(), v, m, 120);
            Shots.around(doc(), x, way.from(), StepBody.target(who), m, way.turn());
        });
        s.told.say(I18n.get("mce.editor.cut.told.around", Script.who(s.tree, who)), I18n.get("mce.editor.cut.told.other_way"), () -> change(n, x -> {
            JsonObject a = x.first(), b = x.last();
            double by = angle(a, who) > angle(b, who) == Math.abs(angle(a, who) - angle(b, who)) < Math.PI ? 120 : -120;
            Shots.around(doc(), x, view(x), StepBody.target(who), middle(who), by);
        }));
    }

    private double angle(JsonObject key, String who) {
        V3 p = Eye.vec(key, "pos", V3.ZERO), m = middle(who);
        return Math.atan2(p.z() - m.z(), p.x() - m.x());
    }

    /** Someone far away or right in the camera is come to a good distance first. */
    private ShotKeys.View near(ShotKeys.View v, String who) {
        V3 m = middle(who);
        double x = v.pos().x() - m.x(), y = v.pos().y() - m.y(), z = v.pos().z() - m.z();
        double far = Math.sqrt(x * x + y * y + z * z), to = Math.clamp(far, 2.2, 8);
        if (far < 0.1) return new ShotKeys.View(new V3(m.x() + 3, m.y() + 0.4, m.z()), v.pitch(), v.yaw(), 0, v.fov());
        double k = to / far;
        return new ShotKeys.View(
                new V3(m.x() + x * k, m.y() + y * k, m.z() + z * k), v.pitch(), v.yaw(), v.roll(), v.fov());
    }

    private void follow(int n, String who) {
        V3 p = new StepBody(doc()).at(who, s.time).pos();
        change(n, x -> Shots.follow(doc(), x, near(view(x), who), StepBody.target(who), p));
        s.told.say(I18n.get("mce.editor.cut.told.follow", Script.who(s.tree, who)));
    }

    private void looks(int n, Shots.Way way) {
        List<Suggest.Option> all = new ArrayList<>(Suggest.bodies(s.tree));
        all.replaceAll(o -> new Suggest.Option(o.value(), Script.who(s.tree, o.value())));
        boolean free = way == Shots.Way.STILL || way == Shots.Way.GO;
        if (free) all.add(new Suggest.Option("", t("looks.none")));
        s.box.open(all, o -> {
            switch (way) {
                case AROUND -> around(n, o.value());
                case FOLLOW -> follow(n, o.value());
                case EYES -> eyes(n, o.value());
                default -> change(n, x -> aim(x, o.value()));
            }
        });
    }

    private void aim(Shots.Shot shot, String who) {
        for (JsonObject k : shot.keys()) {
            ShotKeys.View v = s.eye().film(Shots.time(k));
            if (v == null) v = s.eye().seen();
            boolean follows = ShotKeys.follows(k);
            for (String old : new String[] {"rot", "target", "perspective"}) k.remove(old);
            if (who.isEmpty() || !k.has("pos") || follows) {
                k.remove("follow");
                k.remove("offset");
                Shots.place(k, v);
            }
            if (who.isEmpty()) continue;
            k.remove("rot");
            k.addProperty("target", StepBody.target(who));
        }
    }
}
