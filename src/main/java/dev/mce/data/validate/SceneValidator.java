package dev.mce.data.validate;

import dev.mce.data.model.CameraShot;
import dev.mce.data.model.Control;
import dev.mce.data.model.Easing;
import dev.mce.data.model.Lean;
import dev.mce.data.model.Prop;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.Target;
import dev.mce.data.model.Track;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Timeline checks: actor bindings, key timing and ordering, targets and references. */
final class SceneValidator {
    private final Checks c;
    private final IssueSink.FileScope f;
    private final ResourceLocation id;
    private final SceneDef s;
    private final Set<String> actors = new HashSet<>();
    private final Set<String> props = new HashSet<>();
    private final Set<String> lamps = new HashSet<>();
    private final Set<String> curves;

    SceneValidator(Checks c, IssueSink.FileScope f, ResourceLocation id, SceneDef s, Set<String> curves) {
        this.c = c;
        this.f = f;
        this.id = id;
        this.s = s;
        this.curves = curves;
    }

    /** What a scene that goes on by itself can show. */
    private void always() {
        boolean live = s.mode() == dev.mce.data.model.Enums.SceneMode.LIVE;
        if (live && s.always()) f.error("mode", "invalid_value", "a live scene happens once, \"always\" goes on for ever");
        if (live && s.anchor().isEmpty()) f.warn("anchor", "ignored", "without a place it happens where the player stands");
        for (int i = 0; i < s.tracks().size() && live; i++) {
            Track t = s.tracks().get(i);
            if (t.type() == Track.Type.CAMERA)
                f.warn("tracks[" + i + "]", "ignored", "players keep their own eyes in a live scene");
            if (t.target().filter("player"::equals).isPresent())
                f.warn("tracks[" + i + "]", "ignored", "players move by themselves in a live scene");
        }
        if (!s.always()) {
            if (live) s.when().ifPresent(w -> c.condition(f, "when", w));
            else if (s.when().isPresent()) f.error("when", "invalid_value", "\"when\" is for a scene with \"always\"");
            return;
        }
        if (s.anchor().isEmpty()) f.error("anchor", "invalid_value", "a scene with \"always\" needs a place");
        s.when().ifPresent(w -> c.condition(f, "when", w));
        for (int i = 0; i < s.tracks().size(); i++)
            switch (s.tracks().get(i).type()) {
                case PROP, AUDIO, EVENT, SKY, PLANET -> {}
                default ->
                    f.warn("tracks[" + i + "]", "ignored", "only things, effects and sounds are shown with \"always\"");
            }
    }

    void run() {
        always();
        for (int i = 0; i < s.actors().size(); i++) {
            SceneDef.ActorBinding a = s.actors().get(i);
            if (!actors.add(a.id()))
                f.error("actors[" + i + "].id", "duplicate_id", "actor '" + a.id() + "' is declared twice");
            c.ref(f, "actors[" + i + "].npc", "npc", c.reg.npcs(), a.npc());
        }
        for (int i = 0; i < s.props().size(); i++)
            prop("props[" + i + "]", s.props().get(i));
        s.next().ifPresent(n -> c.ref(f, "next", "scene", c.reg.scenes(), n));
        if (s.next().filter(id::equals).isPresent()) f.error("next", "invalid_value", "a scene cannot queue itself");
        int cameraTracks = 0;
        for (int ti = 0; ti < s.tracks().size(); ti++) {
            Track t = s.tracks().get(ti);
            String tp = "tracks[" + ti + "]";
            if (t.type() == Track.Type.CAMERA) cameraTracks++;
            boolean thing = t.type() == Track.Type.PROP;
            if (t.type() != Track.Type.PLANET) t.target() // the name of a land is only its own
                    .ifPresent(
                            a -> { // "player" is the viewer, who can be moved and animated too
                                if (!thing) who(tp + ".target", a);
                                else if (!props.contains(a))
                                    f.error(tp + ".target", "dangling_ref", "scene has no prop '" + a + "'");
                            });
            int last = -1;
            for (int ki = 0; ki < t.keys().size(); ki++) {
                TrackKey k = t.keys().get(ki);
                String kp = tp + ".keys[" + ki + "]";
                if (k.t() > s.duration())
                    f.error(
                            kp + ".t",
                            "invalid_value",
                            "key at " + k.t() + " is after the scene end (" + s.duration() + ")");
                if (k.t() < last) f.error(kp + ".t", "invalid_value", "keys must be sorted by t");
                last = k.t();
                key(kp, k);
                if (k instanceof TrackKey.Anim a) anim(kp, t.target().orElse(""), a);
                boolean lights = k instanceof TrackKey.Prop x
                        && (x.power().isPresent() || x.color().isPresent());
                if (lights && !lamps.contains(t.target().orElse("")))
                    f.error(kp, "invalid_value", "\"power\" and \"color\" are for a prop with \"light\"");
            }
        }
        if (cameraTracks > 1) f.error("tracks", "invalid_value", "a scene has at most one camera track");
    }

