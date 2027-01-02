package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Together;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** {@code mce:npc}: a story character. It stores only which definition it shows and its home point. */
public class NpcEntity extends NpcFrame implements GeoEntity {
    private static final EntityDataAccessor<String> NPC_ID = data(EntityDataSerializers.STRING);

    /** Story animation: "id|loop|speed|serial|start", empty for the default idle/walk. */
    private static final EntityDataAccessor<String> ANIM = data(EntityDataSerializers.STRING);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    int lastAnimSerial = -1, doneAnimSerial = -1;
    private int animSerial;
    private boolean fighting, companion;
    private Vec3 home;
    private static final EntityDataAccessor<Boolean> SCENE = data(EntityDataSerializers.BOOLEAN);

    /** Who this character does something together with: "how|player entity id", empty for nobody (D30). */
    private static final EntityDataAccessor<String> PAIR = data(EntityDataSerializers.STRING);

    /** It walks ahead by itself and the player holds its hand. */
    private static final EntityDataAccessor<Boolean> LED = data(EntityDataSerializers.BOOLEAN);

    /** What is on its face: see {@link NpcFace}. */
    private static final EntityDataAccessor<String> FACE = data(EntityDataSerializers.STRING);

    /** Somebody needs it now, so its work waits. */
    private static final EntityDataAccessor<Boolean> CALLED = data(EntityDataSerializers.BOOLEAN);

    public boolean called() {
        return entityData.get(CALLED);
    }

    private static <T> EntityDataAccessor<T> data(EntityDataSerializer<T> of) {
        return SynchedEntityData.defineId(NpcEntity.class, of);
    }

    private int pairAge;

    public record PairWith(Together how, int player) {}

    public Optional<PairWith> pair() {
        return PairPlace.read(entityData.get(PAIR));
    }

    void setPair(Together how, int player) {
        pairAge = 0;
        talkingTo = null;
        entityData.set(PAIR, how.name() + "|" + player);
    }

    void clearPair() {
        entityData.set(PAIR, "");
        entityData.set(LED, false);
    }

    void setLed(boolean led) {
        entityData.set(LED, led);
    }

    /** Is moved with the player instead of walking on its own. */
    private boolean attached() {
        return !entityData.get(PAIR).isEmpty() && !entityData.get(LED);
    }

    /** Takes its place at the player for this tick; called on both sides after everybody has moved. */
    public void followPair(Player with) {
        PairWith pair = pair().orElse(null);
        if (pair == null || !attached()) {
            pairAge = 0;
            return;
        }
        PairPlace.follow(this, with, pair.how(), pairAge++);
    }

    @Override
    public void calculateEntityAnimation(boolean flying) {
        if (!attached()) super.calculateEntityAnimation(flying);
    }

