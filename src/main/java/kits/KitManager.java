package kits;

import net.minecraft.server.level.ServerPlayer;

public final class KitManager {
    // No blast_protection, so wind charges launch normally
    private static final String BASE = "protection:4,fire_protection:4,projectile_protection:4,unbreaking:3,mending:1,thorns:3";
    private static final String KEEP = ",unbreaking:3,mending:1";

    static void run(ServerPlayer p, String command) {
        var server = p.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
            "execute as " + p.getStringUUID() + " at @s run " + command);
    }

    public static void reset(ServerPlayer p) {
        PowerManager.clear(p);
        run(p, "clear @s");
        run(p, "effect clear @s");
    }

    public static void equip(ServerPlayer p, String id) {
        if (id.equals("reset")) { reset(p); return; }
        var kit = Kits.ALL.stream().filter(k -> k.id().equals(id)).findFirst().orElse(null);
        if (kit == null) return;
        reset(p);
        boolean maceUser = id.equals("wemmbu") || id.equals("ashswagg") || id.equals("shoebilly");
        String[] trims = kit.trims().split(" ");
        String[] slots = {"head", "chest", "legs", "feet"};
        String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
        String[] extra = {",respiration:3,aqua_affinity:1", "", ",swift_sneak:3", ",feather_falling:4,depth_strider:3,soul_speed:3"};
        for (int i = 0; i < 4; i++) {
            String[] t = trims[i].split(":");
            run(p, "item replace entity @s armor." + slots[i] + " with netherite_" + pieces[i] + "[enchantments={" + BASE
                + (maceUser ? "" : ",blast_protection:4") + extra[i] + "},trim={pattern:'" + t[0] + "',material:'" + t[1] + "'}]");
        }
        for (String entry : kit.items()) {
            var m = entry.matches("\\d+\\*.*") ? entry.split("\\*", 2) : new String[]{"1", entry};
            int count = Integer.parseInt(m[0]);
            // potions do not stack, so give them one at a time
            if (m[1].startsWith("potion")) for (int i = 0; i < count; i++) run(p, "give @s " + m[1] + " 1");
            else run(p, "give @s " + m[1] + " " + count);
        }
        PowerManager.setKit(p, id);
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(kit.name() + " equipped"));
        run(p, "playsound minecraft:entity.player.levelup player @s");
    }
}
