package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.client.SceneTrialEvent;
import dev.mce.runtime.net.EditorPayloads;
import dev.mce.runtime.net.ScenePayloads;
import java.util.List;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client side of the editor connection: sends requests and saves (split into parts), and hands
 * each server answer to whichever screen is listening.
 */
final class EditorSession {
    private Consumer<JsonObject> onList = j -> {};
    private Consumer<JsonObject> onDoc = j -> {};
    private Consumer<JsonObject> onResult = j -> {};
    /** The answer to "map", while the map of the story is open. */
    Consumer<JsonObject> onMap = j -> {};
    /** The answer to "land", while the places of a map are moved on it. */
    Consumer<JsonObject> onLand = j -> {};
    /** The answer to "build", while a saved place is looked at. */
    Consumer<JsonObject> onBuild = j -> {};
    /** The answer to "state", while the state of the story is looked at. */
    Consumer<JsonObject> onState = j -> {};
    /** The answer to "packs", while the files of stories are looked at. */
    Consumer<JsonObject> onPacks = j -> {};

    private int token;
    private Consumer<String> onSound = id -> {};
    /** The screen the editor key returns to after a look around, and the world it belongs to. */
    net.minecraft.client.gui.screens.Screen resume;
    /** The scene the author has stopped in the game: it opens at that moment. */
    dev.mce.client.SceneNowEvent now;

    net.minecraft.world.level.Level resumeLevel;
    /** The story the author worked on last; "New" continues it. */
    String story;
    /** Kind and id of what was open last, the newest first. */
    final java.util.List<String[]> recent = new java.util.ArrayList<>();
    /** Ids for suggestions, refreshed with every list from the server. */
    final EditorKnown known = new EditorKnown(this);

    final StoryNames names = new StoryNames();
    final Leave leave = new Leave();
    final Erase erase = new Erase(this);
    final Side side = new Side(this);
    final Lessons lessons = new Lessons(side);
    final WayWalk way = new WayWalk();
    final PointOut point = new PointOut();
    final WhoPick who = new WhoPick();
    final PlaceBox box = new PlaceBox(this);
    /** The world picture of the open quest, event or character. */
    StudioStage studio;
    /** Where something is, seen and chosen in the world. */
    SpotPick spot;

    final Recorder recorder = new Recorder();
    final FrameTake frames = new FrameTake();
    /** One action looked at in the game. */
    Trial trial;

    /** The key copied last on a time scale, or null. */
    CutEdit.Clip clip;
    /** The character animations are seen on, or null for the player. */
    String figure;
    /** Copied keys of bones, for any animation or scene. */
    com.google.gson.JsonArray bones;

    /** Where places of the world are on the screen, to pull things in the picture. */
    final dev.mce.client.ui.Projection screen = new dev.mce.client.ui.Projection();

    /** A window that opens again in the other world, and the one it was in. */
    private net.minecraft.client.gui.screens.Screen again;
    private net.minecraft.world.level.Level left;

    /** To the place with this name, wherever it is (D214). @param back opens again there, or null */
    /** A scene just put into another world: whoever opens it wants to be there. */
    String fresh = "";

    void travel(String place, net.minecraft.client.gui.screens.Screen back) {
        again = back;
        left = Minecraft.getInstance().level;
        request("stage", place.isEmpty() ? "back" : "go", place);
        if (back == null) Minecraft.getInstance().setScreen(null);
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (again == null || mc.level == left || mc.level == null || mc.screen != null) return;
        var to = again;
        again = null;
        left = null;
        mc.setScreen(to);
    }

    /** To the world; the editor key comes back to the window, with all that is not saved in it and behind it. */
    void toWorld(net.minecraft.client.gui.screens.Screen back) {
        Minecraft mc = Minecraft.getInstance();
        resume = back;
        resumeLevel = mc.level;
        mc.setScreen(null);
    }

    /** Lets the author walk or fly to the next shot. */
    /** How the author wants to see the world beside a talk (D185). */
    TalkStage.Size stage = TalkStage.Size.SIDE;

    /** How tall the author made the scale of a scene, or 0: by itself. */
    int tall;