    private void anim(String p, String who, TrackKey.Anim a) {
        if (who.equals("player") && a.part() == dev.mce.data.model.AnimDef.Part.FACE && !c.faces(id.getNamespace()))
            f.warn(p, "player_face", "the face of the player does not move: \"face\" in the rules of the story is missing");
        if (who.equals("player")) AnimChecks.player(c, f, p + ".anim", a.anim());
        for (SceneDef.ActorBinding b : s.actors()) {
            if (b.id().equals(who)) AnimChecks.npc(c, f, p + ".anim", b.npc(), a.anim());
        }
    }

    private void key(String p, TrackKey k) {
        String ns = id.getNamespace();
        switch (k) {
            case TrackKey.Camera cam -> shot(p, cam.shot());
            case TrackKey.Actor a -> {
                ease(p + ".ease", a.ease());
                a.lookAt().ifPresent(t -> target(p + ".lookAt", t));
                a.gait().ifPresent(g -> AnimChecks.player(c, f, p + ".gait", g));
                a.with().ifPresent(w -> {
                    anyone(p + ".with", w);
                    boolean placed = s.tracks().stream()
                            .anyMatch(t -> (t.type() == Track.Type.ACTOR || t.type() == Track.Type.PROP)
                                    && t.target().filter(w::equals).isPresent());
                    if (!placed) f.error(p + ".with", "invalid_value", "'" + w + "' has no track to go along with");
                });
            }
            case TrackKey.Prop pk -> {
                ease(p + ".ease", pk.ease());
                pk.on().ifPresent(o -> anyone(p + ".on", o));
                if (pk.on().isPresent() && pk.block().isPresent())
                    f.error(p + ".block", "invalid_value", "tied to either \"on\" or \"block\", not both");
                if (pk.at().isPresent()
                        && pk.on().filter(o -> !props.contains(o)).isEmpty())
                    f.error(p + ".at", "invalid_value", "\"at\" is a spot of a body: say whose in \"on\"");
            }
            case TrackKey.Subtitle sub -> {
                c.key(f, ns, p + ".text", sub.text());
                sub.speaker().ifPresent(sp -> c.ref(f, p + ".speaker", "npc", c.reg.npcs(), sp));
            }
            case TrackKey.Text x -> c.key(f, ns, p + ".text", x.text());
            case TrackKey.Particle pa -> {
                if (!c.known.particle(pa.particle()))
                    f.error(p + ".particle", "dangling_ref", "unknown particle " + pa.particle());
            }
            case TrackKey.Effect e -> {
                c.effect(f, p + ".effect", e.effect());
                e.on().ifPresent(o -> anyone(p + ".on", o));
                if (e.at().isPresent() && e.on().filter(o -> !props.contains(o)).isEmpty())
                    f.error(p + ".at", "invalid_value", "\"at\" is a spot of a body: say whose in \"on\"");
            }
            case TrackKey.Hold h -> {
                who(p + ".actor", h.actor());
                if (!c.known.item(h.item())) f.error(p + ".item", "dangling_ref", "unknown item " + h.item());
            }
            case TrackKey.Touch t -> {
                who(p + ".actor", t.actor());
                t.to().ifPresent(o -> anyone(p + ".to", o));
                if (t.to().isPresent() == t.pos().isPresent())
                    f.error(p, "invalid_value", "touch needs either \"to\" (a character) or \"pos\" (a place)");
                if (t.to().filter(t.actor()::equals).isPresent())
                    f.error(p + ".to", "invalid_value", "a character cannot touch itself");
            }
            case TrackKey.SetVar sv -> c.write(f, p, sv.var(), sv.op(), sv.value());
            case TrackKey.Do d -> c.actions(f, p + ".do", d.actions());
            case TrackKey.Dialogue dl -> c.ref(f, p + ".dialogue", "dialogue", c.reg.dialogues(), dl.dialogue());
            case TrackKey.Control ct -> control(p, ct);
            case TrackKey.Jump j -> {
                checkpoint(p + ".to", j.to());
                j.when().ifPresent(e -> c.condition(f, p + ".when", e));
            }
            case TrackKey.Blur b -> b.on().ifPresent(t -> target(p + ".on", t));
            case TrackKey.Fade fade -> {
                if (fade.in() + fade.hold() + fade.out() == 0)
                    f.warn(p, "invalid_value", "fade with zero length does nothing");
            }
            default -> {}
        }
    }

