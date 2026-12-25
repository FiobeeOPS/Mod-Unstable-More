package kits;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class KitSelectorScreen extends Screen {
    public KitSelectorScreen() { super(Component.literal("Unstable SMP Kit Selector")); }

    private static final String[] INFO = {
        "R Sky-Curve  G Launch  V Resonance  X Overdrive  Z Orbital", "R Cart Combo  G Dome  V Spear Dash  X Overdrive  Z God Mode",
        "R Skull Storm  G Swap  V Null Army  X Lag  Z Server Crash", "R Guards  G Escape  V Rally  X Decoy  Z Legion",
        "R Lunge  G Domain  V Totem Breaker  X Sweep  Z Reign", "R Smoke  G Ambush  V Cage  X Contract  Z Execution",
        "R Skewer  G Barrage  V Fire Slash  X Vault  Z Astral", "R Snipe  G Shotgun  V Rail Dash  X Detonate  Z Network",
        "R Slipstream  G Updraft  V Dive  X Rebound  Z Tempest"};
    private int index;

    @Override protected void init() {
        var kit = Kits.ALL.get(index);
        addRenderableWidget(new StringWidget(width / 2 - 100, 20, 200, 12, title, font));
        addRenderableWidget(Button.builder(Component.literal(kit.name() + " - " + kit.role()).withColor(kit.color()), b -> pick(kit.id()))
            .bounds(width / 2 - 90, 60, 180, 40).tooltip(Tooltip.create(Component.literal(INFO[index] + "\nTrims: " + kit.trims()))).build());
        addRenderableWidget(Button.builder(Component.literal("<"), b -> slide(-1)).bounds(width / 2 - 120, 70, 24, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> slide(1)).bounds(width / 2 + 96, 70, 24, 20).build());
        addRenderableWidget(new StringWidget(width / 2 - 160, 110, 320, 12, Component.literal(INFO[index]), font));
        addRenderableWidget(Button.builder(Component.literal("Clear / Reset"), b -> pick("reset"))
            .bounds(width / 2 - 70, 140, 140, 20).build());
    }

    private void slide(int step) {
        index = Math.floorMod(index + step, Kits.ALL.size());
        rebuildWidgets();
    }

    private void pick(String id) {
        ClientPlayNetworking.send(new SelectKitPacket(id));
        onClose();
    }
}
