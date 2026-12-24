package kits;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;

public class UnstableSmpKits implements ModInitializer {
    @Override public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(PowerKeybindPacket.TYPE, PowerKeybindPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PowerKeybindPacket.TYPE,
            (packet, context) -> PowerManager.activate(context.player(), packet.slot()));
        PowerManager.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) ->
            dispatcher.register(Commands.literal("unstablekit")
                .then(Commands.literal("wemmbu").executes(c -> {
                    KitManager.wemmbu(c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("reset").executes(c -> {
                    KitManager.reset(c.getSource().getPlayerOrException()); return 1; }))));
    }
}