    private void control(String p, TrackKey.Control ct) {
        if (ct.inputs().isEmpty()) f.error(p + ".keys", "invalid_value", "a control needs at least one key");
        if (ct.cursor() && ct.mode() != Control.Mode.CHOOSE)
            f.error(p + ".cursor", "invalid_value", "a cursor is for mode \"choose\"");
        if (ct.inputs().size() > 4)
            f.error(p + ".keys", "invalid_value", "four keys at most, more cannot be read in time");
        if (ct.mode() != Control.Mode.CHOOSE && ct.ticks() == 0)
            f.error(p + ".ticks", "invalid_value", "say how long the piece is that the player moves");
        if (ct.t() + ct.ticks() > s.duration())
            f.error(p + ".ticks", "invalid_value", "the piece ends after the scene (" + s.duration() + ")");
        if (!ct.miss().nothing() && ct.time() == 0)
            f.warn(p + ".else", "invalid_value", "never happens without a time limit (\"time\")");
        boolean overlaps = s.tracks().stream()
                .flatMap(t -> t.keys().stream())
                .anyMatch(k -> k instanceof TrackKey.Control o
                        && o != ct
                        && o.t() >= ct.t()
                        && o.t() <= ct.t() + (ct.mode() == Control.Mode.CHOOSE ? 0 : ct.ticks() - 1));
        if (overlaps) f.error(p, "invalid_value", "another control starts before this one is over");
        ct.text().ifPresent(t -> c.key(f, id.getNamespace(), p + ".text", t));
        outcome(p + ".then", ct.then());
        outcome(p + ".else", ct.miss());
        java.util.Set<Control.Key> seen = new java.util.HashSet<>();
        for (int i = 0; i < ct.inputs().size(); i++) {
            Control.Input in = ct.inputs().get(i);
            String ip = p + ".keys[" + i + "]";
            if (!seen.add(in.key())) f.error(ip + ".key", "invalid_value", "the same key twice");
            in.text().ifPresent(t -> c.key(f, id.getNamespace(), ip + ".text", t));
            in.require().ifPresent(e -> c.condition(f, ip + ".require", e));
            outcome(ip + ".then", in.then());
            in.spot().ifPresent(t -> target(ip + ".spot", t));
            for (int k = 0; k < in.hover().size(); k++)
                lean(ip + ".hover[" + k + "]", in.hover().get(k));
            if (!ct.cursor() && (in.spot().isPresent() || !in.hover().isEmpty()))
                f.warn(ip, "invalid_value", "\"spot\" and \"hover\" need \"cursor\": true");
        }
    }

    private void outcome(String p, Control.Outcome o) {
        o.go().ifPresent(g -> checkpoint(p + ".go", g));
        o.scene().ifPresent(n -> c.ref(f, p + ".scene", "scene", c.reg.scenes(), n));
        if (o.go().isPresent() && o.scene().isPresent())
            f.error(p, "invalid_value", "either \"go\" or \"scene\", not both");
        c.actions(f, p + ".do", o.actions());
    }

