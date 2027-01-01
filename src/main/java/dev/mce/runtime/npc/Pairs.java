package dev.mce.runtime.npc;

import dev.mce.data.model.Action;
import dev.mce.data.model.Together;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.QuestPayloads;
import dev.mce.runtime.story.Inventories;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Players and characters holding hands, carrying, hugging and handing things over (D30). */
public final class Pairs {
    private static final ResourceLocation SLOW = ResourceLocation.fromNamespaceAndPath("mce", "together");
    private static final double FIND = 32;
    /** Ticks of standing crouched that end it. */
    private static final int LET_GO = 20;
    /** When the thing changes hands. */
    private static final int HANDOVER = 18;

    private static final class Pair {
        final NpcEntity npc;
        final Action.Pair what;
        int age;
        int crouched;
        ItemStack before = ItemStack.EMPTY;

        Pair(NpcEntity npc, Action.Pair what) {
            this.npc = npc;
            this.what = what;
        }
    }

    private final NpcService npcs;
    private final Map<UUID, Pair> pairs = new HashMap<>();

    Pairs(NpcService npcs) {
        this.npcs = npcs;
    }

    /** Begins or ends something; false when the character is not near or busy with somebody else. */
    public boolean start(ServerPlayer player, Action.Pair what) {
        Pair old = pairs.get(player.getUUID());
        if (what.how() == Together.APART) {
            if (old == null || what.npc().isPresent() && !old.npc.npcId().equals(what.npc())) return false;
            end(player.getUUID(), player);
            return true;
        }
        Optional<NpcEntity> npc = what.npc().flatMap(id -> npcs.find(player, id, FIND));
        if (npc.isEmpty() || player.isSpectator()) {
            npcs.warnOnce("together_missing", "nobody to " + what.how().id + " near the player: " + what.npc());
            return false;
        }
        if (old != null) end(player.getUUID(), player);
        if (npc.get().pair().isPresent()) return false;
        Pair p = new Pair(npc.get(), what);
        pairs.put(player.getUUID(), p);
        p.npc.getNavigation().stop();
        p.npc.setPair(what.how(), player.getId());
        if (what.how() == Together.GIVE) show(p);
        if (what.how().slow != 0) {
            var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null)
                speed.addOrUpdateTransientModifier(
                        new AttributeModifier(SLOW, what.how().slow, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (what.how().lasts() && what.free())
            MceNetwork.send(player, new QuestPayloads.Notify(4, "mce.together.let_go", Optional.empty()));
        return true;
    }

    private static void show(Pair p) {
        p.before = p.npc.getMainHandItem().copy();
        p.what.item()
                .map(BuiltInRegistries.ITEM::get)
                .ifPresent(i -> p.npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(i)));
    }

    /** What this player does with whom right now. */
    public boolean is(UUID player, Optional<ResourceLocation> npc, Optional<Together> how) {
        Pair p = pairs.get(player);
        return p != null
                && (npc.isEmpty() || p.npc.npcId().equals(npc))
                && (how.isEmpty() || p.what.how() == how.get());
    }

    public void tick(MinecraftServer server) {
        for (UUID id : List.copyOf(pairs.keySet())) {
            Pair p = pairs.get(id);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || !player.isAlive() || player.isSpectator() || p.npc.isRemoved()) {
                end(id, player);
                continue;
            }
            if (p.npc.level() != player.level()) {
                follow(id, p, player);
                continue;
            }
            step(id, p, player);
        }
    }

    private void step(UUID id, Pair p, ServerPlayer player) {
        boolean led = p.npc.motion().leading();
        if (led && p.what.how() != Together.HAND) p.npc.motion().cancelLead();
        p.npc.setLed(led && p.what.how() == Together.HAND);
        p.npc.followPair(player);
        p.age++;
        if (p.age == HANDOVER) handOver(p, player);
        if (!p.what.how().lasts()) {
            if (p.age >= p.what.how().ticks) end(id, player);
            return;
        }
        boolean still = player.isCrouching() && player.getKnownMovement().horizontalDistanceSqr() < 1e-4;
        p.crouched = still && p.age > LET_GO ? p.crouched + 1 : 0;
        if (p.what.free() && p.crouched >= LET_GO) end(id, player);
    }

    private static void handOver(Pair p, ServerPlayer player) {
        if (p.what.item().isEmpty()) {
            if (p.what.how() != Together.GIVE || p.before.isEmpty()) return;
            Inventories.hand(player, p.before); // what they hold
            p.npc.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            return;
        }
        ResourceLocation item = p.what.item().get();
        if (p.what.how() == Together.GIVE) {
            Inventories.give(player, item, p.what.count(), false);
            p.npc.setItemSlot(EquipmentSlot.MAINHAND, p.before);
        } else if (p.what.how() == Together.TAKE) {
            Inventories.give(player, item, p.what.count(), true);
            show(p);
        }
    }

    /** The player went to another dimension: the one at the hand comes along. */
    private void follow(UUID id, Pair p, ServerPlayer player) {
        UUID who = p.npc.getUUID();
        p.npc.clearPair();
        p.npc.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), 0, 0);
        if (player.serverLevel().getEntity(who) instanceof NpcEntity same
                && p.what.how().lasts()) {
            Pair next = new Pair(same, p.what);
            pairs.put(id, next);
            same.setPair(p.what.how(), player.getId());
        } else {
            pairs.remove(id);
            free(player);
        }
    }

    /** {@code player} may be null when they are gone. */
    private void end(UUID id, ServerPlayer player) {
        Pair p = pairs.remove(id);
        if (player != null) free(player);
        if (p == null || p.npc.isRemoved()) return;
        if (p.what.how() == Together.TAKE || p.what.how() == Together.GIVE && p.age < HANDOVER)
            p.npc.setItemSlot(EquipmentSlot.MAINHAND, p.before);
        p.npc.clearPair();
        if (p.what.how().lasts()) putDown(p.npc, player);
    }

    private static void free(ServerPlayer player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SLOW);
    }

    /** Somewhere next to the player with room to stand, at their feet in the worst case. */
    private static void putDown(NpcEntity npc, ServerPlayer player) {
        if (player != null && npc.level() == player.level()) {
            double a = Math.toRadians(player.yBodyRot);
            Vec3 front = new Vec3(-Math.sin(a), 0, Math.cos(a)), side = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 to = player.position();
            for (Vec3 way : new Vec3[] {side.scale(0.8), front.scale(0.9), side.scale(-0.8), front.scale(-0.9)}) {
                Vec3 at = player.position().add(way);
                if (npc.level()
                        .noCollision(npc, npc.getDimensions(npc.getPose()).makeBoundingBox(at))) {
                    to = at;
                    break;
                }
            }
            npc.setPos(to);
        }
        npc.resetFallDistance();
        npc.setHome(npc.position()); // it lives where it was brought
    }

    public void onLogout(ServerPlayer player) {
        end(player.getUUID(), player);
    }

    public void clear() {
        pairs.clear();
    }
}
