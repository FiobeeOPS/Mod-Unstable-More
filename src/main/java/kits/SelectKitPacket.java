package kits;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record SelectKitPacket(String kitId) implements CustomPacketPayload {
    public static final Type<SelectKitPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("unstablesmpkits", "select"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SelectKitPacket> CODEC =
        StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SelectKitPacket::kitId, SelectKitPacket::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
