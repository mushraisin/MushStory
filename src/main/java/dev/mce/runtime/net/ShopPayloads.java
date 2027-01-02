package dev.mce.runtime.net;

import dev.mce.data.model.Places;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** Trade: what is on the counter and what the player takes (D67). */
public final class ShopPayloads {
    private ShopPayloads() {}

    /**
     * Something to buy. {@code left}: how many times more, -1 without a limit.
     *
     * @param also what else it costs, so many as are in the stack
     */
    public record Ware(ItemStack item, int count, ItemStack pay, int price, int left, ItemStack also) {
        static final StreamCodec<RegistryFriendlyByteBuf, Ware> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC,
                Ware::item,
                ByteBufCodecs.VAR_INT,
                Ware::count,
                ItemStack.STREAM_CODEC,
                Ware::pay,
                ByteBufCodecs.VAR_INT,
                Ware::price,
                ByteBufCodecs.INT,
                Ware::left,
                ItemStack.OPTIONAL_STREAM_CODEC,
                Ware::also,
                Ware::new);
    }

    /**
     * Why the prices are not the usual ones: what those the trader belongs to think of the player (D281).
     *
     * @param prices in hundredths of the usual ones
     */
    public record Why(String folk, String step, int prices) {
        public static final Why NOTHING = new Why("", "", 100);
        static final StreamCodec<RegistryFriendlyByteBuf, Why> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Why::folk, ByteBufCodecs.STRING_UTF8, Why::step, ByteBufCodecs.VAR_INT, Why::prices, Why::new);
    }

    /** @param id the number of the body or the character, "" for nobody */
    public record Trader(String id, Why why) {
        static final StreamCodec<RegistryFriendlyByteBuf, Trader> CODEC =
                StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Trader::id, Why.CODEC, Trader::why, Trader::new);
    }

    /**
     * A shop (D67); the same token again after something was bought.
     *
     * @param corner blocks the author has built, "" for the place of the look; only told when it opens
     * @param trader who trades there, "" for nobody; a villager is "@" and the number of the body
     */
    public record Shop(int token, String text, Places.ShopLook look, String corner, Trader trader, List<Ware> goods)
            implements CustomPacketPayload {
        public Shop(int token, String text, Places.ShopLook look, String corner, String who, List<Ware> goods) {
            this(token, text, look, corner, new Trader(who, Why.NOTHING), goods);
        }

        public String who() {
            return trader.id;
        }

        public static final Type<Shop> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "shop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Shop> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                Shop::token,
                ByteBufCodecs.STRING_UTF8,
                Shop::text,
                NeoForgeStreamCodecs.enumCodec(Places.ShopLook.class),
                Shop::look,
                ByteBufCodecs.stringUtf8(1 << 18),
                Shop::corner,
                Trader.CODEC,
                Shop::trader,
                Ware.CODEC.apply(ByteBufCodecs.list(64)),
                Shop::goods,
                Shop::new);

        @Override
        public Type<Shop> type() {
            return TYPE;
        }
    }

    /** Client to server: the player buys this, a villager sells up to so many at once; -1: they leave. */
    public record Buy(int token, int index, int many) implements CustomPacketPayload {
        public static final Type<Buy> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "buy"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Buy> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT,
                        Buy::token,
                        ByteBufCodecs.VAR_INT,
                        Buy::index,
                        ByteBufCodecs.VAR_INT,
                        Buy::many,
                        Buy::new)
                .cast();

        @Override
        public Type<Buy> type() {
            return TYPE;
        }
    }
}
