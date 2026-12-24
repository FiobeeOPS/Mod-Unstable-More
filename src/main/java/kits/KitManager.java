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

    private static void armor(ServerPlayer p, String slot, String piece, String trim, String extra) {
        run(p, "item replace entity @s armor." + slot + " with netherite_" + piece + "[enchantments={" + BASE + extra
            + "},trim={pattern:\"" + trim + "\",material:\"amethyst\"}]");
    }

    private static void give(ServerPlayer p, String item, int count) { run(p, "give @s " + item + " " + count); }

    public static void wemmbu(ServerPlayer p) {
        reset(p);
        armor(p, "head", "helmet", "sentry", ",respiration:3,aqua_affinity:1");
        armor(p, "chest", "chestplate", "rib", "");
        armor(p, "legs", "leggings", "spire", ",swift_sneak:3");
        armor(p, "feet", "boots", "snout", ",feather_falling:4,depth_strider:3,soul_speed:3");
        give(p, "mace[enchantments={density:5,wind_burst:3,fire_aspect:2" + KEEP + "},custom_name=\"Burst\"]", 1);
        give(p, "mace[enchantments={breach:4,wind_burst:3,fire_aspect:2" + KEEP + "},custom_name=\"Shredder\"]", 1);
        for (int i = 0; i < 2; i++)
            give(p, "netherite_sword[enchantments={sharpness:5,sweeping_edge:3,knockback:2,fire_aspect:2" + KEEP + "}]", 1);
        for (String rod : new String[]{"nuke", "stab"})
            give(p, "fishing_rod[unbreakable={},custom_data={us_rod:\"" + rod + "\"},custom_name=\""
                + (rod.equals("nuke") ? "Nuke Shot" : "Stab Shot") + "\"]", 1);
        give(p, "totem_of_undying", 5);
        give(p, "golden_apple", 192);
        give(p, "wind_charge", 320);
        give(p, "firework_rocket[fireworks={flight_duration:2}]", 64);
        for (int i = 0; i < 3; i++) {
            give(p, "potion[potion_contents={potion:\"strong_strength\"}]", 1);
            give(p, "potion[potion_contents={potion:\"long_fire_resistance\"}]", 1);
        }
        give(p, "elytra[enchantments={unbreaking:3,mending:1}]", 1);
        PowerManager.setKit(p);
    }
}
