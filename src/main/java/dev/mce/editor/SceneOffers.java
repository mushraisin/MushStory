package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/** What the time scale of a scene offers to choose from: new tracks and keys, and whose body it is about. */
record SceneOffers(
        SuggestBox box,
        AddMenu menu,
        DocTree tree,
        EditorSession session,
        IntSupplier time,
        Consumer<int[]> made,
        Consumer<String> ask,
        Consumer<String> told) {
    /** New pieces for a track, or with {@code -1} everything a scene can have. {@code thing} asks what a new thing is. */
    void pieces(int track, String path, Runnable thing) {
        Consumer<Piece> then = p -> {
            boolean mine =
                    p.json().contains("\"target\":\"player\"") && !p.json().contains("camera");
            if (p == PropPieces.TRACK) thing.run();
            else if (p.name().equals("actor") && track < 0) somebody();
            else if (track < 0 && mine)
                body(who ->
                        add(track, new Piece(p.name(), p.label(), p.json().replace("\"player\"", "\"" + who + "\""))));
            else add(track, p);
        };
        if (track < 0) {
            menu.open(AddGroups.scene(), then);
            return;
        }
        List<Piece> pieces = Pieces.elements(tree, path);
        if (pieces.size() == 1) {
            then.accept(pieces.get(0));
            return;
        }
        List<Suggest.Option> names = pieces.stream().map(EditorText::option).toList();
        box.open(names, o -> then.accept(pieces.get(names.indexOf(o))));
    }

    /** One more character of the story comes into the scene and stands beside those who are there. */
    void somebody() {
        List<Suggest.Option> all = session.known.of("npc");
        if (all.isEmpty()) {
            told.accept(net.minecraft.client.resources.language.I18n.get("mce.editor.step.nobody"));
            return;
        }
        box.open(all, o -> {
            tree.history.remember(tree);
            int there = DialogueGraph.list(tree.doc, "actors").size();
            made.accept(SceneStart.actor(tree, o.value(), SceneKeys.vec(2.5, 0, there * 1.2), time.getAsInt()));
        });
    }

    /** One of the pieces a scene can have, by its name. */
    void named(String name) {
        AddGroups.scene().groups().values().stream()
                .flatMap(List::stream)
                .filter(p -> p.name().equals(name))
                .findFirst()
                .ifPresent(p -> add(-1, p));
    }

    /** Asks for a sound and puts it at the time mark. */
    void sounds() {
        session.known.sound(box, session.known.of("sound"), this::sound);
    }

    /** A sound pulled into the window plays at the time mark. */
    void sound(String id) {
        JsonObject key = new JsonObject(), track = new JsonObject();
        key.addProperty("sound", id);
        JsonArray keys = new JsonArray();
        keys.add(key);
        track.addProperty("type", "audio");
        track.add("keys", keys);
        tree.history.remember(tree);
        made.accept(whole(tree.doc, track, time.getAsInt()));
    }

    private void add(int track, Piece p) {
        tree.history.remember(tree);
        JsonObject piece = Pieces.make(p, tree, session.known, null).getAsJsonObject();
        int at = AddGroups.atEnd(p) ? Math.max(time.getAsInt(), SceneKeys.duration(tree.doc) - 4) : time.getAsInt();
        made.accept(track < 0 ? whole(tree.doc, piece, at) : key(tree.doc, track, piece, at));
        String field = AddGroups.asks(p);
        if (field != null) ask.accept(field);
    }

    private static int[] key(JsonObject scene, int track, JsonObject key, int time) {
        key.addProperty("t", time);
        // two shots at the same moment are one better shot
        boolean camera = SceneKeys.track(scene, track).get("type").getAsString().equals("camera");
        return camera ? SceneKeys.putCamera(scene, key) : SceneKeys.add(scene, track, key, time);
    }

    /** A track, or a key that finds its track: a scene has one for the camera, the words, the effects. */
    static int[] whole(JsonObject scene, JsonObject piece, int time) {
        JsonObject track = piece;
        if (piece.has("action")) {
            String action = piece.get("action").getAsString();
            track = new JsonObject();
            track.addProperty("type", ScenePieces.WORLDLY.contains(action) ? "world" : "event");
            JsonArray keys = new JsonArray();
            keys.add(piece);
            track.add("keys", keys);
        }
        int there = same(scene, track);
        return there < 0
                ? SceneKeys.add(scene, -1, track, time)
                : key(scene, there, track.getAsJsonArray("keys").get(0).getAsJsonObject(), time);
    }

    /** The track of the same kind about the same one, or -1. */
    private static int same(JsonObject scene, JsonObject track) {
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i);
            if (t.get("type").equals(track.get("type"))
                    && java.util.Objects.equals(t.get("target"), track.get("target"))) return i;
        }
        return -1;
    }

    /** The bodies of the scene, or right away the only one. */
    void body(Consumer<String> then) {
        List<Suggest.Option> roles = Suggest.bodies(tree);
        roles.replaceAll(o -> new Suggest.Option(o.value(), Script.who(tree, o.value())));
        if (roles.size() == 1) then.accept(roles.get(0).value());
        else box.open(roles, o -> then.accept(o.value()));
    }

    void ease(Consumer<String> then) {
        box.open(RigTools.eases(), o -> then.accept(o.value()));
    }
}
