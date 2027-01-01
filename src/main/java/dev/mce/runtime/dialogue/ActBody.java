package dev.mce.runtime.dialogue;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Cue;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.PlayList;
import dev.mce.runtime.npc.Deed;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.Directed;
import dev.mce.runtime.npc.Leaning;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcFace;
import dev.mce.runtime.npc.StoryAnim;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** One character in a talk (D147): whom it looks at, how it stands, what it holds. */
final class ActBody implements Directed {
    /** The head turns so far before the body follows, and the body comes so near to where it looks. */
    private static final float NECK = 50, STANDS = 6;

    final NpcEntity npc;
    final ActLegs legs;
    private final Acting talk;

    /** Whom it looks at by a remark; null: at whoever it speaks with. */
    private Cue look;

    private boolean turning, over;
    private float yaw;
    /** Where "away" is: a direction in the world, else it would flee from the body that turns after it. */
    private float aside;
    private ResourceLocation pose;
    private boolean low;
    private ItemStack own;
    private int glance, heed;
    private LivingEntity heeded;

    ActBody(NpcEntity npc, Acting talk) {
        this.npc = npc;
        this.talk = talk;
        ActBody was = npc.directed instanceof ActBody b ? b : null;
        if (was != null) was.release();
        // one who still sits there after another talk goes on sitting
        legs = was != null && npc.directed == was ? was.legs.of(talk) : new ActLegs(npc, talk);
        if (npc.directed instanceof Leaning l) legs.takes(l.handOver());
        yaw = npc.yBodyRot;
        glance = 100 + npc.getRandom().nextInt(120);
        npc.directed = this;
    }

    // --- remarks ---

    void look(Cue c) {
        look = c.to().isEmpty() && c.pos().isEmpty() && c.anchor().isEmpty() ? null : c;
        aside = yaw + 75;
        turning = !c.head();
    }

    /** Out of the pose of a remark, unless something else is shown by now. */
    private void drop() {
        StoryAnim now = npc.storyAnim();
        if (pose != null && now != null && now.name().equals(pose.toString())) npc.stopAnimation();
        pose = null;
    }

    void pose(Optional<ResourceLocation> anim) {
        if (anim.isPresent() && face(anim.get())) return;
        if (legs.leans()) legs.stand();
        if (anim.isEmpty()) {
            drop();
            low = false;
            return;
        }
        AnimDef def = def(anim.get());
        pose = anim.get();
        low = def != null && low(def);
        if (def != null && def.rest().isPresent() && legs.lean(pose)) {
            pose = null; // the deed plays it, there
            return;
        }
        // one that stays in its last pose is played once, any other over and over
        npc.playAnimation(pose, def == null || !def.hold(), 1);
    }

    private int now() {
        return npc.level().getServer().getTickCount();
    }

    /** Another talk leads it now. */
    boolean led() {
        return !over && npc.directed == this && !talk.aside && talk.alive(now());
    }

    boolean poses() {
        return pose != null || legs.fixed();
    }

    /** Sits, kneels or lies: only the head and the arms are free. */
    private static boolean low(AnimDef def) {
        return def.keys().stream().anyMatch(k -> {
            V3 root = k.pos().get(AnimDef.Bone.ROOT);
            return root != null && root.y() < -3;
        });
    }

    static AnimDef def(ResourceLocation id) {
        return MceServices.get().stories().current().animations().get(id);
    }

