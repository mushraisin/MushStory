package dev.mce.runtime.stage;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.expr.Value;
import dev.mce.runtime.net.EditorPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.play.RealmRun;
import dev.mce.runtime.play.RealmsRun;
import dev.mce.runtime.play.SkipRun;
import dev.mce.runtime.scene.AnchorStore;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Where a gate leads, how one goes through and when it is open (D231). */
public final class GateEntity extends BlockEntity {
    /** The colour of the water in it when the author has chosen none. */
    public static final int BLUE = 0x6FB4FF;

    private String to = "", quest = "", place = "";
    /** Where the gate stands that has made this one, or empty. */
    private String home = "";
    /** The player chooses among worlds, all or only these; a gate back is made where they arrive. */
    private boolean choice, both;

    private List<ResourceLocation> only = List.of();
    private boolean walks = true;
    private int color = BLUE;

    GateEntity(BlockPos at, BlockState s) {
        super(GateBlock.kind(), at, s);
    }

    /** All that another gate takes over from this one. */
    public record Sign(
            String place, String name, String home, int color, boolean walks, boolean choice, boolean both, List<ResourceLocation> only) {}

    private Sign sign() {
        return new Sign(place, Gates.label(level.getServer(), place), home, color, walks, choice, both, only);
    }

    /** What the gate at a place is called, or empty. */
    public static String called(net.minecraft.server.MinecraftServer server, String place) {
        return Gates.label(server, place);
    }

    /** Whether it leads anywhere; one that does not is still. */
    public boolean leads() {
        return choice || !to.isEmpty();
    }

    public int color() {
        return color;
    }

    boolean walks() {
        return walks;
    }

    String place() {
        return place;
    }

    void placed() {
        if (!(level instanceof ServerLevel in) || !place.isEmpty()) return;
        var faces = getBlockState().getValue(GateBlock.FACING);
        place = Gates.add(in, GateBlock.before(worldPosition, faces), faces.toYRot());
        setChanged();
    }

    // --- through it ---

    private boolean open(ServerPlayer p) {
        if (quest.isEmpty()) return true;
        var when = ExprCodec.CODEC.parse(
                JsonOps.INSTANCE,
                JsonParser.parseString("{\"op\":\"==\",\"args\":[{\"fn\":\"quest_state\",\"id\":\"" + quest + "\"},\"completed\"]}"));
        return when.result()
                .map(w -> Evaluator.eval(w, MceServices.get().npcs().context(p)) instanceof Value.Bool(boolean b) && b)
                .orElse(false);
    }

    void go(ServerPlayer p) {
        if (SkipRun.on(p.getUUID()) || MceServices.get().scenes().plays(p.getUUID())) return;
        p.setPortalCooldown(40);
        if (!leads() || !open(p)) {
            p.displayClientMessage(Component.translatable(!leads() ? "block.mce.gate.nowhere" : "block.mce.gate.shut"), true);
            return;
        }
        if (choice) {
            RealmsRun.at(p, sign());
            return;
        }
        level.playSound(null, worldPosition, SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.BLOCKS, 0.5f, 0.7f);
        MceServices.get()
                .progress()
                .own(p, RealmRun.way(to), "gate " + worldPosition.toShortString());
    }

    // --- the author ---

    /** Opens its window for the author. */
    static void ask(ServerPlayer p, BlockPos foot) {
        if (!(p.level().getBlockEntity(foot) instanceof GateEntity g)) return;
        g.placed();
        JsonObject o = new JsonObject();
        o.addProperty("at", foot.getX() + " " + foot.getY() + " " + foot.getZ());
        o.addProperty("name", Gates.label(p.server, g.place));
        o.addProperty("place", g.place);
        o.addProperty("to", g.to);
        o.addProperty("quest", g.quest);
        o.addProperty("choice", g.choice);
        o.addProperty("both", g.both);
        JsonArray only = new JsonArray();
        g.only.forEach(r -> only.add(r.toString()));
        o.add("only", only);
        o.addProperty("walks", g.walks);
        o.addProperty("color", g.color);
        MceNetwork.send(p, new EditorPayloads.Reply("gate", ScenePayloads.gzip(o.toString())));
    }

