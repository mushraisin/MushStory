package dev.mce.client.effect;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.dialogue.Faces;
import dev.mce.client.sky.OwnPaint;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.EffectMath;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the small pictures of effects in the world (D61): they face the camera, the far ones first. */
public final class EffectPainter {
    public static final ResourceLocation SHAPES =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/effect/shapes.png");
    public static final int COLUMNS = 4, ROWS = 4;

    private record Kind(ResourceLocation picture, boolean glow) {}

    /** One picture in the world. */
    private record Spot(EffectMath.Dot dot, Vector3f at, Vector3f way, int light) {}

    private ShaderInstance soft;
    private final Faces pictures;
    /** Not the one of the game: with a shader pack it draws when it wants to. */
    private final MultiBufferSource.BufferSource buffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));

    private final Map<Kind, RenderType> types = new HashMap<>();
    private final Map<Kind, List<Spot>> spots = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> lights = new HashMap<>();

    EffectPainter(Faces pictures) {
        this.pictures = pictures;
    }

    /** The shader of soft particles; it is made anew with the resources of the game. */
    void onShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "effect"),
                            DefaultVertexFormat.PARTICLE),
                    s -> soft = s);
        } catch (IOException x) {
            soft = null; // then the one of the game, only the edges are harder
        }
    }

    private ShaderInstance shader() {
        return soft != null ? soft : GameRenderer.getParticleShader();
    }

    private RenderType type(Kind k) {
        return RenderType.create(
                "mce_effect",
                DefaultVertexFormat.PARTICLE,
                VertexFormat.Mode.QUADS,
                1 << 16,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(this::shader))
                        .setTextureState(new RenderStateShard.TextureStateShard(k.picture, k.picture == SHAPES, false))
                        .setTransparencyState(
                                k.glow
                                        ? RenderStateShard.LIGHTNING_TRANSPARENCY
                                        : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setLightmapState(new RenderStateShard.LightmapStateShard(true))
                        .setCullState(new RenderStateShard.CullStateShard(false))
                        .setWriteMaskState(new RenderStateShard.WriteMaskStateShard(true, false))
                        .createCompositeState(false));
    }

    /** Which picture a look has; null while it is on the way from the server. */
    static ResourceLocation picture(EffectDef.Look look, Faces pictures) {
        return look.picture().isPresent()
                ? pictures.texture(look.picture().get().toString())
                : SHAPES;
    }

    /** Takes pictures counted in a space of the world; they are drawn all together. */
    void add(List<EffectMath.Dot> dots, AnchorFrame frame, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        V3 zero = frame.toWorld(V3.ZERO);
        var eye = camera.getPosition();
        for (EffectMath.Dot d : dots) {
            ResourceLocation picture = picture(d.look(), pictures);
            if (picture == null || d.size() <= 0) continue;
            V3 w = frame.toWorld(d.at());
            V3 way = frame.toWorld(new V3(d.way().x, d.way().y, d.way().z));
            int light = d.look().glow()
                    ? LightTexture.FULL_BRIGHT
                    : lights.computeIfAbsent(
                            BlockPos.containing(w.x(), w.y(), w.z()), p -> LevelRenderer.getLightColor(mc.level, p));
            spots.computeIfAbsent(new Kind(picture, d.look().glow()), k -> new ArrayList<>())
                    .add(new Spot(
                            d,
                            new Vector3f((float) (w.x() - eye.x), (float) (w.y() - eye.y), (float) (w.z() - eye.z)),
                            new Vector3f((float) (way.x() - zero.x()), (float) (way.y() - zero.y()), (float)
                                    (way.z() - zero.z())),
                            light));
        }
    }

    void draw(PoseStack pose, Camera camera) {
        if (spots.isEmpty()) return;
        Matrix4f m = new Matrix4f(pose.last().pose());
        Quaternionf turned = new Quaternionf(camera.rotation());
        OwnPaint.draw(shader(), () -> draw(m, turned));
    }

    private void draw(Matrix4f m, Quaternionf turned) {
        Quaternionf back = new Quaternionf(turned).conjugate();
        for (boolean glow : new boolean[] {false, true}) { // light shines through smoke
            spots.forEach((kind, all) -> {
                if (kind.glow != glow) return;
                all.sort((a, b) -> Float.compare(b.at.lengthSquared(), a.at.lengthSquared()));
                RenderType type = types.computeIfAbsent(kind, this::type);
                VertexConsumer out = buffers.getBuffer(type);
                for (Spot s : all) quad(out, m, s, turned, back);
                buffers.endBatch(type);
            });
        }
        spots.clear();
        lights.clear();
    }

    private static void quad(VertexConsumer out, Matrix4f m, Spot s, Quaternionf turned, Quaternionf back) {
        EffectMath.Dot d = s.dot;
        boolean flat = d.look().flat();
        float half = d.size() / 2,
                a = flat ? (float) Math.toRadians(d.turn()) : angle(d, back.transform(new Vector3f(s.way)));
        float seen = seen(d.size(), s.at.length());
        if (seen <= 0) return;
        int color = d.color() & 0xFFFFFF | (int) ((d.color() >>> 24) * seen) << 24;
        Vector3f at = s.at;
        if (!flat && half > 0.4f) { // a large one comes nearer and seems the same, so the ground does not cut it
            float part = 1 - Math.min(0.5f, half / at.length());
            at = new Vector3f(at).mul(part);
            half *= part;
        }
        float[] uv = uv(d.look(), d.frame());
        float cos = (float) Math.cos(a) * half, sin = (float) Math.sin(a) * half;
        // the corners as they are seen: right and up of the camera, or right and forward on the ground
        Quaternionf plane = flat ? GROUND : turned;
        corner(out, m, color, s.light, at, plane, -cos + sin, -sin - cos, uv[0], uv[3]);
        corner(out, m, color, s.light, at, plane, cos + sin, sin - cos, uv[2], uv[3]);
        corner(out, m, color, s.light, at, plane, cos - sin, sin + cos, uv[2], uv[1]);
        corner(out, m, color, s.light, at, plane, -cos - sin, -sin + cos, uv[0], uv[1]);
    }

    /** A small one that flies right before the eye would cover all: it goes out there. Large ones are smoke. */
    static float seen(float size, float far) {
        if (size > 0.8f || far >= 0.8f) return 1;
        return 1 - Mth.clamp((size / Math.max(far, 0.01f) - 0.06f) / 0.1f, 0, 1) * Mth.clamp((0.8f - far) / 0.4f, 0, 1);
    }

    private static final Quaternionf GROUND = new Quaternionf().rotateX((float) (-Math.PI / 2));

    private static void corner(
            VertexConsumer out,
            Matrix4f m,
            int color,
            int light,
            Vector3f at,
            Quaternionf plane,
            float x,
            float y,
            float u,
            float v) {
        Vector3f p = plane.transform(new Vector3f(x, y, 0)).add(at);
        out.addVertex(m, p.x, p.y, p.z).setUv(u, v).setColor(color).setLight(light);
    }

    /** How far a picture is turned against the clock; a streak lies along its way, as it is seen. */
    static float angle(EffectMath.Dot d, Vector3f seen) {
        boolean along =
                d.look().shape() == EffectDef.Shape.STREAK && d.look().picture().isEmpty();
        if (along && seen.x * seen.x + seen.y * seen.y > 1e-6f) return (float) Math.atan2(-seen.x, seen.y);
        return (float) Math.toRadians(d.turn());
    }

    /** The cell of its shape: left, top, right, bottom. */
    static float[] uv(EffectDef.Look look, int frame) {
        if (look.picture().isPresent())
            return new float[] {0, frame / (float) look.frames(), 1, (frame + 1f) / look.frames()};
        int i = look.shape().ordinal();
        float u = i % COLUMNS / (float) COLUMNS, v = i / COLUMNS / (float) ROWS;
        return new float[] {u, v, u + 1f / COLUMNS, v + 1f / ROWS};
    }
}
