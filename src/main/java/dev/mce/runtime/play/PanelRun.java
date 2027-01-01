package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.expr.EvalContext;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.PanelDef;
import dev.mce.data.model.Paneled;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** A panel of an author on the screen of one player (D236): the server says what is seen and does what a click does. */
public final class PanelRun extends OwnRun<Paneled.Panel> {
    private static final int EVERY = 4;

    private PanelDef sent;
    private JsonObject last;
    private boolean over;

    PanelRun(Paneled.Panel what) {
        super(what);
    }

    static Optional<PanelDef> def(ResourceLocation id) {
        return Optional.ofNullable(MceServices.get().stories().current().panels().get(id));
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        Optional<PanelDef> d = def(what.panel());
        o.addProperty("name", what.name());
        if (d.isEmpty() || !what.on()) return true;
        sent = d.get();
        last = news(p, sent);
        o.add("def", PanelDef.CODEC.encodeStart(JsonOps.INSTANCE, sent).getOrThrow());
        o.add("news", last);
        return true;
    }

    /** What is seen of it, and the numbers the client does not know itself. */
    private static JsonObject news(ServerPlayer p, PanelDef d) {
        EvalContext now = MceServices.get().npcs().context(p);
        JsonObject o = new JsonObject(), of = new JsonObject();
        JsonArray gone = new JsonArray();
        o.addProperty("shown", d.require().isEmpty() || Evaluator.test(d.require().get(), now));
        for (int i = 0; i < d.parts().size(); i++) {
            PanelDef.Part part = d.parts().get(i);
            if (part.require().isPresent() && !Evaluator.test(part.require().get(), now)) gone.add(i);
            String source = part.of().orElse("");
            if (source.isEmpty() || of.has(source)) continue;
            if (part.variable()) value(of, source, now.variable(ResourceLocation.parse(source)));
            else if (source.equals("hour")) of.addProperty(source, Math.floor(now.hour() * 60) / 60);
            else if (PanelDef.TOLD.contains(source)) of.addProperty(source, now.level(source, ""));
        }
        o.add("gone", gone);
        o.add("of", of);
        return o;
    }

    private static void value(JsonObject of, String source, Value v) {
        switch (v) {
            case null -> {}
            case Value.Bool b -> of.addProperty(source, b.value() ? 1 : 0);
            case Value.Str s -> of.addProperty(source, s.value());
            default -> of.addProperty(source, v.asDouble());
        }
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        Optional<PanelDef> d = def(what.panel());
        if (d.isEmpty() || over) return false;
        if (!what.on()) return d.get().always(); // remembered only when it would come back by itself
        if (told == null || p.tickCount % EVERY != 0) return true;
        if (d.get() != sent) { // the author has changed it
            told = null;
            return true;
        }
        JsonObject now = news(p, sent);
        if (now.equals(last)) return true;
        last = now;
        JsonObject o = new JsonObject();
        o.addProperty("name", what.name());
        o.add("news", now);
        MceNetwork.send(p, new PlayPayloads.Told(what.type(), true, o.toString()));
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        Optional<PanelDef> d = def(what.panel());
        if (d.isEmpty() || !what.on() || !d.get().window()) return;
        if (!o.has("click")) {
            over = true;
            return;
        }
        int click = o.get("click").getAsInt();
        if (click < 0 || click >= d.get().parts().size()) return;
        PanelDef.Part part = d.get().parts().get(click);
        EvalContext now = MceServices.get().npcs().context(p);
        if (part.actions().isEmpty()
                || part.require().isPresent() && !Evaluator.test(part.require().get(), now)
                || d.get().require().isPresent() && !Evaluator.test(d.get().require().get(), now)) return;
        Actions.run(p, part.actions(), "panel " + what.panel());
    }

    @Override
    protected void gone() {
        over = def(what.panel()).map(PanelDef::window).orElse(true); // a window is gone with the game
    }
}
