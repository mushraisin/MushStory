package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.anim.Mannequin;
import dev.mce.data.model.Glass.Does;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** What a mirror does by itself: it breaks, words come on it, somebody reaches out of it (D287). */
final class GlassDeed {
    /** Ticks: until they are out, how long they stay so, until they are back. */
    private static final int OUT = 7, STAYS = 30, BACK = 12;
    /** Ticks for one letter, and the most dots a word may be wide. */
    private static final float LETTER = 3.2f;

    private static final ResourceLocation REACH = ResourceLocation.fromNamespaceAndPath("mce", "statue_reach");

    private static final class Self extends Mannequin {
        Self(LocalPlayer real) {
            super(real);
        }

        @Override
        public boolean themselves() {
            return true;
        }
    }

    private final PlayTools tools;
    private final GlassPane pane;
    private final Does does;
    private final String words;
    private final LivingEntity body;
    /** Ticks since it began, -1 before. */
    private int age;

    private double side;
    private int heard;

    GlassDeed(PlayTools tools, GlassPane pane, GlassFigure figure, String does, String words, boolean did) {
        this.tools = tools;
        this.pane = pane;
        this.does = did || !does.isEmpty() ? of(does) : Does.NOTHING;
        this.words = words;
        age = did ? 10_000 : -1;
        LocalPlayer p = Minecraft.getInstance().player;
        body = this.does != Does.REACHES ? null : figure.guest != null ? figure.guest : figure.body != null ? figure.body : new Self(p);
        if (body != null) tools.anims().bind(body, partial -> reaches());
    }

    private static Does of(String id) {
        for (Does d : Does.values()) if (d.id.equals(id)) return d;
        return Does.NOTHING;
    }