    /**
     * @param where the block, as three numbers
     * @param text what the window has, as JSON
     */
    public static String answer(ServerPlayer p, String where, String text) {
        String[] t = where.split(" ");
        BlockPos foot = new BlockPos(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
        if (!p.level().isLoaded(foot) || !(p.level().getBlockEntity(foot) instanceof GateEntity g)) return "mce.editor.gate.gone";
        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
        g.placed();
        g.to = o.get("to").getAsString();
        g.quest = o.get("quest").getAsString();
        g.choice = o.get("choice").getAsBoolean();
        g.both = o.get("both").getAsBoolean();
        g.only = o.getAsJsonArray("only").asList().stream().map(r -> ResourceLocation.parse(r.getAsString())).toList();
        g.walks = o.get("walks").getAsBoolean();
        g.color = o.get("color").getAsInt() & 0xFFFFFF;
        String name = o.get("name").getAsString().strip();
        Gates.call(p.server, g.place, name.length() > 60 ? name.substring(0, 60) : name);
        g.told();
        if (g.choice || !g.both || g.to.isEmpty()) return "mce.editor.gate.saved";
        return across(p.server, g.to, g.sign()) ? "mce.editor.gate.both" : "mce.editor.gate.no_room";
    }

    /** A gate on the other side that leads back; when there is one already it is only turned to this one. */
    public static boolean across(net.minecraft.server.MinecraftServer server, String to, Sign from) {
        AnchorStore.Anchor a = AnchorStore.get(server).find(to).orElse(null);
        ServerLevel there = a == null ? null : server.getLevel(a.dimension());
        if (there == null) return false;
        var faces = net.minecraft.core.Direction.fromYRot(a.yaw());
        BlockPos on = BlockPos.containing(a.x(), a.y() + 0.01, a.z());
        there.getChunkAt(on);
        GateEntity g = near(there, on);
        if (g != null && from.choice) return true; // whatever the author has made of it stays
        if (g == null) {
            BlockPos foot = room(there, on, faces);
            if (foot == null) return false;
            BlockState s = GateBlock.block().defaultBlockState().setValue(GateBlock.FACING, faces);
            there.setBlock(foot, s, 3);
            GateBlock.block().setPlacedBy(there, foot, s, null, net.minecraft.world.item.ItemStack.EMPTY);
            if (!(there.getBlockEntity(foot) instanceof GateEntity made)) return false;
            g = made;
        }
        g.choice = from.choice;
        g.both = from.both;
        g.only = from.only;
        g.home = from.home.isEmpty() ? from.place : from.home;
        if (!from.choice) g.to = from.place;
        g.color = from.color;
        g.walks = from.walks;
        if (Gates.label(server, g.place).isEmpty() && !from.name.isEmpty()) Gates.call(server, g.place, from.name);
        g.told();
        return true;
    }

    private static GateEntity near(ServerLevel level, BlockPos at) {
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-4, -3, -4), at.offset(4, 3, 4)))
            if (level.getBlockEntity(b) instanceof GateEntity g) return g;
        return null;
    }

    /** Behind whoever arrives, else beside or before them. */
    private static BlockPos room(ServerLevel level, BlockPos on, net.minecraft.core.Direction faces) {
        for (var side : List.of(faces.getOpposite(), faces.getClockWise(), faces.getCounterClockWise(), faces))
            for (int up : new int[] {0, 1, -1, 2, -2}) {
                BlockPos foot = on.relative(side, 3).above(up);
                boolean free = true;
                for (int x = -1; x <= 1; x++)
                    for (int y = 0; y <= 2; y++)
                        free &= level.getBlockState(foot.relative(faces.getClockWise(), x).above(y)).canBeReplaced();
                if (free && level.getBlockState(foot.below()).isSolid()) return foot;
            }
        return null;
    }

    private void told() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // --- the file ---

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        to = tag.getString("to");
        quest = tag.getString("quest");
        home = tag.getString("home");
        choice = tag.getBoolean("choice");
        both = tag.getBoolean("both");
        only = tag.getList("only", Tag.TAG_STRING).stream().map(t -> ResourceLocation.parse(t.getAsString())).toList();
        place = tag.getString("place");
        walks = !tag.contains("walks") || tag.getBoolean("walks");
        color = tag.contains("color") ? tag.getInt("color") : BLUE;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("to", to);
        tag.putString("quest", quest);
        tag.putString("home", home);
        tag.putBoolean("choice", choice);
        tag.putBoolean("both", both);
        ListTag some = new ListTag();
        only.forEach(r -> some.add(StringTag.valueOf(r.toString())));
        tag.put("only", some);
        tag.putString("place", place);
        tag.putBoolean("walks", walks);
        tag.putInt("color", color);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("to", to);
        tag.putBoolean("choice", choice);
        tag.putInt("color", color);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
