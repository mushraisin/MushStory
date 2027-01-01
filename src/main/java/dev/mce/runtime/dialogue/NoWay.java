package dev.mce.runtime.dialogue;

import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Tells those who write the story that a character could not get where it was sent (D229). Players hear nothing of it. */
final class NoWay {
    private static final int AGAIN = 20 * 30;
    private static final Map<UUID, Integer> TOLD = new HashMap<>();

    private NoWay() {}

    /** @param to where to, or null when whom it goes to is not there */
    static void tell(NpcEntity npc, Vec3 to) {
        if (!(npc.level() instanceof ServerLevel level)) return;
        int now = level.getServer().getTickCount();
        Integer last = TOLD.get(npc.getUUID());
        if (last != null && now >= last && now - last < AGAIN) return;
        TOLD.put(npc.getUUID(), now);
        MutableComponent name = npc.def().map(d -> Component.translatable(d.name())).orElseGet(() -> Component.literal("?"));
        BlockPos at = npc.blockPosition();
        String here = at.getX() + " " + at.getY() + " " + at.getZ();
        Component said = to == null
                ? Component.translatable("mce.npc.nobody_there", name)
                : Component.translatable(
                        "mce.npc.no_way", name, BlockPos.containing(to).toShortString().replace(",", ""), here);
        for (ServerPlayer p : level.players())
            if (p.isCreative() && p.hasPermissions(2))
                p.sendSystemMessage(said.copy().withStyle(ChatFormatting.GRAY));
    }
}