    void begins() {
        age = 0;
        heard = 0;
        Vec3 at = pane.middle();
        var level = Minecraft.getInstance().level;
        if (does == Does.BREAKS) {
            pane.glass = 2;
            for (int i = 0; i < 3; i++) sound(at, SoundEvents.GLASS_BREAK, 1.6f, 0.55f + 0.2f * i);
            RandomSource r = level.random;
            var dust = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState());
            for (int i = 0; i < 50 * pane.wide * pane.tall; i++) {
                Vec3 v = pane.at.add(pane.right.scale((r.nextDouble() - 0.5) * pane.wide)).add(0, r.nextDouble() * pane.tall, 0).add(pane.out.scale(0.1));
                level.addParticle(dust, v.x, v.y, v.z, pane.out.x * 2 + r.nextGaussian(), r.nextDouble(), pane.out.z * 2 + r.nextGaussian());
            }
        } else if (does == Does.REACHES) {
            LocalPlayer p = Minecraft.getInstance().player;
            side = Mth.clamp(p.position().subtract(pane.at).dot(pane.right), -pane.wide / 2.0 + 0.5, pane.wide / 2.0 - 0.5);
            sound(at, SoundEvents.GLASS_HIT, 1.5f, 0.5f);
            sound(at, SoundEvents.WARDEN_HEARTBEAT, 2, 1.1f);
        }
    }

    private static void sound(Vec3 at, SoundEvent s, float loud, float pitch) {
        Minecraft.getInstance().level.playLocalSound(at.x, at.y, at.z, s, SoundSource.AMBIENT, loud, pitch, false);
    }

    /** They are out of the glass now: behind it nobody is. */
    boolean out() {
        return does == Does.REACHES && age >= 0 && age < OUT + STAYS + BACK;
    }

    void tick(LocalPlayer p) {
        if (age < 0) return;
        age++;
        if (does == Does.WRITES && heard < words.length() && age >= (heard + 1) * LETTER) {
            if (words.charAt(heard++) != ' ') sound(pane.middle(), SoundEvents.GLASS_STEP, 0.35f, 1.7f + 0.2f * (heard % 3));
        }
        if (!out()) return;
        float yaw = SeenMore.yaw(pane.out);
        body.setPos(at(0));
        body.setOldPosAndRot();
        Vec3 to = p.getEyePosition().subtract(body.getEyePosition());
        body.setYRot(yaw);
        body.yRotO = body.yBodyRot = body.yBodyRotO = yaw;
        body.yHeadRot = body.yHeadRotO = yaw + Mth.clamp(Mth.wrapDegrees(SeenMore.yaw(to) - yaw), -50, 50);
        body.setXRot((float) Mth.clamp(-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -30, 30));
        body.xRotO = body.getXRot();
    }

    private BodyPose reaches() {
        BodyPose out = new BodyPose();
        var def = out() ? tools.anims().def(REACH) : null;
        if (def != null) out.add(def, new Play(def, 0).time(def.length() / 2.0), 1);
        return out;
    }

    private Vec3 at(float partial) {
        float t = age + partial, k = t < OUT ? t / OUT : t < OUT + STAYS ? 1 : Math.max(0, 1 - (t - OUT - STAYS) / BACK);
        k = k * k * (3 - 2 * k);
        double shake = t > OUT && t < OUT + STAYS ? 0.018 * Math.sin(t * 2.7) : 0, far = Mth.lerp(k, -0.95, 0.12) + shake;
        // from the floor they stand on, not from the edge of the glass
        double low = Math.max(-1, Math.min(0, Minecraft.getInstance().player.getY() - pane.at.y));
        return pane.at.add(pane.right.scale(side)).add(0, low, 0).add(pane.out.scale(far));
    }

    void draw(RenderLevelStageEvent e, Vec3 eye, MultiBufferSource.BufferSource to) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (out()) {
            var all = Minecraft.getInstance().getEntityRenderDispatcher();
            Vec3 at = at(partial).subtract(eye);
            all.setRenderShadow(false);
            all.render(body, at.x, at.y, at.z, body.yBodyRot, 1, new PoseStack(), to, pane.light(Mth.clamp(side, -pane.wide / 2.0 + 0.1, pane.wide / 2.0 - 0.1), pane.tall / 2.0));
            all.setRenderShadow(true);
            to.endBatch();
        }
        if (does == Does.WRITES && age >= 0 && !words.isEmpty()) writes(eye, partial, to);
    }

    /** By a finger, in the breath on the glass: no letter stands like the one before. */
    private void writes(Vec3 eye, float partial, MultiBufferSource.BufferSource to) {
        Font font = Minecraft.getInstance().font;
        float k = 1 / 16f, wide = pane.wide * 16 - 8, tall = pane.tall * 16 - 10, size = 0;
        List<FormattedText> lines = List.of();
        for (int w = 24; w <= 240; w += 12) { // in as many lines as make the letters largest
            List<FormattedText> l = font.getSplitter().splitLines(words, w, Style.EMPTY);
            float s = Math.min(1.2f, tall / (l.size() * 12));
            for (FormattedText one : l) s = Math.min(s, wide / Math.max(1, font.width(one)));
            if (s <= size) continue;
            size = s;
            lines = l;
        }
        Vec3 at = pane.middle().add(pane.out.scale(0.004)).subtract(eye);
        PoseStack pose = new PoseStack();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(pane.out.x, pane.out.z)));
        pose.scale(k * size, -k * size, k);
        int n = 0;
        for (int row = 0; row < lines.size(); row++) {
            String line = lines.get(row).getString();
            float x = -font.width(line) / 2f, y = (row - lines.size() / 2f) * 12;
            for (int i = 0; i < line.length(); i++, n++) {
                String one = line.substring(i, i + 1);
                float come = Mth.clamp((age + partial) / LETTER - n, 0, 1);
                if (come <= 0) return;
                float a = (float) Relief.noise(i * 7 + row, one.hashCode()) - 0.5f, b = (float) Relief.noise(i, 31 + row * 5) - 0.5f;
                pose.pushPose();
                pose.translate(x + font.width(one) / 2f, y + a * 2, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(b * 14));
                font.drawInBatch(one, -font.width(one) / 2f, 0, (int) (come * 225) << 24 | 0xDCE9EE, false, pose.last().pose(), to, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
                // wet letters run
                if (Relief.noise(n, 77) > 0.72 && age > n * LETTER + 12) {
                    float runs = Math.min(7, (age - n * LETTER - 12) * 0.06f);
                    font.drawInBatch("|", -1, 4 + runs * 0.5f, 0x66DCE9EE, false, pose.last().pose(), to, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
                }
                pose.popPose();
                x += font.width(one);
            }
        }
        to.endBatch();
    }

    void close() {
        if (body != null) tools.anims().unbind(body);
    }
}
