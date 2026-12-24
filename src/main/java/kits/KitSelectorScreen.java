package kits;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class KitSelectorScreen extends Screen {
    public KitSelectorScreen() { super(Component.literal("Unstable SMP Kit Selector")); }

    @Override protected void init() {
        addRenderableWidget(new StringWidget(width / 2 - 100, 12, 200, 12, title, font));
        int w = Math.min(108, width / 4);
        for (int i = 0; i < Kits.ALL.size(); i++) {
            var kit = Kits.ALL.get(i);
            // row 1: the four protagonists, then side characters
            int row = i < 4 ? 0 : 1 + (i - 4) / 4;
            int inRow = row == 2 ? 3 : 4;
            int col = i < 4 ? i : (i - 4) % 4;
            int x = width / 2 - inRow * w / 2 + col * w;
            int y = 34 + row * 34 + (row > 0 ? 10 : 0);
            String tip = kit.role() + "\nTrims: " + kit.trims().replace(" ", ", ")
                + (kit.id().equals("wemmbu")
                    ? "\nMaces, swords, Nuke and Stab rods\nR Orbital, G Sky-Launch, V Time-Warp, X Blink, Z Apocalypse"
                      + "\nPassives: Gravity Slam, Momentum, Artillery Immunity"
                    : "\nR, G, V, X powers and Z ultimate");
            addRenderableWidget(Button.builder(Component.literal(kit.name()).withColor(kit.color()), b -> pick(kit.id()))
                .bounds(x + 2, y, w - 4, 28).tooltip(Tooltip.create(Component.literal(tip))).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Clear Powers / Reset"), b -> pick("reset"))
            .bounds(width / 2 - 80, 152, 160, 20).build());
    }

    private void pick(String id) {
        ClientPlayNetworking.send(new SelectKitPacket(id));
        onClose();
    }
}
