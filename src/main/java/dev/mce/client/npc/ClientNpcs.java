package dev.mce.client.npc;

import dev.mce.client.NpcLookEvent;
import dev.mce.client.SightEvent;
import dev.mce.client.TryLookEvent;
import dev.mce.client.anim.FaceLook;
import dev.mce.client.anim.Speakers;
import dev.mce.client.config.ClientConfig;
import dev.mce.client.config.NpcSpeech;
import dev.mce.client.dialogue.Faces;
import dev.mce.client.light.StoryLights;
import dev.mce.client.story.StoryKit;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Handing;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.Manner;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.Dressed;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

/**
 * Client view of NPCs: the per-player table (names after introductions, D10), active speech
 * bubbles and the "talk" prompt under the crosshair.
 */
public final class ClientNpcs {
    private static final ResourceLocation DEFAULT_SLIM =
            ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");

    /** A bubble over an NPC until {@code until} (client game time). */
    record Bubble(String textKey, long start, long until) {}

    private final StoryLocale locale;
    private final Faces faces;
    private final ClientConfig config;
    private final BooleanSupplier inScene;
    private final Speakers speakers;
    /** Those a scene draws itself, somewhere else. */
    Predicate<NpcEntity> hidden = npc -> false;

    /** Whose name stands on the bar of a fight already, or -1. */
    public int fighting = -1;

    private Map<String, NpcPayloads.Entry> table = Map.of();
    private final Map<Integer, Bubble> bubbles = new HashMap<>();
    final NoticeMarks marks;
    private final TalkMarks talks;
    /** The light characters give. */
    private final StoryLights lights;

    /** Those who stand like statues now. */
    public final Statues statues = new Statues();

    /** The 3D models of the characters. */
    public final Geos geos = new Geos();

    public void onNotice(NpcPayloads.Notice p) {
        marks.on(p);
    }

