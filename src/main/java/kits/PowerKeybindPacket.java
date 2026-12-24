package kits;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record PowerKeybindPacket(int slot) implements CustomPacketPayload {
    public static final Type<PowerKeybindPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("unstablesmpkits", "power"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PowerKeybindPacket> CODEC =
        StreamCodec.composite(ByteBufCodecs.VAR_INT, PowerKeybindPacket::slot, PowerKeybindPacket::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
