package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.AnimsEvent;
import dev.mce.client.NpcLookEvent;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.Mannequin;
import dev.mce.client.npc.GeoDoll;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Hero;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.anim.PlayList;
import dev.mce.runtime.anim.Speech;
import java.util.Objects;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;

/** A character of the story in a picture of the editor, doing what a field of a form says (D93). */
final class WhoDoll {
    private static final ResourceLocation BREATHE = ResourceLocation.parse("mce:breathe");

    final FigureView figure = new FigureView();
    private final ClientAnims anims = NeoForge.EVENT_BUS.post(new AnimsEvent()).anims();
    private String who = "", anim;
    private LivingEntity body;
    private final PlayList plays = new PlayList();

    /** Between the end of something and the next time. */
    private static final int PAUSE = 14;

    private Enums.Mood mood = Enums.Mood.NEUTRAL;

    /** The look on the face. */
    void mood(Enums.Mood mood) {
        this.mood = mood;
    }

    private static double ticks() {
        return Util.getMillis() % 10_000_000 / 50.0;
    }

    /** @param id a character, or "me" for the player */
    void of(String id) {
        if (who.equals(id)) return;
        who = id;
        body = null;
    }

    /** What they do now, null for only standing there. */
    void play(String id) {
        if (body != null && Objects.equals(id, anim)) return;
        anim = id;
        AnimDef d = def();
        plays.start(new Play(d, ticks(), true, 1));
        if (!(body instanceof GeoDoll beast)) return;
        beast.show(id != null && d == PlayList.NOTHING ? id.substring(id.indexOf(':') + 1) : null);
    }

    private AnimDef def() {
        return def(anim);
    }

    AnimDef def(String anim) {
        ResourceLocation id = anim == null ? null : ResourceLocation.tryParse(anim);
        return id == null ? PlayList.NOTHING : anims.def(id);
    }

    /** One movement in a view of its own, again and again. {@code first}: a 3D model can show only this one. */
    void show(GuiGraphics g, FigureView in, String id, boolean first) {
        NpcLookEvent look = NeoForge.EVENT_BUS.post(new NpcLookEvent(who));
        make(look);
        if (in != figure) in.init(body);
        if (body instanceof GeoDoll) {
            if (first) play(id);
            dress(look, in);
            in.render(g, new BodyPose());
            return;
        }
        dress(look, in);
        in.render(g, pose(id));
    }

    /** What one movement looks like right now, again and again. */
    BodyPose pose(String id) {
        BodyPose pose = new BodyPose();
        AnimDef rest = anims.def(BREATHE), d = def(id);
        double now = ticks();
        pose.add(rest, Play.inside(rest, 0).time(now), 1);
        if (d.loop() && d.into() > 0) { // the way in, a while in the pose, the way out
            double stay = Math.max(d.round(), 100), all = d.into() + stay + d.into() / 1.3 + PAUSE, at = now % all;
            PlayList list = new PlayList();
            list.start(new Play(d, 0));
            if (at > d.into() + stay) list.start(new Play(PlayList.NOTHING, d.into() + stay));
            list.pose(pose, at);
            return pose;
        }
        double t = d.loop() ? now % d.length() : now % (d.length() + PAUSE);
        double in0 = d.loop() ? 1 : Math.min(1, t / Math.max(1, d.blend()));
        double out = d.loop() || d.hold() ? 1 : Math.clamp((d.length() - t) / Math.max(1, d.blend()), 0, 1);
        pose.add(d, Math.min(t, d.length()), (float) Play.smooth(Math.min(in0, out)));
        return pose;
    }

    private void dress(NpcLookEvent look, FigureView in) {
        if (worn != null && body instanceof SkinDoll doll) {
            doll.wear(worn);
            in.fit(0.6f, Math.max(1.9f, doll.tall()));
            return;
        }
        if (body instanceof GeoDoll beast) {
            beast.wear(look.body().geo(), look.body().idle());
            in.fit(look.body().wide(), look.body().tall());
        } else in.fit(0.6f, 1.9f);
        if (body instanceof SkinDoll doll && look.look() != null) {
            doll.wear(look.look().skin(), look.look().slim(), look.look().face());
            doll.form(look.look().figure(), look.look().grown());
            in.fit(0.6f, Math.max(1.9f, doll.tall()));
        }
    }

    private JsonObject worn;

    /** Other clothes than theirs, null for their own. */
    void wears(JsonObject model) {
        if (java.util.Objects.equals(worn, model)) return;
        worn = model;
        body = null;
    }

    private void make(NpcLookEvent look) {
        Minecraft mc = Minecraft.getInstance();
        boolean right = body != null
                && body.level() == mc.level
                && (worn != null || look.model() == body instanceof GeoDoll)
                && !(worn == null && body instanceof Mannequin m && !m.of(mc.player));
        if (right) return;
        body = worn != null
                ? new SkinDoll(mc.player)
                : look.model()
                ? new GeoDoll(mc.level)
                : who.equals(Hero.ME) ? new Mannequin(mc.player) : new SkinDoll(mc.player);
        figure.init(body);
        String again = anim;
        anim = null;
        play(again);
    }

    void render(GuiGraphics g) {
        NpcLookEvent look = NeoForge.EVENT_BUS.post(new NpcLookEvent(who));
        make(look);
        BodyPose pose = new BodyPose();
        AnimDef rest = anims.def(BREATHE);
        pose.add(rest, new Play(rest, 0, true, 1).time(ticks()), 1);
        plays.pose(pose, ticks());
        if (mood != Enums.Mood.NEUTRAL) Speech.apply(pose, "", mood, ticks(), Speech.PACE, 1);
        dress(look, figure);
        figure.render(g, pose);
    }
}
