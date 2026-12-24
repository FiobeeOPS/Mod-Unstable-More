package kits;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record OpenMenuPacket(String kitId) implements CustomPacketPayload {
    public static final Type<OpenMenuPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("unstablesmpkits", "open"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenMenuPacket> CODEC =
        StreamCodec.composite(ByteBufCodecs.STRING_UTF8, OpenMenuPacket::kitId, OpenMenuPacket::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
