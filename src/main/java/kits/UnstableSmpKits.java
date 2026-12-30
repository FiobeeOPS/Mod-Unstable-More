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
        PayloadTypeRegistry.serverboundPlay().register(SelectKitPacket.TYPE, SelectKitPacket.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenMenuPacket.TYPE, OpenMenuPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SelectKitPacket.TYPE,
            (packet, context) -> KitManager.equip(context.player(), packet.kitId()));
        PowerManager.init();
        Destroyer.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            dispatcher.register(Commands.literal("unstablegui").executes(c -> {
                ServerPlayNetworking.send(c.getSource().getPlayerOrException(), new OpenMenuPacket("")); return 1; }));
            var root = Commands.literal("unstablekit");
            for (var kit : Kits.ALL)
                root.then(Commands.literal(kit.id()).executes(c -> {
                    KitManager.equip(c.getSource().getPlayerOrException(), kit.id()); return 1; }));
            root.then(Commands.literal("reset").executes(c -> {
                KitManager.reset(c.getSource().getPlayerOrException()); return 1; }));
            dispatcher.register(root);
            dispatcher.register(Commands.literal("unstablereset").executes(c -> {
                KitManager.reset(c.getSource().getPlayerOrException()); return 1; }));
        });
    }
}