    @Override
    public void travel(Vec3 input) {
        if (!attached()) super.travel(input);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (!attached()) super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    public void lerpHeadTo(float yaw, int steps) {
        if (!attached()) super.lerpHeadTo(yaw, steps);
    }

    @Override
    public boolean isPickable() {
        return !attached() && super.isPickable();
    }

    private final NpcSight sight = new NpcSight(this);
    final NpcDoors doors = new NpcDoors(this);
    final NpcMotion motion = new NpcMotion(this);
    final NpcFlight flight = new NpcFlight(this);
    final NpcSenses senses = new NpcSenses(this);
    final NpcBarks barks = new NpcBarks(this);
    final NpcReacts reacts = new NpcReacts(this);
    private final NpcHeld held = new NpcHeld(this);
    public final NpcFace face = new NpcFace(this);

    public NpcEntity(EntityType<? extends NpcEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(false);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(NPC_ID, "");
        builder.define(ANIM, "");
        builder.define(SCENE, false);
        builder.define(PAIR, "");
        builder.define(LED, false);
        builder.define(FACE, "");
        builder.define(CALLED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    // --- identity ---

    private String readId;
    private Optional<ResourceLocation> id = Optional.empty();

    public Optional<ResourceLocation> npcId() {
        String now = entityData.get(NPC_ID);
        if (!now.equals(readId)) { // asked for many times a frame
            readId = now;
            id = now.isEmpty() ? Optional.empty() : Optional.ofNullable(ResourceLocation.tryParse(now));
        }
        return id;
    }

    public void setNpcId(ResourceLocation id) {
        entityData.set(NPC_ID, id.toString());
    }

    /** Not one of the story but the likeness of a player: {@code @} and their id (D91). */
    void lookLike(UUID player) {
        entityData.set(NPC_ID, "@" + player);
    }

    public Optional<UUID> likeness() {
        String now = entityData.get(NPC_ID);
        return now.startsWith("@") ? Optional.of(UUID.fromString(now.substring(1))) : Optional.empty();
    }

    public Optional<NpcDef> def() {
        return npcId().flatMap(id ->
                Optional.ofNullable(MceServices.get().stories().current().npcs().get(id)));
    }

    /** Whether the story of this player lets them see it ({@code seenIf}, D41). */
    public boolean seenBy(ServerPlayer player) {
        return sight.seenBy(player);
    }

    /** The game asks this before it shows the character to a player. */
    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return super.broadcastToPlayer(player) && seenBy(player);
    }

    /** A place in some world. */
    public record Spot(net.minecraft.resources.ResourceKey<Level> in, Vec3 at, float yaw) {}

    /** Where somebody has put it, whatever has happened since (D290); null for one of an older version. */
    private Spot first;

    private int begun;

    public Spot first() {
        return first;
    }

    /** How many beginnings of the world it has seen. */
    public int begun() {
        return begun;
    }

    /** @param at it belongs there from now on, or null when that stays as it was */
    public void begins(int turn, Spot at) {
        begun = turn;
        if (at != null) first = at;
    }

    public Spot now() {
        return new Spot(level().dimension(), home(), getYRot());
    }

    public Vec3 home() {
        return home != null ? home : position();
    }

    public void setHome(Vec3 home) {
        this.home = home;
        if (isAddedToLevel()) NpcPlaces.moved(this);
    }

    public boolean sceneActor() {
        return entityData.get(SCENE);
    }

    /** Scene actors are driven by the timeline: no AI, no saving, removed when the scene ends. */
    public void markSceneActor() {
        entityData.set(SCENE, true);
        setNoAi(true);
    }

    /** A scene actor that stays after its scene becomes a normal NPC at that spot. */
    public void releaseFromScene() {
        entityData.set(SCENE, false);
        setNoAi(false);
        setHome(position());
    }

    public NpcMotion motion() {
        return motion;
    }

    // --- behaviour ---

    /** How fast its legs go now, in the attribute of the game; set from its definition (D224). */
    private double pace = -1;

    private void pace(Optional<NpcDef> def) {
        double want = NpcDef.BASE_SPEED * def.map(NpcDef::speed).orElse(NpcDef.USUAL_SPEED);
        if (Math.abs(want - pace) < 1e-6) return;
        pace = want;
        var legs = getAttribute(Attributes.MOVEMENT_SPEED);
        if (legs != null) legs.setBaseValue(want);
    }

    @Override
    public void tick() {
        if (!level().isClientSide()) {
            pace(def());
            def().ifPresent(d -> setInvulnerable(d.invulnerable()));
        }
        super.tick();
        if (!level().isClientSide() && tickCount % 20 == 1) {
            if (!sceneActor()) def().ifPresent(d -> held.wears(d.held()));
            def().map(MceServices.get().npcs()::size).ifPresent(s -> measure(s.width(), s.height()));
        }
        if (!level().isClientSide()) {
            face.tick();
            entityData.set(CALLED, talkingTo != null || companion);
        }
        if (level().isClientSide() || sceneActor()) return;
        doors.tick();
        var def = def();
        if (tickCount % 10 == 0) sight.showAgain(def.flatMap(NpcDef::seenIf).isPresent());
        // without a definition (removed from the story) it still finishes a lead and stands still
        if (!attached()) flight.tick(def.flatMap(NpcDef::flies));
        if (fighting) return; // what it does is up to the fight (D79)
        boolean told = directed != null && directed.holds();
        boolean led = !told && companion && !motion.leading() && talkingTo == null;
        boolean free = !led && !attached() && !motion.leading() && def.isPresent();
        boolean after = free && senses.tick(def.get());
        after |= def.isPresent() && reacts.tick(def.get(), !free || after);
        if (led) {
            if (directed != null) motion.told();
            return;
        }
        if (!attached() && !after) motion.tick(def.orElse(null));
        if (def.isPresent() && tickCount % 20 == 0) barks.tick(def.get());
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new NpcWays(this, level);
    }

    /** Its ways go through the air from now on, or over the ground again. */
    void wings(boolean on) {
        navigation.stop();
        navigation = on ? new FlyingPathNavigation(this, level()) : createNavigation(level());
        moveControl = on ? new FlyingMoveControl(this, 20, true) : new NpcSteps(this);
        setNoGravity(on);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || sceneActor() || fighting) return InteractionResult.PASS;
        return MceServices.get().npcs().interact(this, sp) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    public boolean helps; // it is at a wheel with a player (D283)
    public UUID talkingTo; // it stops walking and faces them meanwhile
    public Directed directed; // a talk says what it does (D147)

    private String errand;
    private int errandAt;

    /** An errand is at this step of so many; said once a tick. */
    public void errand(int step, int of) {
        errand = step + "/" + of;
        errandAt = tickCount;
    }

    /** The step of the errand it is at now, or null. */
    String errands() {
        return errand != null && tickCount - errandAt < 5 ? errand : null;
    }

    public boolean fighting() {
        return fighting;
    }

    /** It sits, lies or works at its place. */
    public boolean rests() {
        return motion.rests();
    }

    /** A talk or a story says what it does now; only to lean on something does not count. */
    public boolean told() {
        return directed != null && !(directed instanceof Leaning);
    }

    /** Goes with a player (D82); a fight comes before it. */
    public void setCompanion(boolean on) {
        companion = on;
    }

    public boolean companion() {
        return companion;
    }

    public void setFighting(boolean on) {
        fighting = on;
    }

    @Override
    public boolean hurt(DamageSource by, float amount) {
        var story = MceServices.get().progress();
        if (fighting) return story.fights().hurt(this, by, amount);
        if (companion) return story.companions().hurt(this, by, amount);
        // a fight and a companion keep their own health; an ordinary character takes no harm at all
        boolean wall = isInvulnerable() || def().map(NpcDef::invulnerable).orElse(false);
        if (wall && !by.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(by, amount);
    }

    @Override
    public void knockback(double power, double x, double z) {
        if (!fighting && !companion) super.knockback(power, x, z);
    }

    /** Plays a story animation: a body animation, or for GeckoLib models the one named like the path. */
    public void playAnimation(ResourceLocation anim, boolean loop, double speed) {
        entityData.set(ANIM, anim + "|" + loop + "|" + speed + "|" + (++animSerial) + "|" + level().getGameTime());
    }

    void shows(String look) {
        entityData.set(FACE, look);
    }

    /** A mood, or an animation of the face after {@link NpcFace#ANIM}; empty: as the skin has it. */
    public String looks() {
        return entityData.get(FACE);
    }

    /** No story animation is showing, so a small gesture would not spoil anything. */
    public boolean idleNow() {
        return NpcAnimator.idle(this);
    }

    public void stopAnimation() {
        entityData.set(ANIM, "");
    }

    public StoryAnim storyAnim() {
        return NpcAnimator.read(entityData.get(ANIM));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        NpcAnimator.register(this, controllers);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /** The author who looks at something with them (D93); they are never saved. */
    public UUID passing;

    @Override
    public boolean shouldBeSaved() {
        return passing == null && !sceneActor() && super.shouldBeSaved();
    }

    /** It has taken a thing out of the world, which goes back when the story begins anew. */
    void took() {
        MceServices.get().progress().world().leaves(this);
        held.took();
    }

    /** It has these things on from now on. */
    public void wears(List<ResourceLocation> items) {
        MceServices.get().progress().world().leaves(this);
        held.puts(items);
    }

    /** As it was before the story. */
    public void returns() {
        held.returns();
        face.forget();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("mce_npc", entityData.get(NPC_ID));
        Vec3 h = home();
        for (var a : net.minecraft.core.Direction.Axis.values()) tag.putDouble("mce_home_" + a.getName(), h.get(a));
        tag.putInt("mce_begun", begun);
        if (first != null) {
            CompoundTag f = new CompoundTag();
            f.putString("in", first.in.location().toString());
            for (var a : net.minecraft.core.Direction.Axis.values()) f.putDouble(a.getName(), first.at.get(a));
            f.putFloat("yaw", first.yaw);
            tag.put("mce_first", f);
        }
        if (directed != null) directed.saved(tag);
        held.save(tag);
        face.save(tag);
        motion.round.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(NPC_ID, tag.getString("mce_npc"));
        held.load(tag);
        face.load(tag);
        motion.round.load(tag);
        begun = tag.getInt("mce_begun");
        CompoundTag f = tag.getCompound("mce_first");
        ResourceLocation in = ResourceLocation.tryParse(f.getString("in"));
        if (f.contains("x") && in != null)
            first = new Spot(
                    net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, in),
                    new Vec3(f.getDouble("x"), f.getDouble("y"), f.getDouble("z")),
                    f.getFloat("yaw"));
        if (tag.contains("mce_home_x"))
            home = new Vec3(tag.getDouble("mce_home_x"), tag.getDouble("mce_home_y"), tag.getDouble("mce_home_z"));
    }
}
