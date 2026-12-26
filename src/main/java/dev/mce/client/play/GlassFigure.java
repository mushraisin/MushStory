package dev.mce.client.play;

import dev.mce.MceServices;
import dev.mce.client.anim.Mannequin;
import dev.mce.data.model.Glass.Shows;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/** The reflection of the player when it is not what it should be, and who stands behind them (D113). */
final class GlassFigure {
    private record Was(Vec3 at, float body, float head, float down, boolean low) {}

    /** How far behind the player the guest is; nearer each time the player has looked away. */
    private static final double[] COMES = {5, 3.4, 2.1, 1.1};

    private static final class Double extends Mannequin {
        Double(LocalPlayer real) {
            super(real);
        }

        @Override
        public boolean themselves() {
            return true;
        }
    }

    private final Shows shows;
    private final int late;
    private final ArrayDeque<Was> path = new ArrayDeque<>();
    /** Null: the player as they are, or nobody. */
    LivingEntity body;

    NpcEntity guest;
    private int step;
    private boolean noticed, there;

    GlassFigure(Shows shows, String npc, double late, String guest) {
        this.shows = shows;
        this.late = Math.max(1, (int) Math.round(late * 20));
        LocalPlayer p = Minecraft.getInstance().player;
        body = switch (shows) {
            case SAME, NOBODY -> null;
            case OTHER -> npc.isEmpty() ? null : character(npc);
            case LATE, STILL, BACK -> new Double(p);
        };
        if (!guest.isEmpty()) this.guest = character(guest);
    }

    private static NpcEntity character(String id) {
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), Minecraft.getInstance().level);
        npc.setNpcId(ResourceLocation.parse(id));
        return npc;
    }

    /** The player themselves are seen. */
    boolean real() {
        return shows == Shows.SAME || shows == Shows.OTHER && body == null;
    }

    boolean guest() {
        return guest != null && there;
    }

    /** @param out from the mirror to the room; {@code looks} the player looks into it now */
    void tick(LocalPlayer p, Vec3 out, boolean looks) {
        Was now = new Was(p.position(), p.yBodyRot, p.yHeadRot, p.getXRot(), p.isCrouching());
        path.addLast(now);
        while (path.size() > late) path.removeFirst();
        if (body != null)
            switch (shows) {
                case LATE -> put(body, path.getFirst(), 0);
                case STILL -> {
                    if (body.tickCount == 0) put(body, now, 0);
                    body.tickCount++;
                }
                case BACK -> put(body, now, 180);
                default -> put(body, now, 0);
            }
        if (body instanceof Mannequin m) m.dress();
        if (guest == null) return;
        // it is never seen coming
        if (looks) noticed = true;
        else if (noticed) {
            noticed = false;
            step = Math.min(step + 1, COMES.length - 1);
        }
        Vec3 side = new Vec3(-out.z, 0, out.x);
        there = false;
        for (double far = COMES[step]; far > 0.8 && !there; far -= 0.3) {
            Vec3 at = p.position().add(out.scale(far)).add(side.scale(step < 2 ? 0.7 : 0.45));
            guest.setPos(at);
            there = p.level().noCollision(guest);
        }
        if (!there) return;
        Vec3 way = p.position().subtract(guest.position());
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        guest.setOldPosAndRot();
        guest.setYRot(yaw);
        guest.yRotO = yaw;
        guest.yBodyRot = guest.yBodyRotO = guest.yHeadRot = guest.yHeadRotO = yaw;
        guest.tickCount++;
    }

    private static void put(LivingEntity who, Was w, float turn) {
        boolean first = who.tickCount++ == 0;
        who.setOldPosAndRot();
        who.yBodyRotO = who.yBodyRot;
        who.yHeadRotO = who.yHeadRot;
        double went = first ? 0 : w.at.subtract(who.position()).horizontalDistance();
        who.setPos(w.at);
        who.setYRot(w.head + turn);
        who.setXRot(w.down);
        who.yBodyRot = w.body + turn;
        who.yHeadRot = w.head + turn;
        who.setPose(w.low ? Pose.CROUCHING : Pose.STANDING);
        who.setShiftKeyDown(w.low);
        if (first) {
            who.setOldPosAndRot();
            who.yBodyRotO = who.yBodyRot;
            who.yHeadRotO = who.yHeadRot;
        }
        who.walkAnimation.update((float) Math.min(1, went * 4), 0.4f);
    }
}
