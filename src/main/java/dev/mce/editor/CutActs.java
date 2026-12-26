package dev.mce.editor;

import net.minecraft.client.resources.language.I18n;

/** What takes the author from the scale of a scene to another way of working: poses, a role played, a new thing. */
final class CutActs {
    private final TimelineScreen s;

    CutActs(TimelineScreen s) {
        this.s = s;
    }

    /** Poses whom the picked key is about, or asks whom. */
    void pose() {
        var who = StageKeys.body(s.tree.doc, s.track);
        if (!s.view.picked.isEmpty() && !HereKeys.thing(s.tree.doc, s.adds.track(s.view.picked))) pose(s.view.picked);
        else if (who.isPresent()) pose(who.get());
        else s.offers.body(this::pose);
    }

    void pose(String who) {
        if (s.running) s.togglePlay();
        s.eye().free(false);
        s.picture.joints.open(who, s);
        s.again();
    }

    /** How the pose goes on to the next one. */
    void ease() {
        s.offers.ease(s.picture.joints::ease);
    }

    void posed() {
        s.picture.joints.close();
        s.again();
    }

    /** A new thing in the middle of the picture. */
    void thing() {
        ThingScreen.into(s, s.place, s.tree, s.time, s::made, s::tell);
    }

    /** The author plays a role; the scene goes on around them. */
    void record(String who) {
        if (s.scene == null) return;
        s.need(() -> {
            var shot = s.session.known.shot(s.scene, s.place.frame(), s.getMinecraft().level, s.time, false);
            s.session.recorder.take(s, s.tree, shot.worded(s.tree.text), who, () -> s.row(who));
        });
    }

    /** Something was put elsewhere in the picture: tells how, and offers the other way. */
    void placed(Placing p) {
        s.picks.only(p.key);
        s.picked();
        boolean film = s.view.picked.isEmpty();
        String who = film ? I18n.get("mce.editor.cut.row.camera") : Script.who(s.tree, s.view.picked);
        if (p.did == Placing.Did.CHANGED) return;
        String at = Card.number(p.time / 20.0);
        String how = p.did == Placing.Did.NEW ? "new" : film ? "moved.shot" : "moved";
        String or = p.did != Placing.Did.NEW ? "moved.other" : film ? "new.other.shot" : "new.other";
        s.told.say(
                I18n.get("mce.editor.cut.told." + how, who, at),
                p.other() ? I18n.get("mce.editor.cut.told." + or, at) : "",
                p.other() ? () -> other(p) : null);
    }

    private void other(Placing p) {
        if (!StepNotes.keys(s.tree.doc).contains(p.key)) return; // undone in the meantime
        s.history.remember(s.tree);
        s.picks.only(p.turn(s.tree.doc));
        s.edited();
    }
}
