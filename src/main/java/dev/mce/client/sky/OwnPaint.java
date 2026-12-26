package dev.mce.client.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.mce.compat.ShaderPacks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * Things in the world that are drawn with shaders of the mod: small pictures of effects, pieces of a building, ghosts, glass
 * (D193). Iris leaves out every shader it does not know while a pack paints the world. So they are laid right on the picture
 * of the pack, in the colours it keeps, and its last passes lie over them too. When it is not known how the pack keeps its
 * colours, they wait until it is done and come over the finished picture.
 *
 * <p>The shader has the uniform {@code Tone} and ends with {@code tone.glsl}.
 */
public final class OwnPaint {
    private record Late(Matrix4f turned, Matrix4f lens, Runnable draw) {}

    /** Only while the world is drawn, on the thread that draws. */
    private static boolean world;

    private static final List<Late> LATE = new ArrayList<>();

    private OwnPaint() {}

    static void begin() {
        world = true;
        LATE.clear();
    }

    /** The pack is done with the world. */
    static void end() {
        world = false;
        for (Late l : LATE) {
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(l.lens, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.getModelViewStack().pushMatrix().set(l.turned);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            l.draw.run();
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
        LATE.clear();
    }

    /** @param draw draws at once, also what it has given to buffers; it may be called at the end of the picture */
    public static void draw(ShaderInstance s, Runnable draw) {
        if (s == null) return;
        PackSky.tone(s, world && PackSky.on());
        plain(draw);
    }

    /** The same with shaders of the game that are to do no more than they say: a pack puts its own in their place. */
    public static void plain(Runnable draw) {
        boolean pack = world && ShaderPacks.on();
        if (pack && PackSky.on()) {
            if (PackSky.bind() == 0) return;
            draw.run();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        } else if (pack) {
            LATE.add(new Late(
                    new Matrix4f(RenderSystem.getModelViewMatrix()), new Matrix4f(RenderSystem.getProjectionMatrix()), draw));
        } else draw.run();
    }
}
