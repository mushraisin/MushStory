package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.anim.PlayList;
import dev.mce.runtime.anim.Touch;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A character goes to a block and does one thing there (D118). */
public final class Deed {
    /** Ticks to sit down with a pose that has no way in of its own. */
    private static final int SITS = 10;

    private enum Stage {
        GOES,
        TURNS,
        DOES,
        LEAVES,
        OVER
    }

    private final NpcEntity npc;
    private final ServerLevel level;
    private final String where;
    private final How how;
    private final BlockPos at;
    private final Optional<ResourceLocation> item, anim;
    private final Float turn;
    /** Below 0: until it is stopped. */
    private final double seconds;

    private final double speed;
    private final Vec3 stand;
    private Uses.Spot rests;
    /** Where the body touches the block, for a movement that says so. */
    private Uses.Spot leans;

    private Vec3 begins;
    private Stage stage = Stage.GOES;
    private int age, sits = SITS;
    private boolean did, lid, tidy;
    private Works works;
    private String plays = "";
    private ItemStack carried = ItemStack.EMPTY;
    /** What was picked up, put down or given away. */
    private ItemStack moved = ItemStack.EMPTY;

    /** Who gets what is given. */
    private Consumer<ItemStack> gets;

    /**
     * @param at where it is; null: where the character is
     * @param turn where to look, null: to the block
     * @param seconds below 0 it goes on until {@link #stop}
     * @param where the place in the story, for what is changed in the world
     */
    public Deed(
            NpcEntity npc,
            Vec3 at,
            How how,
            Optional<ResourceLocation> item,
            Optional<ResourceLocation> anim,
            Float turn,
            double seconds,
            double speed,
            String where) {
        this.npc = npc;
        this.level = (ServerLevel) npc.level();
        this.where = where;
        this.at = at == null ? npc.blockPosition() : Uses.block(level, at);
        this.how = meant(level, at, how);
        this.item = item;
        this.anim = anim;
        this.turn = turn;
        this.seconds = seconds;
        this.speed = speed;
        leans = leans(at);
        stand = leans != null
                ? leans.pos()
                : at == null || this.how == How.GIVE || this.how == How.GO && Uses.top(level, this.at) == 0
                        ? at == null ? npc.position() : npc.flight.over(floor(at))
                        : npc.flight.over(Uses.before(level, this.at, this.how, npc.position()));
    }

    /** What {@link How#AUTO} means there. */
    public static How meant(Level level, Vec3 at, How how) {
        return how != How.AUTO ? how : at == null ? How.GO : Uses.usual(level, Uses.block(level, at));
    }

    /** A movement that leans on something is done at that very place. */
    private Uses.Spot leans(Vec3 to) {
        Touch rest = def().flatMap(Touch::of).orElse(null);
        if (rest == null || how == How.SIT || how == How.LIE) return null;
        Optional<Uses.Spot> s = to == null ? Optional.empty() : Leans.to(level, at, npc.position(), rest);
        float yaw = turn != null ? turn : npc.yBodyRot;
        if (to != null && s.isEmpty() && how != How.GO && how != How.LEAN) return null;
        return s.or(() -> Leans.near(level, to == null ? npc.position() : to, yaw, rest, Leans.REACH))
                .orElse(null);
    }

    private Optional<AnimDef> def() {
        String m = motion();
        return m.isEmpty()
                ? Optional.empty()
                : Optional.ofNullable(
                        MceServices.get().stories().current().animations().get(ResourceLocation.parse(m)));
    }

    /** The very place, not the middle of its block. */
    private Vec3 floor(Vec3 v) {
        BlockPos b = BlockPos.containing(v);
        for (int i = 0; i < 3; i++, b = b.below()) {
            double top = Uses.top(level, b.below());
            if (top > 0) return new Vec3(v.x, b.getY() - 1 + top, v.z);
        }
        return v;
    }

    /** It is done over and over: things do not pile up, and blocks are not carried away one by one. */
    Deed tidy() {
        tidy = true;
        return this;
    }

    /** Without it nothing leaves the hand. */
    public Deed gives(Consumer<ItemStack> to) {
        gets = to;
        return this;
    }

    /** What they hold for good after it, when it was {@code own} before: what they took stays in the hand. */
    public ItemStack holds(ItemStack own) {
        if (!did || moved.isEmpty()) return own;
        if (how == How.TAKE) return moved.copy();
        return own.is(moved.getItem()) ? ItemStack.EMPTY : own;
    }