    void lookAround(net.minecraft.client.gui.screens.Screen back) {
        Minecraft mc = Minecraft.getInstance();
        toWorld(back);
        mc.player.displayClientMessage(
                net.minecraft.network.chat.Component.translatable("mce.editor.time.come_back"), true);
    }

    void remember(String kind, String id) {
        recent.removeIf(r -> r[0].equals(kind) && r[1].equals(id));
        recent.add(0, new String[] {kind, id});
        if (recent.size() > 12) recent.remove(12);
        story = id.substring(0, id.indexOf(':'));
    }

    void listen(Consumer<JsonObject> list, Consumer<JsonObject> doc, Consumer<JsonObject> result) {
        this.onList = list;
        this.onDoc = doc;
        this.onResult = result;
    }

    /** Answers to what was saved without the author asking for it. */
    private final java.util.ArrayDeque<Consumer<JsonObject>> aside = new java.util.ArrayDeque<>();
    /** This character comes into the group that is opened next, null without one. */
    String joins;
    /** A talk was tried: those who came for it go when the editor is opened again. */
    boolean tried;

    void request(String action, String kind, String id) {
        if (Minecraft.getInstance().getConnection() == null) return;
        if (action.equals("play") && kind.equals("scene"))
            NeoForge.EVENT_BUS.post(new SceneTrialEvent(id.replaceAll("#.*", "")));
        PacketDistributor.sendToServer(new EditorPayloads.Request(action, kind, id));
    }

    void save(String kind, String id, JsonObject doc, JsonObject text) {
        String ns = id.substring(0, id.indexOf(':'));
        somebody(ns, kind, doc);
        names.put(ns, Minecraft.getInstance().getLanguageManager().getSelected(), text);
        put(kind, id, doc, text);
    }

    /** All documents of something ready at once, so that the story is read anew only one time. */
    void saveAll(List<DocTree> all, String locale) {
        JsonObject body = new JsonObject(), text = new JsonObject();
        JsonArray more = new JsonArray();
        for (DocTree t : all) {
            JsonObject words = t.textPayload(locale), o = body.has("id") ? new JsonObject() : body;
            names.put(t.ns, Minecraft.getInstance().getLanguageManager().getSelected(), words);
            o.addProperty("kind", t.kind);
            o.addProperty("id", t.id);
            o.add("doc", t.doc);
            if (o != body) more.add(o);
            words.entrySet().forEach(e -> {
                if (!text.has(e.getKey())) text.add(e.getKey(), new JsonObject());
                e.getValue().getAsJsonObject().entrySet().forEach(w -> text.getAsJsonObject(e.getKey()).add(w.getKey(), w.getValue()));
            });
        }
        body.add("more", more);
        body.add("text", text);
        send(body);
    }

    /** Saves something that is not in front of the author now; only {@code then} gets the answer. */
    void aside(DocTree tree, JsonObject words, Consumer<JsonObject> then) {
        save(tree.kind, tree.id, tree.doc, words); // it may save somebody else before
        aside.add(then);
    }

    /** A story without characters gets its first one as soon as a document needs one. */
    private void somebody(String ns, String kind, JsonObject doc) {
        String who = ns + ":my_npc";
        if (kind.equals("npc") || known.has("npc", who) || !doc.toString().contains('"' + who + '"')) return;
        DocTree npc = Templates.fresh("npc", who);
        add(npc, npc.name());
    }

    /** Saves a document made by the way; the one that is open hears nothing of it. */
    void add(DocTree made, String name) {
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        JsonObject text = made.textPayload(language);
        names.put(made.ns, language, text);
        known.add(made.kind, made.id, name);
        aside.add(r -> {});
        put(made.kind, made.id, made.doc, text);
        request("list", "", "");
    }

    /** One that was made so has been changed since. */
    void again(DocTree made) {
        aside.add(r -> {});
        put(made.kind, made.id, made.doc, made.textPayload(Minecraft.getInstance().getLanguageManager().getSelected()));
    }

    private void put(String kind, String id, JsonObject doc, JsonObject text) {
        JsonObject body = new JsonObject();
        body.addProperty("kind", kind);
        body.addProperty("id", id);
        body.add("doc", doc);
        body.add("text", text);
        send(body);
    }

