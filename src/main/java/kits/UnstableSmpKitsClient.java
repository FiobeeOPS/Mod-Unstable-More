package kits;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class UnstableSmpKitsClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("unstablesmpkits", "powers"));
        int[] codes = {InputConstants.KEY_R, InputConstants.KEY_G, InputConstants.KEY_V, InputConstants.KEY_X, InputConstants.KEY_Z};
        var menu = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.unstablesmpkits.menu", InputConstants.KEY_K, category));
        ClientPlayNetworking.registerGlobalReceiver(OpenMenuPacket.TYPE,
            (packet, context) -> context.client().gui.setScreen(new KitSelectorScreen()));
        boolean[] held = {false, false};
        var doomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.unstablesmpkits.destroyer", InputConstants.KEY_N, category));
        var superKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.unstablesmpkits.super", InputConstants.KEY_Y, category));
        KeyMapping[] keys = new KeyMapping[5];
        for (int i = 0; i < 5; i++)
            keys[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.unstablesmpkits." + i, codes[i], category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (int i = 0; i < 5; i++)
                while (keys[i].consumeClick())
                    if (client.player != null && !(superKey.isDown() && (i == 3 || i == 4)))
                        ClientPlayNetworking.send(new PowerKeybindPacket(i));
            while (menu.consumeClick()) client.gui.setScreen(new KitSelectorScreen());
            // Super-Ultimate: hold Y, then X and Z
            boolean combo = superKey.isDown() && keys[3].isDown() && keys[4].isDown();
            if (combo && !held[1] && client.player != null) ClientPlayNetworking.send(new PowerKeybindPacket(6));
            held[1] = combo;
            // Civilization Destroyer: sneak + N
            while (doomKey.consumeClick())
                if (client.player != null && client.player.isShiftKeyDown()) ClientPlayNetworking.send(new PowerKeybindPacket(7));
            // Click Aura: a fresh attack press while airborne
            boolean down = client.options.keyAttack.isDown();
            if (down && !held[0] && client.player != null)
                ClientPlayNetworking.send(new PowerKeybindPacket(5));
            held[0] = down;
        });
    }
}