    /** Where one stands for it. */
    public Vec3 stand() {
        return stand;
    }

    public How how() {
        return how;
    }

    /** They are there and have done it, or sit there now. */
    public boolean did() {
        return did;
    }

    public boolean arrived() {
        return stage != Stage.GOES;
    }

    /** There is a block for a movement that leans on one. */
    public boolean leans() {
        return leans != null;
    }

    /** They sit or lie: nothing else may move them. */
    public boolean rests() {
        return rests != null;
    }

    /** They are there at once. */
    public void skip() {
        if (stage == Stage.GOES) npc.teleportTo(stand.x, stand.y, stand.z);
    }

    /** @return true when it is over */
    public boolean tick() {
        age++;
        switch (stage) {
            case GOES -> goes();
            case TURNS -> {
                float now = Mth.approachDegrees(npc.getYRot(), rests.yaw(), 20);
                put(begins, now);
                if (Math.abs(Mth.degreesDifference(now, rests.yaw())) < 1) starts();
            }
            case DOES -> {
                does();
                if (did && seconds >= 0 && age >= length()) leave();
            }
            case LEAVES -> {
                int up = Math.max(1, (int) Math.round(sits / PlayList.OUT));
                put(rests.pos().lerp(stand, 1 - over(up - age, up)), rests.yaw());
                if (age >= up) {
                    free();
                    to(Stage.OVER);
                }
            }
            case OVER -> {}
        }
        return stage == Stage.OVER;
    }

    private void to(Stage next) {
        stage = next;
        age = 0;
    }

    // --- the way there ---

    private void goes() {
        double left = npc.position().distanceTo(stand);
        boolean near = left < 0.5 || left < 1 && npc.getNavigation().isDone();
        if (!near) {
            npc.motion().walkTo(stand, speed);
            return;
        }
        npc.getNavigation().stop();
        begins = npc.position();
        if (how == How.SIT) rests = turned(Uses.sits(level, at, stand));
        if (how == How.LIE) rests = turned(Uses.lies(level, at, stand));
        if (leans != null) rests = leans;
        if (rests != null) {
            npc.noPhysics = true;
            npc.setNoGravity(true);
            sits = def().map(AnimDef::into).filter(t -> t > 0).orElse(SITS);
            to(Stage.TURNS); // the back to the seat first
        } else starts();
    }

    private void starts() {
        to(Stage.DOES);
        if (how != How.TAKE) hold();
        play(motion(), loops());
    }

    /** How far they are over the seat: the hips go back while the knees bend, then they only settle. */
    private static double over(double age, int whole) {
        return Mth.smoothstep(Mth.clamp((age / whole - 0.1) / 0.7, 0, 1));
    }

    private Uses.Spot turned(Uses.Spot s) {
        return turn == null ? s : new Uses.Spot(s.pos(), turn);
    }

    /** What is needed for it is in the hand. */
    private void hold() {
        carried = npc.getMainHandItem().copy();
        if (how == How.OPEN) return; // it is taken out of there
        if (how == How.LIE) hand(ItemStack.EMPTY);
        else if (item.isPresent()) hand(new ItemStack(BuiltInRegistries.ITEM.get(item.get())));
        else if (how == How.WORK
                && carried.isEmpty()
                && !works().item().getDefaultInstance().isEmpty())
            hand(works().item().getDefaultInstance());
        else if (how == How.LIGHT && DeedWorld.fire(level, at)) hand(DeedWorld.lighter());
    }

    /** A tool is put away after the work, what they carried before is there again. */
    private void puts() {
        if (did && (how == How.WORK || how == How.LIGHT || how == How.LIE)) hand(carried);
    }

    private void hand(ItemStack s) {
        npc.setItemSlot(EquipmentSlot.MAINHAND, s);
    }

    // --- there ---

    private boolean low() {
        return DeedWorld.place(level, at, how).y - npc.getY() < 0.7;
    }

    private String motion() {
        if (anim.isPresent()) return anim.get().toString();
        return Uses.shows(level, at, how, low());
    }

    private Works works() {
        if (works == null) works = Works.of(level.getBlockState(at));
        return works;
    }

    private boolean loops() {
        return how.lasts() || anim.isPresent();
    }

