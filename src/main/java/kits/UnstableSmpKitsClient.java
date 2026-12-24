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
        int[] codes = {InputConstants.KEY_R, InputConstants.KEY_G, InputConstants.KEY_V, InputConstants.KEY_X};
        KeyMapping[] keys = new KeyMapping[4];
        for (int i = 0; i < 4; i++)
            keys[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.unstablesmpkits." + i, codes[i], category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (int i = 0; i < 4; i++)
                while (keys[i].consumeClick())
                    if (client.player != null) ClientPlayNetworking.send(new PowerKeybindPacket(i));
        });
    }
}
