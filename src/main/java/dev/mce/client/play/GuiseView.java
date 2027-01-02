package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.client.GuiseEvent;
import dev.mce.client.NpcLookEvent;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.Mannequin;
import dev.mce.data.model.Hero;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Which character every player around is now: their skin or 3D model, face and name (D91). */
final class GuiseView extends PlayView {
    /** A body of the character that does what the player does. */
    private static final class Body {
        final String hero;
        final NpcEntity body;

        Body(String hero, NpcEntity body) {
            this.hero = hero;
            this.body = body;
        }
    }

    private final Map<UUID, String> all = new HashMap<>();
    private final Map<Player, Body> doubles = new WeakHashMap<>();
    private final ClientAnims anims;

    GuiseView(ClientAnims anims) {
        this.anims = anims;
        NeoForge.EVENT_BUS.addListener(GuiseEvent.class, e -> {
            String as = as(e.player());
            if (as != null) e.answer(ask(as).look());
        });
        NeoForge.EVENT_BUS.addListener(RenderNameTagEvent.class, e -> {
            String hero = e.getEntity() instanceof Player p ? all.get(p.getUUID()) : null;
            String name = hero == null ? null : ask(hero).name();
            if (name != null) e.setContent(Component.literal(name));
        });
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, this::draw);
        NeoForge.EVENT_BUS.addListener(RenderArmEvent.class, e -> {
            String hero = as(e.getPlayer().getUUID());
            if (hero != null && ask(hero).model()) e.setCanceled(true); // nobody knows what its arm is
        });
    }

    private final Map<UUID, String> worn = new HashMap<>();

    /** Whose look a player has: clothes a story has put on them (D268), else the character they play; null for their own. */
    private String as(UUID who) {
        String clothes = worn.computeIfAbsent(who, k -> NpcPayloads.WORN + k);
        return ask(clothes).name() != null ? clothes : all.get(who);
    }

    private static NpcLookEvent ask(String hero) {
        return NeoForge.EVENT_BUS.post(new NpcLookEvent(hero));
    }

    /** A character with a 3D model is drawn instead of the player. */
    private void draw(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        String hero = as(p.getUUID());
        if (hero == null
                || p instanceof Mannequin m && m.themselves()
                || !ask(hero).model()) return;
        e.setCanceled(true);
        Body d = doubles.get(p);
        if (d == null || !d.hero.equals(hero)) {
            if (d != null) anims.unbind(d.body);
            NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), Minecraft.getInstance().level);
            npc.setNpcId(ResourceLocation.parse(hero));
            anims.bind(npc, partial -> anims.pose(p, (float) partial));
            doubles.put(p, d = new Body(hero, npc));
        }
        follow(d.body, p);
        Minecraft.getInstance()
                .getEntityRenderDispatcher()
                .getRenderer(d.body)
                .render(
                        d.body,
                        p.getYRot(),
                        e.getPartialTick(),
                        e.getPoseStack(),
                        e.getMultiBufferSource(),
                        e.getPackedLight());
    }

    private static void follow(NpcEntity npc, Player p) {
        npc.setPos(p.position());
        npc.xo = npc.xOld = p.xo;
        npc.yo = npc.yOld = p.yo;
        npc.zo = npc.zOld = p.zo;
        npc.setDeltaMovement(p.getDeltaMovement());
        npc.setYRot(p.getYRot());
        npc.yRotO = p.yRotO;
        npc.setXRot(p.getXRot());
        npc.xRotO = p.xRotO;
        npc.yBodyRot = p.yBodyRot;
        npc.yBodyRotO = p.yBodyRotO;
        npc.yHeadRot = p.yHeadRot;
        npc.yHeadRotO = p.yHeadRotO;
        npc.setInvisible(p.isInvisible());
        npc.setOnGround(p.onGround());
        npc.hurtTime = p.hurtTime;
        for (EquipmentSlot slot : EquipmentSlot.values())
            if (slot != EquipmentSlot.BODY && npc.getItemBySlot(slot) != p.getItemBySlot(slot))
                npc.setItemSlot(slot, p.getItemBySlot(slot));
        // legs count their steps once a tick
        for (; npc.tickCount < p.tickCount; npc.tickCount++)
            if (p.tickCount - npc.tickCount < 5) npc.walkAnimation.update(p.walkAnimation.speed(1), 1);
        npc.tickCount = p.tickCount;
    }

    @Override
    void on(JsonObject o) {
        String hero = o.get("hero").getAsString();
        UUID who = UUID.fromString(o.get("player").getAsString());
        if (hero.equals(Hero.ME)) all.remove(who);
        else all.put(who, hero);
    }

    @Override
    void off(JsonObject o) {
        all.remove(UUID.fromString(o.get("player").getAsString()));
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        doubles.entrySet().removeIf(e -> {
            boolean gone = as(e.getKey().getUUID()) == null;
            if (gone) anims.unbind(e.getValue().body);
            return gone;
        });
    }

    @Override
    void reset() {
        all.clear();
        worn.clear();
        doubles.values().forEach(d -> anims.unbind(d.body));
        doubles.clear();
    }
}