    /** The tick the hand is there. */
    private int hits() {
        return switch (how) {
            case SIT, LIE, LEAN -> sits;
            case TAKE, PUT -> low() ? 18 : 9;
            case GIVE -> 9;
            case OPEN, USE, LIGHT, OUT -> 9;
            default -> 1;
        };
    }

    private int length() {
        int least = switch (how) {
            case TAKE, PUT -> low() ? 40 : 22;
            case OPEN, USE, LIGHT, OUT, GIVE -> 22;
            default -> 0;
        };
        return Math.max(least, hits() + (int) Math.round(seconds * 20));
    }

    private void does() {
        if (rests != null) {
            put(begins.lerp(rests.pos(), over(age, sits)), rests.yaw());
        } else {
            float yaw = turn != null
                    ? turn
                    : how == How.GO || how == How.GIVE || at.equals(npc.blockPosition())
                            ? npc.getYRot()
                            : Uses.yaw(npc.position(), at.getCenter());
            float now = Mth.approachDegrees(npc.getYRot(), yaw, 18);
            npc.setYRot(now);
            npc.setYBodyRot(now);
            Vec3 eyes = DeedWorld.place(level, at, how);
            if (how != How.GO && how != How.GIVE) npc.getLookControl().setLookAt(eyes.x, eyes.y, eyes.z);
        }
        if (age == hits()) {
            did = true;
            effect();
        }
        if (lid && item.isPresent() && age == (hits() + length()) / 2)
            hand(new ItemStack(BuiltInRegistries.ITEM.get(item.get())));
        if (lid && age == length() - 4) lid(false);
        if (how == How.WORK && works().every() > 0 && age % works().every() == works().at())
            DeedWorld.sounds(level, at, works());
        // a talk may have shown gestures of its own in between
        if (loops() && age % 20 == 0 && npc.storyAnim() == null) play(motion(), true);
    }

    private void effect() {
        switch (how) {
            case OPEN -> lid(true);
            case LIGHT -> DeedWorld.light(level, at, true, where);
            case OUT -> DeedWorld.light(level, at, false, where);
            case USE -> DeedWorld.use(level, at, npc, where);
            case TAKE -> {
                moved = tidy ? Harvest.take(level, at, item, where) : DeedWorld.take(level, at, item, where);
                hand(moved.copy());
                if (!tidy && !moved.isEmpty()) npc.took();
            }
            case GIVE -> {
                if (gets == null) return;
                moved = npc.getMainHandItem().copy();
                hand(ItemStack.EMPTY);
                if (!moved.isEmpty()) gets.accept(moved.copy());
            }
            case PUT -> {
                ItemStack s = npc.getMainHandItem();
                moved = s.copy();
                if (tidy && Harvest.into(level, at)) lid(true);
                else if (!s.isEmpty() && !(tidy && Harvest.lies(level, at, s)))
                    DeedWorld.put(level, at, s.copyWithCount(1), npc.getYRot(), where);
                hand(ItemStack.EMPTY);
            }
            default -> {}
        }
    }

    private void lid(boolean open) {
        lid = open;
        DeedWorld.lid(level, at, open);
    }

    private void put(Vec3 to, float yaw) {
        npc.setPos(to);
        npc.setDeltaMovement(Vec3.ZERO);
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
    }

    private void play(String id, boolean loop) {
        if (id.isEmpty()) return;
        plays = id;
        npc.playAnimation(ResourceLocation.parse(id), loop, 1);
    }

    // --- the end ---

    private void leave() {
        puts();
        if (!plays.isEmpty() && loops()) npc.stopAnimation();
        if (rests != null) {
            to(Stage.LEAVES);
            level.playSound(
                    null,
                    npc,
                    net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_GENERIC.value(),
                    SoundSource.NEUTRAL,
                    0.3f,
                    0.9f);
            return;
        }
        to(Stage.OVER);
    }

    private void free() {
        rests = null;
        npc.noPhysics = false;
        npc.setNoGravity(npc.def().flatMap(NpcDef::flies).isPresent());
    }

    /** At once, whatever they do. */
    public void stop() {
        if (stage == Stage.OVER) return;
        npc.getNavigation().stop();
        puts();
        if (lid) lid(false);
        if (!plays.isEmpty()) npc.stopAnimation();
        if (rests != null) {
            npc.setPos(stand);
            free();
        }
        to(Stage.OVER);
    }
}
