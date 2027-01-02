package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.NpcLookEvent;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Hero;
import dev.mce.data.model.NpcDef;
import java.io.IOException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.neoforged.neoforge.common.NeoForge;

/** Another look for somebody in the middle of a story (D268): a ready skin, one put together here, or a file. */
final class Clothing {
    private Clothing() {}

    /** What somebody looks like now, to begin with. @param who a character, or {@link Hero#ME} */
    static JsonObject now(String who) {
        JsonObject model = new JsonObject();
        model.addProperty("kind", "player");
        NpcLookEvent e = NeoForge.EVENT_BUS.post(new NpcLookEvent(who));
        if (e.look() == null) return model;
        if (!e.skin().isEmpty()) model.addProperty("skin", e.skin());
        if (e.look().slim()) model.addProperty("slim", true);
        if (e.look().figure() != Figure.USUAL) model.addProperty("bust", e.look().figure().id);
        if (Math.abs(e.look().grown() - 1) > 0.01)
            model.addProperty("height", Math.round(e.look().grown() * NpcDef.TALL * 100) / 100.0);
        return model;
    }

    /** Asks for the look; {@code then} gets the whole of it. */
    static void ask(EditorSession session, String ns, String who, JsonObject model, Consumer<JsonObject> then) {
        JsonObject made = model.deepCopy();
        pick(session, ns, who, made, (id, slim) -> {
            wear(made, id, slim);
            then.accept(made);
        });
    }

    static void wear(JsonObject model, String id, boolean slim) {
        model.addProperty("skin", id);
        if (slim) model.addProperty("slim", true);
        else model.remove("slim");
        OurSkins.suit(model, id);
    }

    /** Asks for the skin only. */
    static void pick(EditorSession session, String ns, String who, JsonObject model, BiConsumer<String, Boolean> then) {
        SkinsScreen.ask(new SkinsScreen.Ask(
                model,
                Suggest.text(model, "skin"),
                session.known.of("skin"),
                then,
                () -> file(session, ns, then),
                with -> dress(session, ns, who, with, then)));
    }

    private static void dress(
            EditorSession session, String ns, String who, JsonObject with, BiConsumer<String, Boolean> then) {
        String skin = Suggest.text(with, "skin");
        Figure figure = Figure.named(Suggest.text(with, "bust"));
        OurSkins.Who of = OurSkins.ALL.get(skin);
        String name = who.substring(who.indexOf(':') + 1).replaceAll("[^a-z0-9_]", "_") + "_look";
        WardrobeScreen.ask(new WardrobeScreen.Ask(
                skin,
                of != null ? of.she() : figure != Figure.USUAL,
                figure,
                name.substring(0, Math.min(30, name.length())),
                session.known.of("skin"),
                pick -> send(session, ns, pick, then)));
    }

    private static void file(EditorSession session, String ns, BiConsumer<String, Boolean> then) {
        SkinPick.ask(
                files -> {
                    try {
                        send(session, ns, SkinPick.read(files.get(0)), then);
                    } catch (IOException e) {
                        session.tell("! " + net.minecraft.client.resources.language.I18n.get(e.getMessage()));
                    }
                },
                () -> {});
    }

    private static void send(EditorSession session, String ns, SkinPick pick, BiConsumer<String, Boolean> then) {
        session.skin(ns, pick, answer -> {
            if (answer.has("skin")) then.accept(answer.get("skin").getAsString(), pick.slim());
            session.request("list", "", ""); // it is there for everybody now
            session.tell(EditorText.result(answer));
        });
    }
}