    /** Puts a picture for particles into a story; the answer names it. */
    void picture(String story, String name, byte[] png) {
        picture(story, name, png, false);
    }

    /** @param comic it is one of a comic, which may be larger */
    void picture(String story, String name, byte[] png, boolean comic) {
        JsonObject body = new JsonObject();
        body.addProperty(comic ? "comic" : "effect", true);
        body.addProperty("story", story);
        body.addProperty("name", name);
        body.addProperty("png", java.util.Base64.getEncoder().encodeToString(png));
        send(body);
    }

    /** Puts a sound into the story; {@code then} gets its id. */
    void sound(SoundPick pick, Consumer<String> then) {
        JsonObject body = new JsonObject();
        body.addProperty("story", story);
        body.addProperty("name", pick.name());
        body.addProperty("sound", java.util.Base64.getEncoder().encodeToString(pick.file()));
        onSound = then;
        send(body);
    }

    /** Says something in the window that is open. */
    void tell(String message) {
        JsonObject o = new JsonObject();
        o.addProperty("told", message);
        onResult.accept(o);
    }

    /** Puts a skin into a story; the answer names it. */
    void skin(String story, SkinPick pick) {
        JsonObject body = new JsonObject();
        body.addProperty("story", story);
        body.addProperty("name", pick.name());
        body.addProperty("png", java.util.Base64.getEncoder().encodeToString(pick.png()));
        send(body);
    }

    /** The same; only {@code then} gets the answer. */
    void skin(String story, SkinPick pick, Consumer<JsonObject> then) {
        aside.add(then);
        skin(story, pick);
    }

    /** Puts a 3D model into a story, in place of {@code over} if it has the same name. */
    void model(String story, ModelPick pick, String over) {
        JsonObject body = new JsonObject();
        body.addProperty("story", story);
        body.addProperty("name", pick.name());
        body.addProperty("over", over);
        body.add("geo", pick.geo());
        body.add("moves", pick.moves());
        body.addProperty("picture", java.util.Base64.getEncoder().encodeToString(pick.png()));
        send(body);
    }

    void send(JsonObject body) {
        byte[] data = ScenePayloads.gzip(body.toString());
        int parts = (data.length + EditorPayloads.PART - 1) / EditorPayloads.PART;
        token++;
        for (int i = 0; i < parts; i++) {
            byte[] chunk = Arrays.copyOfRange(
                    data, i * EditorPayloads.PART, Math.min(data.length, (i + 1) * EditorPayloads.PART));
            PacketDistributor.sendToServer(new EditorPayloads.SavePart(token, i, parts, chunk));
        }
    }

    void onReply(EditorPayloads.Reply reply) {
        JsonObject body =
                JsonParser.parseString(ScenePayloads.gunzip(reply.body())).getAsJsonObject();
        switch (reply.what()) {
            case "list" -> {
                names.update(body);
                DocWords.fill(body);
                known.update(body);
                Called.update(body);
                onList.accept(body);
            }
            case "doc" -> onDoc.accept(body);
            case "map" -> {
                names.update(body);
                DocWords.fill(body);
                onMap.accept(body);
            }
            case "land" -> onLand.accept(body);
            case "state" -> onState.accept(body);
            case "build" -> onBuild.accept(body);
            case "packs" -> onPacks.accept(body);
            case "gate" -> Minecraft.getInstance().setScreen(new GateScreen(this, body));
            case "light" -> Minecraft.getInstance().setScreen(new LightScreen(this, body));
            case "uses" -> erase.uses(body);
            case "result" -> {
                if (!aside.isEmpty()) {
                    aside.poll().accept(body);
                    return;
                }
                if (erase.result(body)) return;
                if (body.has("message") && body.get("message").getAsString().startsWith("mce.editor.saved:"))
                    request("list", "", ""); // the list at the side shows new names
                if (trial != null && trial.answer(body)) return;
                if (body.has("sound")) {
                    request("list", "", "");
                    onSound.accept(body.get("sound").getAsString());
                    tell(EditorText.message(body.get("message").getAsString()));
                } else onResult.accept(body);
            }
            default -> {}
        }
    }
}
