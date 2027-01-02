package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.mojang.authlib.GameProfile;
import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;

/** Those who are seen on a screen (D285). They are in the picture only, moved from one kept moment to the next. */
final class TapeBodies {
    /** Of one body in a moment: who, where, how turned, whether it crouches. */
    private static final int SIZE = 8;

    private static final class Actor extends RemotePlayer {
        Actor(ClientLevel level, GameProfile who) {
            super(level, who);
            byte all = 0;
            for (PlayerModelPart p : PlayerModelPart.values()) all |= (byte) p.getMask();
            getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, all);
        }

        @Override
        public boolean shouldShowName() {
            return false;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }
    }

    private final List<String> names = new ArrayList<>();
    private final List<LivingEntity> all = new ArrayList<>();

    void who(JsonArray who) {
        for (int i = names.size(); i < who.size(); i++) {
            names.add(who.get(i).getAsString());
            all.add(null);
        }
    }

    void forget() {
        names.clear();
        all.clear();
    }

    static NpcEntity character(ResourceLocation id) {
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), Minecraft.getInstance().level);
        npc.setNpcId(id);
        return npc;
    }

    private LivingEntity body(int i) {
        if (i >= names.size()) return null;
        LivingEntity had = all.get(i);
        if (had != null) return had;
        ClientLevel level = Minecraft.getInstance().level;
        String name = names.get(i), rest = name.substring(2);
        LivingEntity made = switch (name.charAt(0)) {
            case 'p' -> new Actor(level, new GameProfile(UUID.fromString(rest.substring(0, 36)), rest.substring(37)));
            case 'n' -> character(ResourceLocation.parse(rest));
            default -> BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(rest)).create(level) instanceof LivingEntity l ? l : null;
        };
        all.set(i, made);
        if (made instanceof Actor a) {
            Player real = level.getPlayerByUUID(a.getUUID());
            if (real != null) for (EquipmentSlot s : EquipmentSlot.values()) a.setItemSlot(s, real.getItemBySlot(s).copy());
        }
        return made;
    }

    /**
     * Puts all where they are between two moments.
     *
     * @param part 0 at the first, 1 at the second
     * @param went ticks since the last time
     */
    List<LivingEntity> at(JsonArray first, JsonArray second, float part, float went) {
        List<LivingEntity> out = new ArrayList<>();
        for (int i = 0; i + SIZE <= first.size(); i += SIZE) {
            LivingEntity who = body(first.get(i).getAsInt());
            if (who == null) continue;
            int j = find(second, first.get(i).getAsInt());
            put(who, place(first, i).lerp(j < 0 ? place(first, i) : place(second, j), part), turn(first, i, second, j, 4, part), turn(first, i, second, j, 5, part), turn(first, i, second, j, 6, part), first.get(i + 7).getAsInt() == 1, went);
            out.add(who);
        }
        return out;
    }

    private static int find(JsonArray in, int who) {
        for (int i = 0; i + SIZE <= in.size(); i += SIZE) if (in.get(i).getAsInt() == who) return i;
        return -1;
    }

    private static Vec3 place(JsonArray a, int i) {
        return new Vec3(a.get(i + 1).getAsDouble(), a.get(i + 2).getAsDouble(), a.get(i + 3).getAsDouble());
    }


    private static float turn(JsonArray a, int i, JsonArray b, int j, int n, float part) {
        float x = a.get(i + n).getAsFloat();
        return j < 0 ? x : Mth.rotLerp(part, x, b.get(j + n).getAsFloat());
    }

    static void put(LivingEntity who, Vec3 at, float body, float head, float down, boolean low, float went) {
        double far = who.position().distanceTo(at);
        who.setPos(at);
        who.setOldPosAndRot();
        who.setYRot(body);
        who.yRotO = who.yBodyRot = who.yBodyRotO = body;
        who.yHeadRot = who.yHeadRotO = head;
        who.setXRot(down);
        who.xRotO = down;
        who.setPose(low ? Pose.CROUCHING : Pose.STANDING);
        who.setShiftKeyDown(low);
        if (went <= 0) return;
        float pace = far > 3 ? 0 : (float) Math.min(1, far / went * 4);
        who.walkAnimation.update(pace, Math.min(1, 0.4f * went));
        who.tickCount += Math.max(1, Math.round(went));
    }
}
