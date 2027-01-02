package dev.mce.client.light;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.SkyEvent;
import dev.mce.client.sky.PackSky;
import dev.mce.data.model.Lamp;
import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL30;

/**
 * Coloured lights of the story (D74, D76). They are laid over the finished picture of the world: from its depth it is
 * known where every point is, so blocks, characters and things are lit alike and nothing is built anew.
 */
public final class StoryLights {
    /** The strongest that light may fall on something, of what a lamp of power 1 gives one block away. */
    private static final float FULL = 2.5f;

    private static final Vector4f NO_DAY = new Vector4f(-1, 0, 0, 0);
    private static final int MOST = 72;
    /** So many lamps at once make shadows, the nearest first. */
    private static final int MOST_SHADOWS = 72;
    /** And so many of them quite soft ones. */
    private static final int FINE_SHADOWS = 3, SOFT_SHADOWS = 12;
    /** So many blocks of the world get their surroundings read in one picture. */
    private static final int FRESH = 2;

    /**
     * Coloured glass before a lamp: only what goes through it shines (D141).
     *
     * @param texture what each of its dots lets through
     * @param pane from a place seen from the camera to one on the glass: 0 to 1 each way, and 0 deep
     */
    public record Stain(int texture, Matrix4f pane) {}

    /**
     * Blocks that are not those of the world but of a place that is drawn: their shadows count then (D174).
     *
     * @param size of the cube they are in, from 0 0 0
     * @param in from what is seen from the camera to them
     */
    public record Room(BlockGetter blocks, int size, Matrix4f in) {}

    /**
     * @param at from the camera; {@code way} is where a cone shines; {@code stain} and {@code room} may be null
     * @param faint no lamp but the light of the night: near a lamp nothing is seen of it
     */
    private record Shine(Vector3f at, Vector3f way, Lamp lamp, Stain stain, Room room, boolean faint) {}

    private final Map<Object, Shine> lamps = new LinkedHashMap<>();
    private final Map<Object, LightGrid> grids = new HashMap<>();
    private LightShapes shapes;
    private Consumer<RenderLevelStageEvent> unseen = e -> {};
    /** Counts one lamp; puts them all over the world. */
    private ShaderInstance shader, lay;

    private RenderTarget copy;
    private HalfPicture falls, air, faces;
    private boolean open;
    private float night, nightFull = 1;
    private Consumer<RenderTarget> then;

    /** Adds those that were not drawn, as they are behind the player, but still give light. */
    public void unseen(Consumer<RenderLevelStageEvent> unseen) {
        this.unseen = unseen;
    }