    private void checkpoint(String p, String name) {
        boolean found = s.tracks().stream()
                .flatMap(t -> t.keys().stream())
                .anyMatch(k -> k instanceof TrackKey.Checkpoint cp && cp.name().equals(name));
        if (!found) f.error(p, "dangling_ref", "scene has no checkpoint '" + name + "'");
    }

    private void shot(String p, CameraShot shot) {
        if (shot.target().isEmpty() && (shot.pos().isEmpty() || shot.rot().isEmpty())) {
            f.error(p, "invalid_value", "camera key needs pos and rot, or a target");
        }
        shot.target().ifPresent(t -> target(p + ".target", t));
        ease(p + ".ease", shot.ease());
    }

    private void prop(String p, Prop x) {
        if (x.id().equals("player") || actors.contains(x.id()) || !props.add(x.id()))
            f.error(p + ".id", "duplicate_id", "'" + x.id() + "' is taken already");
        if (x.looks() != 1 && (x.looks() != 0 || x.light().isEmpty()))
            f.error(p, "invalid_value", "say what it is with one of: item, block, entity, blocks, or give it light");
        if (x.light().isPresent()) lamps.add(x.id());
        x.item()
                .filter(i -> !c.known.item(i))
                .ifPresent(i -> f.error(p + ".item", "dangling_ref", "unknown item " + i));
        x.data().ifPresent(d -> {
            if (x.blocks().isPresent())
                f.error(p + ".data", "invalid_value", "a piece of the world has its own data already");
            if (d.length() > Prop.MOST_DATA)
                f.error(p + ".data", "invalid_value", Prop.MOST_DATA + " letters at most, this is " + d.length());
            try {
                net.minecraft.nbt.TagParser.parseTag(d);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                f.error(p + ".data", "invalid_value", e.getMessage());
            }
        });
        x.blocks().ifPresent(b -> {
            V3 a = b.from(), z = b.to();
            double n = (Math.abs(a.x() - z.x()) + 1) * b.height() * (Math.abs(a.z() - z.z()) + 1);
            if (n > Prop.MOST_BLOCKS)
                f.error(p + ".blocks", "invalid_value", Prop.MOST_BLOCKS + " blocks at most, this is " + Math.round(n));
        });
    }

    private void lean(String p, Lean l) {
        if (props.contains(l.who())) {
            if (l.move().isEmpty() && l.rot().isEmpty())
                f.error(p, "invalid_value", "a prop needs \"move\" or \"rot\" here");
            return;
        }
        who(p + ".who", l.who());
        l.to().ifPresent(t -> anyone(p + ".to", t));
        if (l.to().isPresent() && l.pos().isPresent())
            f.error(p, "invalid_value", "either \"to\" or \"pos\", not both");
        if (l.anim().isEmpty() && !l.reaches())
            f.error(p, "invalid_value", "a character needs \"anim\", \"to\" or \"pos\" here");
        l.anim().ifPresent(a -> {
            if (l.who().equals("player")) AnimChecks.player(c, f, p + ".anim", a);
            for (SceneDef.ActorBinding b : s.actors())
                if (b.id().equals(l.who())) AnimChecks.npc(c, f, p + ".anim", b.npc(), a);
        });
    }

    /** A character or a thing. */
    private void anyone(String p, String name) {
        if (!props.contains(name)) who(p, name);
    }

    private void who(String p, String name) {
        if (!name.equals("player") && !actors.contains(name))
            f.error(p, "dangling_ref", "scene has no actor '" + name + "'");
    }

    private void target(String p, Target t) {
        if (t instanceof Target.Actor a && !actors.contains(a.name()) && !props.contains(a.name())) {
            f.error(p, "dangling_ref", "scene has no actor '" + a.name() + "'");
        }
    }

    private void ease(String p, Easing e) {
        if (e.kind() == Easing.Kind.CUSTOM && !curves.contains(e.curve())) {
            f.error(p, "dangling_ref", "no curve '" + e.curve() + "' in the project's curves");
        }
    }
}
