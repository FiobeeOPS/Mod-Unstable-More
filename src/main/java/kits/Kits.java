package kits;

import java.util.List;

public final class Kits {
    public record Kit(String id, String name, String role, int color, String trims, List<String> items) {}

    private static final String SW = "netherite_sword[enchantments={sharpness:5,sweeping_edge:3,knockback:2,fire_aspect:2,unbreaking:3,mending:1}]";
    private static final String AXE = "netherite_axe[enchantments={sharpness:5,efficiency:5,unbreaking:3,mending:1}]";
    private static final String SHIELD = "shield[enchantments={unbreaking:3,mending:1}]";
    private static final String BOW = "bow[enchantments={power:5,punch:2,flame:1,infinity:1,unbreaking:3}]";
    private static final String ELYTRA = "elytra[enchantments={unbreaking:3,mending:1}]";
    private static final String STR = "3*potion[potion_contents={potion:'strong_strength'}]";
    private static final String SPD = "3*potion[potion_contents={potion:'strong_swiftness'}]";
    private static final String FIRE = "3*potion[potion_contents={potion:'long_fire_resistance'}]";
    private static final String GAP = "192*golden_apple", PEARL = "64*ender_pearl", ARROW = "64*arrow";

    private static String mace(String e, String name) {
        return "mace[enchantments={" + e + ",unbreaking:3,mending:1},custom_name='" + name + "']";
    }
    private static String rod(String id, String name) {
        return "fishing_rod[unbreakable={},custom_data={us_rod:'" + id + "'},custom_name='" + name + "']";
    }
    private static Kit kit(String id, String name, String role, int color, String trims, String... items) {
        return new Kit(id, name, role, color, trims, List.of(items));
    }

    // trims: helmet, chestplate, leggings, boots as pattern:material
    public static final List<Kit> ALL = List.of(
        kit("wemmbu", "Wemmbu", "Aerial Heavy", 0xB266FF, "sentry:amethyst rib:amethyst spire:amethyst snout:amethyst",
            mace("density:5,wind_burst:3,fire_aspect:2", "Burst"), mace("breach:4,wind_burst:3,fire_aspect:2", "Shredder"),
            SW, SW, rod("nuke", "Nuke Shot"), rod("stab", "Stab Shot"), "5*totem_of_undying", GAP, "320*wind_charge",
            "64*firework_rocket[fireworks={flight_duration:2}]", STR, FIRE, ELYTRA),
        kit("flame", "FlameFrags", "Rushdown Duelist", 0xFFAA00, "rib:redstone rib:redstone rib:copper rib:copper",
            SW, AXE, SHIELD, rod("wolf", "Wolf-Shot"), "5*totem_of_undying", GAP, PEARL, "64*cobweb", STR, SPD, FIRE),
        kit("spoke", "SpokeIsHere", "Exploiter", 0xFF3333, "silence:redstone flow:redstone silence:redstone flow:redstone",
            "netherite_sword[enchantments={sharpness:7,sweeping_edge:3,knockback:2,fire_aspect:2,unbreaking:3,mending:1}]",
            "crossbow[enchantments={multishot:1,quick_charge:3,unbreaking:3,mending:1}]",
            "64*tipped_arrow[potion_contents={potion:'strong_harming'}]", "5*totem_of_undying", GAP, PEARL, "64*obsidian",
            "64*tnt", "flint_and_steel", rod("skull", "Wither Skull Launcher"), rod("null", "Totem of Null"), "3*potion[potion_contents={potion:'long_invisibility'}]", STR, FIRE),
        kit("parrot", "ParrotX2", "Royal Commander", 0x55CCFF, "vex:gold eye:emerald tide:emerald dune:gold",
            SW, AXE, BOW, rod("horn", "Commander's Horn"), "64*spectral_arrow", SHIELD, "8*totem_of_undying", GAP, "16*enchanted_golden_apple",
            "4*tnt_minecart", "64*rail", PEARL, "water_bucket", "potion[potion_contents={potion:'strong_turtle_master'}]",
            "potion[potion_contents={potion:'strong_healing'}]", STR, FIRE),
        kit("clown", "ClownPierce", "Executioner", 0xCC0000, "snout:redstone silence:redstone rib:redstone tide:redstone",
            SW, AXE, "crossbow[enchantments={quick_charge:3,piercing:4}]", ARROW, "6*totem_of_undying", GAP, PEARL, STR, SPD, FIRE),
        kit("zam", "PrinceZam", "Juggernaut", 0xFFD700, "silence:gold eye:diamond silence:gold eye:diamond",
            SW, AXE, SHIELD, "6*totem_of_undying", GAP, "16*enchanted_golden_apple", PEARL,
            "3*potion[potion_contents={potion:'strong_turtle_master'}]", STR, FIRE),
        kit("ashswagg", "Ashswagg", "Assassin", 0x999999, "silence:netherite rib:quartz silence:netherite rib:quartz",
            SW, mace("breach:4,wind_burst:2", "Light Mace"), "5*totem_of_undying", GAP, "192*wind_charge", PEARL,
            "6*potion[potion_contents={potion:'long_invisibility'}]", SPD, STR),
        kit("manepear", "ManePear", "Spear Master", 0x33CC66, "rib:resin eye:resin rib:resin sentry:resin",
            "netherite_spear[enchantments={sharpness:5,impaling:5,unbreaking:3,mending:1},custom_name='Spear']",
            "trident[enchantments={loyalty:3,impaling:5,channeling:1,unbreaking:3}]", SW, "5*totem_of_undying", GAP, PEARL, STR, SPD, FIRE),
        kit("lettuce", "LettuceK", "Trickster", 0x99FF33, "coast:quartz eye:gold dune:gold sentry:quartz",
            SW, AXE, "crossbow[enchantments={multishot:1,quick_charge:3}]", "64*tipped_arrow[potion_contents={potion:'poison'}]",
            "6*totem_of_undying", GAP, "192*wind_charge", PEARL, "64*cobweb", SPD,
            "3*potion[potion_contents={potion:'strong_leaping'}]", FIRE),
        kit("theo", "TheobaldTheBird", "Minecart PvP", 0x88DDFF, "coast:diamond coast:gold coast:diamond coast:gold",
            SW, BOW, rod("cart", "Minecart Launcher"), "crossbow[enchantments={quick_charge:3,multishot:1,piercing:4}]", ARROW, "4*tnt_minecart", "64*rail",
            "6*totem_of_undying", GAP, PEARL, "water_bucket", SHIELD, STR, FIRE, SPD),
        kit("shoebilly", "ShoeBilly", "Sky Sniper", 0x5577FF, "sentry:quartz coast:quartz coast:quartz coast:quartz",
            BOW, ARROW, mace("density:4,wind_burst:3", "Mace"), SW, "5*totem_of_undying", GAP, "320*wind_charge",
            "128*firework_rocket[fireworks={flight_duration:2}]", PEARL, STR,
            "3*potion[potion_contents={potion:'long_slow_falling'}]", ELYTRA));
}