    public void onShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(shader(e, "light"), s -> shader = s);
            e.registerShader(shader(e, "light_lay"), s -> lay = s);
        } catch (IOException x) {
            shader = lay = null; // then without coloured light
        }
    }

    private static ShaderInstance shader(RegisterShadersEvent e, String name) throws IOException {
        return new ShaderInstance(
                e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath("mce", name),
                DefaultVertexFormat.POSITION);
    }

    /** A block of the world is another one now. */
    public static void changed(BlockPos at) {
        LightGrid.changed(at);
    }

    /** The next picture shows a place that has no light but this; {@code much} is how strong lamps are in it (D91). */
    public void night(float much) {
        night(much, 1);
    }

    /** @param full how much brighter than usual a thing close to a lamp may become there */
    public void night(float much, float full) {
        night = much;
        nightFull = full;
    }

    /** Something that shines is being drawn; the first to name it says where it is. */
    public void add(Object who, Vector3f fromCamera, Vector3f way, Lamp lamp) {
        add(who, fromCamera, way, lamp, null, null, false);
    }

    /** A lamp in a place of its own. */
    public void add(Object who, Vector3f fromCamera, Lamp lamp, Room room) {
        add(who, fromCamera, new Vector3f(0, 1, 0), lamp, null, room, false);
    }

    /** One that shines one way, in a place of its own. */
    public void add(Object who, Vector3f fromCamera, Vector3f way, Lamp lamp, Room room) {
        add(who, fromCamera, way, lamp, null, room, false);
    }

    /** What falls on all of a place from far away. */
    public void faint(Object who, Vector3f fromCamera, Lamp lamp) {
        add(who, fromCamera, new Vector3f(0, 1, 0), lamp, null, null, true);
    }

    public void add(Object who, Vector3f fromCamera, Vector3f way, Lamp lamp, Stain stain) {
        add(who, fromCamera, way, lamp, stain, null, false);
    }

    private void add(Object who, Vector3f at, Vector3f way, Lamp lamp, Stain stain, Room room, boolean faint) {
        if (open && lamp.power() > 0) lamps.putIfAbsent(who, new Shine(at, way, lamp, stain, room, faint));
    }

    /** Is drawn once, over the picture that is lit already. */
    public void then(Consumer<RenderTarget> last) {
        if (open) then = last;
    }

    public void onRender(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            BodyBoxes.open(true);
            open = true; // windows draw characters too, but not those of the world
            lamps.clear();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            BodyBoxes.open(false);
            open = false;
            if (!lamps.isEmpty() && shader != null && lay != null) draw(e); // of a window over the world
            night = 0;
            nightFull = 1;
            lamps.clear();
            if (then != null) {
                RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
                copy(main);
                main.bindWrite(true);
                then.accept(copy);
                then = null;
            }
            long now = Util.getMillis();
            grids.values().removeIf(g -> {
                boolean gone = now - g.used > 3000;
                if (gone) g.close();
                return gone;
            });
        }
    }

    /** The world is there: its lamps shine on it, inside a shader pack too. */
    public void onDone(SkyEvent.Done e) {
        if (!open) return;
        unseen.accept(e.view);
        if (!lamps.isEmpty() && shader != null && lay != null) draw(e.view);
        lamps.clear();
    }

    private void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        copy(main);
        if (PackSky.ends()) PackSky.picture(copy);
        if (shapes == null) shapes = new LightShapes();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShader(() -> shader);
        shader.setSampler("Depth", copy.getDepthTextureId());
        // what the last picture has used may be gone by now
        for (String s : new String[] {"Grid", "Shapes", "Stain"}) shader.setSampler(s, shapes.texture());
        Matrix4f there = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        shader.safeGetUniform("Fwd").set(there);
        shader.safeGetUniform("Back").set(new Matrix4f(there).invert());
        Vec3 eye = e.getCamera().getPosition();
        List<Map.Entry<Object, Shine>> near = lamps.entrySet().stream()
                .filter(l -> l.getValue().at.length() < 96 + l.getValue().lamp.range())
                .filter(l -> frame(there, l.getValue(), falls.width, falls.height))
                .sorted(Comparator.comparingDouble(l -> l.getValue().at.length()))
                .limit(MOST)
                .sorted(Comparator.comparing(l -> l.getValue().faint)) // the others say first how much is left for it
                .toList();
        SkyEvent.Light over = net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new SkyEvent.Light());
        float brightest = Math.max(over.color.x, Math.max(over.color.y, over.color.z));
        float day = over.much > 0 ? 1 - over.much * (1 - Math.min(1, brightest)) : 1; // a scene may have made it night
        BodyBoxes bodies = BodyBoxes.get();
        bodies.look(mc.level, eye, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        shader.setSampler("Bodies", bodies.texture());
        // how light a place is without the lamps, as the game counts it
        float sky = mc.level.getSkyDarken(1) * 0.95f + 0.05f;
        Vector4f light = new Vector4f(1, over.soft * 0.96f, mc.level.dimensionType().ambientLight(), mc.options.gamma().get().floatValue());
        float blue = sky * day, others = blue * (0.35f + 0.65f * sky); // the night is blue
        shader.safeGetUniform("Sky").set(others, others, blue);
        int shadows = 0, fresh = 0;
        shader.setSampler("Faces", shapes.texture()); // it is written now, so it cannot be read
        shader.safeGetUniform("Part").set(3f);
        RenderSystem.disableScissor();
        RenderSystem.disableBlend();
        faces.bindWrite(true);
        quad();
        RenderSystem.enableBlend();
        shader.setSampler("Faces", faces.getColorTextureId());
        boolean renewed = false;
        for (var one : near) {
            Shine l = one.getValue();
            if (!frame(there, l, falls.width, falls.height)) continue;
            BlockPos cell = BlockPos.containing(eye.add(l.at.x, l.at.y, l.at.z));
            boolean block = one.getKey() instanceof WorldLamps.Of;
            if (block && !grids.containsKey(one.getKey()) && fresh++ >= FRESH) continue; // its turn comes with the next picture
            shader.safeGetUniform("Size").set(0f);
            shader.safeGetUniform("House").set(l.room != null ? 1f : block ? 0.25f : 0f);
            if (l.lamp.shadow() && shadows++ < MOST_SHADOWS) {
                if (l.room != null) shadows(l.room);
                else renewed |= shadows(mc.level, one.getKey(), l.lamp, cell, eye, !renewed);
                shader.setSampler("Shapes", shapes.texture());
                shader.safeGetUniform("Rays").set(shadows <= FINE_SHADOWS ? 4f : shadows <= SOFT_SHADOWS ? 2f : 1f);
            }
            boolean world = l.room == null && !l.faint && night <= 0 && l.lamp.shadow() && shadows <= MOST_SHADOWS;
            shader.safeGetUniform("Day").set(world ? light : NO_DAY);
            shader.setSampler("Bodies", bodies.texture());
            before(l, l.room == null ? bodies.balls() : List.of(), block);
            lamp(l, one.getKey().hashCode(), night > 0 ? night : 1 / daylight(mc.level, cell, day, block ? over.soft : 0));
            falls.bindWrite(true);
            shader.safeGetUniform("Part").set(0f);
            // light adds up; beside it is kept how much of a place the lamps light already
            if (l.faint) blend(SourceFactor.ONE_MINUS_DST_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
            // two lamps together do not make a thing lighter than the day would
            else blend(world ? SourceFactor.ONE_MINUS_DST_ALPHA : SourceFactor.ONE, DestFactor.ONE, SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
            quad();
            if (l.lamp.haze() <= 0) continue;
            air.bindWrite(true);
            blend(SourceFactor.ONE, DestFactor.ONE, SourceFactor.ONE, DestFactor.ONE);
            shader.safeGetUniform("Part").set(1f);
            quad();
        }
        shader.safeGetUniform("Part").set(2f); // how hidden each place is, beside what hangs in the air
        RenderSystem.disableScissor();
        air.bindWrite(true);
        blend(SourceFactor.ZERO, DestFactor.ONE, SourceFactor.ONE, DestFactor.ZERO);
        quad();
        RenderSystem.disableScissor();
        main.bindWrite(true);
        if (PackSky.ends()) PackSky.bind(); // there only what the lamps have changed is added
        blend(SourceFactor.ONE, PackSky.ends() ? DestFactor.ONE : DestFactor.ZERO, SourceFactor.ZERO, DestFactor.ONE);
        PackSky.tone(lay, PackSky.ends());
        RenderSystem.setShader(() -> lay);
        lay.setSampler("Picture", copy.getColorTextureId());
        lay.setSampler("Depth", copy.getDepthTextureId());
        lay.setSampler("Falls", falls.getColorTextureId());
        lay.setSampler("Air", air.getColorTextureId());
        lay.safeGetUniform("Back").set(new Matrix4f(there).invert());
        lay.safeGetUniform("Calm").set(night > 0 ? 1.5f : 0.6f);
        lay.safeGetUniform("Clock").set((float) (Util.getMillis() % 100_000 / 1000.0));
        quad();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Who may stand between the lamp and something, the nearest first; not who holds it. */
    private void before(Shine l, List<BodyBoxes.Ball> all, boolean block) {
        float[] who = {-1, -1, -1, -1, -1, -1, -1, -1};
        int n = 0;
        for (int i = 0; i < all.size() && n < who.length; i++) {
            BodyBoxes.Ball b = all.get(i);
            Vector3f to = new Vector3f(b.at()).sub(l.at);
            if (to.length() > l.lamp.range() + b.radius()) continue;
            if (!block && Math.abs(to.y) < b.high() / 2 + 0.3f && Math.hypot(to.x, to.z) < b.wide() / 2 + 0.55f) continue;
            who[n++] = i;
        }
        shader.safeGetUniform("WhoA").set(who[0], who[1], who[2], who[3]);
        shader.safeGetUniform("WhoB").set(who[4], who[5], who[6], who[7]);
    }

    private static void blend(SourceFactor from, DestFactor to, SourceFactor fromBeside, DestFactor toBeside) {
        RenderSystem.blendFuncSeparate(from, to, fromBeside, toBeside);
    }

    /** The picture as it was before all lamps. */
    private void copy(RenderTarget main) {
        if (copy == null) copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (copy.width != main.width || copy.height != main.height)
            copy.resize(main.width, main.height, Minecraft.ON_OSX);
        if (falls == null) {
            falls = new HalfPicture(main.width, main.height);
            air = new HalfPicture(main.width, main.height);
            faces = new HalfPicture(main.width, main.height);
        }
        for (HalfPicture h : new HalfPicture[] {falls, air, faces}) {
            h.fit(main.width, main.height);
            h.clear(Minecraft.ON_OSX);
        }
        copy.copyDepthFrom(main);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        int w = main.width, h = main.height;
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(false);
    }

    private void lamp(Shine l, int seed, float dark) {
        Lamp k = l.lamp;
        int c = k.color();
        double t = Util.getMillis() / 1000.0 + (seed & 1023);
        double restless = Math.sin(t * 2.3) * 0.5 + Math.sin(t * 5.1 + 1) * 0.3 + Math.sin(t * 8.7 + 2) * 0.2;
        float power = (float) (k.power() * (1 - k.flicker() * (0.35 + 0.35 * restless)));
        shader.safeGetUniform("At").set(l.at.x, l.at.y, l.at.z);
        shader.safeGetUniform("Way").set(l.way.x, l.way.y, l.way.z);
        double half = Math.toRadians(k.cone().orElse(0.0) / 2);
        float rim = k.cone().isEmpty() ? -2 : (float) Math.cos(half);
        shader.safeGetUniform("Cone").set(rim, (float) Math.cos(half * (1 - k.edge())) + 1e-4f);
        shader.safeGetUniform("Tint").set((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
        shader.safeGetUniform("Range").set((float) k.range());
        shader.safeGetUniform("Gain").set(power * Math.min(9, 0.45f * dark));
        shader.safeGetUniform("Full").set(FULL * nightFull * Math.min(9, 0.45f * dark));
        shader.safeGetUniform("Haze").set(power * (float) k.haze() * Math.min(1, 0.12f * dark));
        shader.safeGetUniform("Stained").set(l.stain == null ? 0f : 1f);
        if (l.stain == null) return;
        shader.setSampler("Stain", l.stain.texture);
        shader.safeGetUniform("Pane").set(l.stain.pane);
    }

    /** @return whether the blocks were read anew */
    private boolean shadows(ClientLevel level, Object who, Lamp k, BlockPos cell, Vec3 eye, boolean may) {
        long now = Util.getMillis();
        LightGrid g = grids.get(who);
        int size = LightGrid.size(k.range());
        if (g != null && g.size != size) {
            g.close();
            g = null;
        }
        boolean fresh = g == null;
        if (fresh) grids.put(who, g = new LightGrid(size));
        g.used = now;
        boolean make = fresh || g.away(cell) || may && g.old(now, who instanceof WorldLamps.Of || who instanceof BlockPos);
        if (make) g.make(level, cell.offset(-size / 2, -size / 2, -size / 2), shapes, now);
        Vec3 to = eye.subtract(Vec3.atLowerCornerOf(g.from));
        use(g, new Matrix4f().translation((float) to.x, (float) to.y, (float) to.z));
        return make;
    }

    /** Those of a place never change. */
    private void shadows(Room room) {
        LightGrid g = grids.get(room.blocks);
        if (g == null) {
            grids.put(room.blocks, g = new LightGrid(room.size));
            g.make(room.blocks, BlockPos.ZERO, shapes, Util.getMillis());
        }
        g.used = Util.getMillis();
        use(g, room.in);
    }

    private void use(LightGrid g, Matrix4f in) {
        shader.setSampler("Grid", g.texture);
        shader.safeGetUniform("Size").set((float) g.size);
        shader.safeGetUniform("Columns").set((float) g.columns);
        shader.safeGetUniform("Room").set(in);
    }

    /** Only the part of the screen the light can reach is drawn; false when that is none. */
    private static boolean frame(Matrix4f there, Shine l, int width, int height) {
        float r = (float) l.lamp.range(), x0 = 1, y0 = 1, x1 = -1, y1 = -1;
        int behind = 0;
        for (int i = 0; i < 8; i++) {
            Vector4f p = new Vector4f(
                    l.at.x + ((i & 1) == 0 ? -r : r),
                    l.at.y + ((i & 2) == 0 ? -r : r),
                    l.at.z + ((i & 4) == 0 ? -r : r),
                    1);
            there.transform(p);
            if (p.w < 0.05f) behind++;
            else {
                x0 = Math.min(x0, p.x / p.w);
                x1 = Math.max(x1, p.x / p.w);
                y0 = Math.min(y0, p.y / p.w);
                y1 = Math.max(y1, p.y / p.w);
            }
        }
        if (behind == 8) return false;
        if (behind > 0) {
            RenderSystem.disableScissor();
            return true;
        }
        int left = (int) ((Math.max(x0, -1) + 1) / 2 * width),
                right = (int) Math.ceil((Math.min(x1, 1) + 1) / 2 * width);
        int low = (int) ((Math.max(y0, -1) + 1) / 2 * height),
                top = (int) Math.ceil((Math.min(y1, 1) + 1) / 2 * height);
        if (right <= left || top <= low) return false;
        RenderSystem.enableScissor(left, low, right - left, top - low);
        return true;
    }

    /** How light it is there without it, 0 to 1: the darker, the more is seen of a lamp. */
    /** @param day how much of the light of the sky the sky of a scene lets through */
    private static float daylight(ClientLevel level, BlockPos at, float day, float soft) {
        float block = LightTexture.getBrightness(level.dimensionType(), level.getBrightness(LightLayer.BLOCK, at)) * (1 - 0.9f * soft);
        float sky = LightTexture.getBrightness(level.dimensionType(), level.getBrightness(LightLayer.SKY, at));
        return Math.clamp(Math.max(block, sky * day * level.getSkyDarken(1)) + 0.03f, 0.05f, 1);
    }

    private static void quad() {
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
