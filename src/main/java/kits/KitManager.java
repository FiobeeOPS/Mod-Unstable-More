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
            String trim = t.length < 2 ? "" : ",trim={pattern:'" + t[0] + "',material:'" + t[1] + "'}";
            run(p, "item replace entity @s armor." + slots[i] + " with netherite_" + pieces[i] + "[enchantments={" + BASE
                + (maceUser ? "" : ",blast_protection:4") + extra[i] + "}" + trim + "]");
        }
        run(p, "give @s elytra[enchantments={unbreaking:3,mending:1}] 1");
        run(p, "give @s firework_rocket[fireworks={flight_duration:3}] 320");
        for (String entry : kit.items()) {
            var m = entry.matches("\\d+\\*.*") ? entry.split("\\*", 2) : new String[]{"1", entry};
            int count = Integer.parseInt(m[0]);
            // potions do not stack, so give them one at a time
            // stack potions and carts so the full counts fit
            if (m[1].startsWith("splash_potion")) run(p, "give @s " + m[1].substring(0, m[1].length() - 1) + ",max_stack_size=" + count + "] " + count);
            else if (m[1].equals("tnt_minecart")) run(p, "give @s tnt_minecart[max_stack_size=64] " + count);
            else run(p, "give @s " + m[1] + " " + count);
        }
        run(p, "give @s nether_star[custom_data={us_rod:'selector'},custom_name='Unstable Kit Selector'] 1");
        PowerManager.setKit(p, id);
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(kit.name() + " equipped"));
        run(p, "playsound minecraft:entity.player.levelup player @s");
    }
}