    private void unseen(RenderLevelStageEvent e) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        for (Entity one : Minecraft.getInstance().level.entitiesForRendering())
            if (one instanceof NpcEntity npc && !hidden.test(npc))
                shine(
                        npc,
                        npc.getPosition(partial)
                                .add(0, npc.getBbHeight() / 2, 0)
                                .subtract(eye)
                                .toVector3f(),
                        partial);
    }

    /** Its light; a cone goes where it looks, from before the chest. */
    void shine(NpcEntity npc, Vector3f middle, float partial) {
        entry(npc).flatMap(NpcPayloads.Entry::light).ifPresent(l -> {
            Vector3f way = npc.getViewVector(partial).toVector3f();
            if (l.cone().isPresent())
                middle.add(new Vector3f(way).mul(npc.getBbWidth() * 0.7f)).add(0, npc.getBbHeight() * 0.2f, 0);
            lights.add(npc.getId(), middle, way, l);
        });
    }

    /** The effect that is always around this character. */
    public Optional<String> aura(NpcEntity npc) {
        return hidden.test(npc) ? Optional.empty() : entry(npc).flatMap(NpcPayloads.Entry::aura);
    }

    /** How the face of a character may move: their story and this player's settings both decide. */
    public FaceLook face(NpcEntity npc) {
        if (statues.is(npc)) return new FaceLook(false, false, false, FaceDef.Marks.NONE, FaceDef.USUAL.colors());
        return config.faces().and(entry(npc).map(NpcPayloads.Entry::face).orElse(FaceDef.USUAL));
    }

    public ClientNpcs(
            StoryLocale locale,
            Faces faces,
            ClientConfig config,
            BooleanSupplier inScene,
            Speakers speakers,
            Projection screen,
            StoryLights lights) {
        this.lights = lights;
        lights.unseen(this::unseen);
        marks = new NoticeMarks(screen);
        talks = new TalkMarks(screen, this);
        this.speakers = speakers;
        this.inScene = inScene;
        this.config = config;
        this.locale = locale;
        this.faces = faces;
    }

    /** What somebody wears only in a preview. */
    private Map<String, NpcPayloads.Entry> tried = Map.of();

    public void onTried(TryLookEvent e) {
        Map<String, NpcPayloads.Entry> all = new HashMap<>();
        e.all().forEach((who, m) -> all.put(who, Dressed.as(Optional.ofNullable(table.get(who)), who, m)));
        tried = all;
    }

    private NpcPayloads.Entry told(String id) {
        NpcPayloads.Entry e = tried.get(id);
        return e != null ? e : table.get(id);
    }

    public void onTable(NpcPayloads.Table p) {
        Map<String, NpcPayloads.Entry> m = new HashMap<>();
        p.entries().forEach(e -> m.put(e.id(), e));
        table = Map.copyOf(m);
    }

    public void onBark(NpcPayloads.Bark p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (p.textKey().isEmpty()) { // it breaks off
            bubbles.remove(p.entityId());
            return;
        }
        if (config.npcSpeech() == NpcSpeech.OFF) return;
        Optional<NpcPayloads.Entry> e =
                mc.level.getEntity(p.entityId()) instanceof NpcEntity npc ? entry(npc) : Optional.empty();
        speakers.bark(p.entityId(), text(p.textKey()), p.ticks());
        boolean overhead = e.map(NpcPayloads.Entry::bubbles).orElse(true);
        if (config.npcSpeech() == NpcSpeech.HOTBAR || !overhead) {
            Component line = Component.literal(text(p.textKey()));
            if (e.isPresent()) {
                int color = e.get().color();
                line = Component.empty()
                        .append(Component.literal(text(e.get().nameKey()) + ": ")
                                .withStyle(s -> s.withColor(color)))
                        .append(line);
            }
            mc.gui.setOverlayMessage(line, false);
            return;
        }
        long now = mc.level.getGameTime();
        bubbles.put(p.entityId(), new Bubble(p.textKey(), now, now + p.ticks()));
    }

    public void reset() {
        table = Map.of();
        bubbles.clear();
        marks.clear();
        talks.clear();
        geos.clear();
        statues.clear();
    }

    public void tick() {
        marks.tick();
        Minecraft mc = Minecraft.getInstance();
        talks.tick(inScene.getAsBoolean() || mc.screen != null);
        if (mc.level == null) {
            bubbles.clear();
            return;
        }
        long now = mc.level.getGameTime();
        bubbles.values().removeIf(b -> b.until() < now);
    }

    Optional<NpcPayloads.Entry> entry(NpcEntity npc) {
        if (npc instanceof GeoDoll doll) return Optional.of(doll.entry());
        if (npc.likeness().isPresent()) return Optional.ofNullable(table.get(NpcPayloads.OWN + npc.likeness().get()));
        return npc.npcId().map(ResourceLocation::toString).map(this::told);
    }

    /** How this character stands and goes when nothing else happens. */
    public Manner manner(NpcEntity npc) {
        return entry(npc).map(NpcPayloads.Entry::manner).orElse(Manner.USUAL);
    }

    /** How a character of the story looks, whether they are in the world or not; null without a player's body. */
    public NpcLookEvent.Look look(String id) {
        NpcPayloads.Entry e = told(id);
        if (e == null || e.geo().isPresent()) return null;
        var skin = faces.texture(e.skin().orElse("default"));
        return new NpcLookEvent.Look(text(e.nameKey()), skin, e.slim(), e.face(), figure(e), e.grown(), e.held());
    }

    /** Answers how a character looks and what they are called. */
    public void onAsked(NpcLookEvent e) {
        NpcPayloads.Entry one = told(e.npc());
        if (one != null)
            e.answer(
                    text(one.nameKey()),
                    one.geo()
                            .map(g -> new NpcLookEvent.Body(
                                    g,
                                    one.manner().idle().map(ResourceLocation::toString),
                                    geos.size(g.model()).width() * g.scale(),
                                    geos.size(g.model()).height() * g.scale()))
                            .orElse(null));
        e.answer(look(e.npc()));
        if (one != null) one.skin().ifPresent(e::wears);
    }

    String text(String key) {
        return locale.text(key);
    }

    /** So much place over the head the name and the bubble take. */
    float above(NpcEntity npc) {
        int plate = entry(npc).map(NpcPayloads.Entry::nameplate).orElse(2);
        return (showNames() && plate < 2 ? 0.3f : 0) + (bubble(npc).isPresent() ? 0.3f : 0);
    }

    boolean showNames() {
        return config.npcNames() && !inScene.getAsBoolean();
    }

    Optional<Bubble> bubble(NpcEntity npc) {
        if (config.npcSpeech() != NpcSpeech.OVERHEAD) return Optional.empty();
        return Optional.ofNullable(bubbles.get(npc.getId()));
    }

    /** The skin of a character near by, or null for one with a body of their own. */
    public ResourceLocation skinOf(int entity) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(entity) instanceof NpcEntity npc)) return null;
        return entry(npc).filter(e -> e.geo().isPresent()).isPresent() ? null : skin(npc);
    }

    ResourceLocation skin(NpcEntity npc) {
        return statues.skin(npc, plain(npc));
    }

    private ResourceLocation plain(NpcEntity npc) {
        var like = like(npc);
        if (like != null) return like.texture();
        Optional<NpcPayloads.Entry> e = entry(npc);
        if (e.isEmpty() || e.get().skin().isEmpty()) return DefaultPlayerSkin.getDefaultTexture();
        String s = e.get().skin().get();
        if (s.equals("default_slim")) return DEFAULT_SLIM;
        ResourceLocation rl = faces.texture(s);
        return rl != null ? rl : e.get().slim() ? DEFAULT_SLIM : DefaultPlayerSkin.getDefaultTexture();
    }

    boolean slim(NpcEntity npc) {
        var like = like(npc);
        if (like != null) return like.model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        return entry(npc).map(NpcPayloads.Entry::slim).orElse(false);
    }

    /** The form of their body; whoever stands for a player has the usual one. */
    Figure figure(NpcEntity npc) {
        return like(npc) != null ? Figure.USUAL : entry(npc).map(ClientNpcs::figure).orElse(Figure.USUAL);
    }

    private static Figure figure(NpcPayloads.Entry e) {
        return e.skin().map(s -> dev.mce.client.Young.figure(s, e.figure())).orElse(e.figure());
    }

    /** How much larger than a player they are drawn. */
    float grown(NpcEntity npc) {
        return like(npc) != null ? 1 : entry(npc).map(NpcPayloads.Entry::grown).orElse(1f);
    }

    /** The own skin of the player this one stands for while they play somebody else (D91), or null. */
    private net.minecraft.client.resources.PlayerSkin like(NpcEntity npc) {
        var players = Minecraft.getInstance().getConnection();
        var info = players == null || npc.likeness().isEmpty() || entry(npc).isPresent()
                ? null
                : players.getPlayerInfo(npc.likeness().get());
        return info == null ? null : info.getSkin();
    }

    /** "[Right click] - Talk" under the crosshair when looking at an NPC within its range. */
    public void renderPrompt(GuiGraphics g, DeltaTracker delta) {
        marks.render(g, delta.getGameTimeDeltaPartialTick(false));
        talks.render(g, delta.getGameTimeDeltaPartialTick(false));
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || mc.player == null) return;
        if (!(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof NpcEntity npc)) return;
        if (NeoForge.EVENT_BUS.post(new SightEvent.Seen(npc)).hidden
                || NeoForge.EVENT_BUS.post(new SightEvent.Prompt(npc)).hidden) return;
        Optional<NpcPayloads.Entry> e = entry(npc);
        if (e.isEmpty() || npc.getId() == fighting) return; // nobody talks in the middle of a fight
        double r = e.get().promptRange();
        if (npc.distanceToSqr(mc.player) > r * r) return;
        var held = mc.player.getMainHandItem();
        if (!held.isEmpty()
                && !mc.player.isSecondaryUseActive()
                && e.get().gifts().stream().anyMatch(i -> Handing.is(IdOrTag.of(i.replace("!", "")), held))) {
            StoryKit.prompt(g, mc, text("mce.npc.gift|" + held.getDescriptionId()));
            return;
        }
        carried(mc, e.get()).ifPresent(s -> Ui.centered(
                g,
                mc.font,
                Component.translatable("mce.npc.to_hand", s.getHoverName()).getVisualOrderText(),
                g.guiWidth() / 2,
                g.guiHeight() / 2 + 38,
                Ui.soft()));
        if (e.get().promptKey().isEmpty()) return;
        StoryKit.prompt(g, mc, text(e.get().promptKey().get()));
    }

    /** What a quest waits for lies in the bag: it has to come into the hand first (D211). */
    private static Optional<ItemStack> carried(Minecraft mc, NpcPayloads.Entry npc) {
        return npc.gifts().stream()
                .filter(i -> i.startsWith("!"))
                .map(i -> IdOrTag.of(i.substring(1)))
                .flatMap(what -> mc.player.getInventory().items.stream().filter(s -> !s.isEmpty() && Handing.is(what, s)))
                .findFirst();
    }
}