    /** One movement over whatever it does. */
    void move(ResourceLocation anim, Mood mood) {
        if (face(anim)) return;
        if (npc.def().map(NpcDef::model).orElse(null) instanceof NpcDef.GeoModel) {
            npc.playAnimation(anim, false, 1);
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("entity", npc.getId());
        o.addProperty("anim", anim.toString());
        o.addProperty("lasts", false);
        o.addProperty("once", true);
        o.addProperty("mood", mood.id);
        o.addProperty("upper", low || legs.fixed() || !npc.getNavigation().isDone());
        MceNetwork.near(npc, new PlayPayloads.Told("react", true, o.toString()));
    }

    /** For some seconds, as long as the talk lasts, or from now on. */
    void face(Cue c) {
        String look = NpcFace.of(c.mood(), c.anim());
        int ticks = (int) Math.round(c.seconds().orElse(0.0) * 20);
        if (c.stays()) npc.face.stays(look);
        else npc.face.brief(look, ticks);
    }

    /** A face alone is no movement: the body goes on as it was. */
    private boolean face(ResourceLocation anim) {
        AnimDef def = def(anim);
        if (def == null || !PlayList.faceOnly(def)) return false;
        npc.face.brief(NpcFace.ANIM + anim, 0);
        return true;
    }

    /** In the hand as long as the talk goes on. */
    void hold(Optional<ResourceLocation> item) {
        if (own == null) own = npc.getMainHandItem().copy();
        hand(stack(item));
    }

    /** In the hand from now on. */
    void keep(ItemStack s) {
        own = s.copy();
        hand(s);
    }

    /** What it took somewhere stays in the hand after the talk too, what it put down does not come back. */
    void after(Deed d) {
        if (own != null) own = d.holds(own).copy();
    }

    private void hand(ItemStack s) {
        npc.setItemSlot(EquipmentSlot.MAINHAND, s);
    }

    static ItemStack stack(Optional<ResourceLocation> item) {
        return item.map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i))).orElse(ItemStack.EMPTY);
    }

    /** Before it goes anywhere it stands up. */
    ActLegs up() {
        legs.forget();
        pose(Optional.empty());
        return legs;
    }

    // --- every tick ---

    @Override
    public boolean tick() {
        if (npc.isRemoved() || npc.directed != this) return false;
        if (over) return rests();
        if (!talk.alive(now())) {
            release();
            return over && npc.directed == this;
        }
        if (legs.told()) legs.tick();
        else if (holds()) npc.getNavigation().stop();
        return true;
    }

    /** After the talk it sits there until something else is wanted of it. */
    private boolean rests() {
        boolean wanted = npc.companion() || npc.motion().leading() || npc.pair().isPresent() || npc.sceneActor();
        if (!wanted) legs.tick();
        if (!wanted && legs.stays()) return true;
        legs.leave();
        return false;
    }

    @Override
    public boolean holds() {
        return legs.told() || pose != null || !legs.loose() && !talk.busy(npc);
    }

    // --- eyes ---

    @Override
    public void look() {
        if (over) return;
        Vec3 at = looksAt();
        boolean fixed = legs.fixed(), own = fixed || !npc.getNavigation().isDone() || !holds();
        if (at != null && !(fixed && legs.busy())) npc.getLookControl().setLookAt(at.x, at.y, at.z, 9, 30);
        if (own) {
            yaw = npc.yBodyRot;
            if (fixed) npc.turnBody(yaw);
            else npc.freeBody();
            return;
        }
        if (at != null) {
            float to = (float) Math.toDegrees(Math.atan2(npc.getX() - at.x, at.z - npc.getZ()));
            boolean only = low || look != null && look.head();
            if (Math.abs(Mth.wrapDegrees(to - yaw)) > NECK) turning = true;
            // who looks aside turns only a part of the way: the rest is done by the head
            boolean away = look != null && look.to().filter(Cue.AWAY::equals).isPresent();
            if (turning && !only) yaw = away ? aside - 35 : to;
            if (Math.abs(Mth.wrapDegrees(yaw - npc.yBodyRot)) < STANDS) turning = false;
        }
        npc.turnBody(yaw);
        npc.setYRot(npc.yBodyRot);
    }

    private Vec3 looksAt() {
        if (look != null) {
            String to = look.to().orElse("");
            if (to.equals(Cue.DOWN)) return ahead(0, 1.1, -1.2);
            if (to.equals(Cue.AWAY)) return ahead(Mth.wrapDegrees(aside - yaw), 4, -0.5);
            if (to.isEmpty()) return talk.place(npc, look);
            LivingEntity whom = talk.somebody(to);
            if (whom != null) return whom.getEyePosition();
        }
        LivingEntity whom = talk.heeds(npc);
        // nobody turns to a new voice at the very same moment as the others
        int late = talk.speaks(npc) ? 1 : 5 + Math.floorMod(npc.getId() * 7, 9);
        if (whom == heeded) heed = 0;
        else if (++heed > late) {
            heeded = whom;
            heed = 0;
            turning |= talk.speaks(npc);
        }
        if (heeded == null || heeded.isRemoved()) return null;
        ServerPlayer p = talk.player().orElse(null);
        if (--glance < 0) glance = 110 + npc.getRandom().nextInt(150);
        boolean other = glance < 22 && p != null && heeded != p && npc.distanceTo(p) < 8;
        return (other ? p : heeded).getEyePosition();
    }

    private Vec3 ahead(float aside, double far, double up) {
        double a = Math.toRadians(yaw + aside);
        return npc.getEyePosition().add(-Math.sin(a) * far, up, Math.cos(a) * far);
    }

    // --- the end ---

    void release() {
        if (over) return;
        over = true;
        if (npc.isRemoved()) return;
        drop();
        if (legs.leans()) legs.stand();
        if (own != null) hand(own);
        npc.face.over();
        own = null;
        if (npc.directed == this && legs.stays()) return;
        legs.leave();
        npc.freeBody();
        if (npc.directed == this) npc.directed = null;
    }

    @Override
    public void saved(CompoundTag tag) {
        if (legs.fixed() && npc.def().flatMap(NpcDef::flies).isEmpty()) tag.remove("NoGravity");
        if (own == null) return;
        ListTag hands = tag.getList("HandItems", Tag.TAG_COMPOUND);
        if (!hands.isEmpty()) hands.set(0, own.isEmpty() ? new CompoundTag() : own.save(npc.registryAccess()));
    }
}
