package kits;

import static kits.PowerManager.*;

import java.util.*;
import java.util.function.Consumer;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// R/G/V/X/Z (slots 0-4) for every character except Wemmbu
final class Powers {
    static void fx(LivingEntity e, Holder<MobEffect> effect, int seconds, int amp) {
        e.addEffect(new MobEffectInstance(effect, seconds * 20, amp));
    }
    static void hurt(ServerPlayer p, LivingEntity e, float amount) {
        ServerLevel w = (ServerLevel) p.level();
        e.hurtServer(w, w.damageSources().indirectMagic(p, p), amount);
    }
    static Vec3 aim(ServerPlayer p) { return p.pick(60, 1f, false).getLocation(); }
    static void on(ServerPlayer p, Consumer<LivingEntity> action) { nearest(p, 32).ifPresent(action); }
    static void each(ServerPlayer p, double r, Consumer<LivingEntity> action) { near(p, p.position(), r).forEach(action); }
    static String xyz(Vec3 v) { return String.format(Locale.ROOT, "%.2f %.2f %.2f", v.x, v.y, v.z); }
    static void summon(ServerPlayer p, String type, Vec3 at, String nbt) {
        KitManager.run(p, "summon " + type + " " + xyz(at) + " " + nbt);
    }
    static Vec3 ring(Vec3 c, int i, int n, double r) {
        double a = i * Math.PI * 2 / n;
        return c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }
    static Vec3 flat(ServerPlayer p) {
        Vec3 l = p.getLookAngle();
        return new Vec3(l.x, 0, l.z).normalize();
    }
    static void dash(ServerPlayer p, double power, double up) { launch(p, p, flat(p).scale(power).add(0, up, 0)); }
    static void blink(ServerPlayer p, Vec3 to) { p.teleportTo(to.x, to.y, to.z); }
    static void block(ServerPlayer p, Vec3 at, String id) { KitManager.run(p, "setblock " + xyz(at) + " " + id + " keep"); }

    // Friendly mobs: PowerManager steers any mob named "<player>'s ..." and removes it on expiry
    static void minions(ServerPlayer p, String type, String title, Vec3 c, int n, int seconds, int power) {
        String name = p.getScoreboardName() + "'s " + title;
        String gear = !type.equals("husk") ? "" : ",equipment:{head:{id:\"netherite_helmet\"},chest:{id:\"netherite_chestplate\"},"
            + "legs:{id:\"netherite_leggings\"},feet:{id:\"netherite_boots\"},mainhand:{id:\"netherite_sword\",components:{\"enchantments\":{sharpness:5}}}},"
            + "drop_chances:{head:0f,chest:0f,legs:0f,feet:0f,mainhand:0f}";
        for (int i = 0; i < n; i++)
            summon(p, type, ring(c, i, n, 3), "{CustomName:\"" + name + "\",PersistenceRequired:1b" + gear + ","
                + "active_effects:[{id:\"strength\",amplifier:" + power + ",duration:" + seconds * 20 + "},"
                + "{id:\"speed\",amplifier:1,duration:" + seconds * 20 + "},{id:\"fire_resistance\",duration:9999}]}");
        later(seconds * 20, () -> KitManager.run(p, "kill @e[name=\"" + name + "\",distance=..128]"));
    }
    static void skulls(ServerPlayer p, Vec3 c, int n, double r) {
        for (int i = 0; i < n; i++)
            later(i * 2, () -> summon(p, "wither_skull", ring(c, (int) (Math.random() * 16), 16, Math.random() * r).add(0, 14, 0),
                "{dangerous:1b,acceleration_power:0.1d,Motion:[0.0,-1.0,0.0]}"));
    }
    static void carts(ServerPlayer p, Vec3 at, int n) {
        block(p, at, "rail");
        for (int i = 0; i < n; i++) summon(p, "tnt_minecart", at.add(0, i * 0.2, 0), "{fuse:15}");
    }
    static void rain(ServerPlayer p, Vec3 c, int n, double r, String type) {
        for (int i = 0; i < n; i++)
            summon(p, type, ring(c, i, n, r * (i % 4) / 4.0).add(0, 15, 0), "{Motion:[0.0,-2.5,0.0],PierceLevel:4b,Glowing:1b}");
    }
    static void strip(LivingEntity e) {
        for (var i : new ArrayList<>(e.getActiveEffects()))
            if (i.getEffect().value().isBeneficial()) e.removeEffect(i.getEffect());
    }
    static void allies(ServerPlayer p, double r, Consumer<LivingEntity> action) {
        action.accept(p);
        for (ServerPlayer o : ((ServerLevel) p.level()).players())
            if (o != p && o.isAlliedTo(p) && o.distanceTo(p) <= r) action.accept(o);
    }

    static void vfx(ServerPlayer p, Vec3 at, double spread, int count, String... types) {
        for (String t : types) particles(p, "minecraft:" + t, at, spread, spread / 2, count * 2);
    }
    static void slash(ServerPlayer p, double range, double cone, float damage) {
        vfx(p, p.getEyePosition().add(p.getLookAngle().scale(2)), 1.5, 8, "sweep_attack", "crit", "electric_spark");
        each(p, range, e -> { if (e.position().subtract(p.position()).normalize().dot(flat(p)) > cone) { e.stopUsingItem(); hurt(p, e, damage); } });
    }
    static void blast(ServerPlayer p, LivingEntity e) {
        vfx(p, e.position(), 0.5, 2, "explosion_emitter", "crimson_spore");
        later(11, () -> hurt(p, e, 6));
    }
    static void smash(ServerPlayer p, State s, LivingEntity e) {
        float power = (float) Math.min(40, 8 + p.fallDistance * 2);
        e.stopUsingItem();
        p.attack(e);
        later(11, () -> hurt(p, e, power));
        for (LivingEntity o : near(p, e.position(), s.resonance > 0 ? 10 : 4))
            launch(p, o, o.position().subtract(p.position()).normalize().scale(1.2).add(0, 0.6, 0));
        if (s.resonance > 0) for (LivingEntity o : near(p, e.position(), 10)) hurt(p, o, power / 2);
        vfx(p, e.position(), 2, 30, "gust_emitter_large", "crit", "enchanted_hit", "cloud");
        KitManager.run(p, "playsound minecraft:item.mace.smash_ground_heavy player @a ~ ~ ~ 2 1");
        if (s.kit.equals("shoebilly")) { launch(p, p, new Vec3(0, 1.6, 0)); later(12, p::startFallFlying); }
    }

    static void use(ServerPlayer p, State s, int slot) {
        String[] theme = switch (s.kit) {
            case "wemmbu" -> new String[]{"end_rod", "witch", "portal", "firework"};
            case "flame" -> new String[]{"flame", "lava", "small_flame"};
            case "spoke" -> new String[]{"squid_ink", "sculk_soul", "reverse_portal"};
            case "parrot" -> new String[]{"totem_of_undying", "firework", "end_rod"};
            case "clown" -> new String[]{"crimson_spore", "soul_fire_flame", "lava"};
            case "ashswagg" -> new String[]{"large_smoke", "white_ash", "witch"};
            case "manepear" -> new String[]{"end_rod", "wax_on", "crit"};
            case "theo" -> new String[]{"electric_spark", "firework", "cloud"};
            default -> new String[]{"cloud", "snowflake", "end_rod"};
        };
        vfx(p, p.position().add(0, 1, 0), 1.2, 40, theme);
        switch (s.kit) {
            case "wemmbu" -> { switch (slot) {
                case 0 -> { dash(p, 1.6, 0.9); later(8, () -> dash(p, 0.8, 0.9)); }
                case 1 -> launch(p, p, new Vec3(0, 2.4, 0));
                case 2 -> s.resonance = 6000;
                case 3 -> { s.overdrive = 1200; p.getAbilities().mayfly = true; p.onUpdateAbilities(); fx(p, MobEffects.HASTE, 60, 9); }
                case 4 -> { // True Orbital Cannon: 20 s sustained beam
                    Vec3 hit = aim(p);
                    Vec3 lock = nearest(p, 32).map(e -> e.position()).orElse(null);
                    addBeam(p, s, hit);
                    if (lock != null && lock.distanceTo(hit) > 20) addBeam(p, s, lock);
                    KitManager.run(p, "playsound minecraft:block.beacon.activate master @a ~ ~ ~ 4 0.5");
                }
            } }
            case "flame" -> { switch (slot) {
                case 0 -> on(p, t -> { carts(p, t.position(), 3);
                    later(4, () -> summon(p, "arrow", t.position().add(0, 3, 0), "{Fire:100s,Motion:[0.0,-2.0,0.0]}")); });
                case 1 -> raiseDome(p, s);
                case 2 -> spearDash(p);
                case 3 -> { s.lifesteal = 400; fx(p, MobEffects.STRENGTH, 20, 2); fx(p, MobEffects.SPEED, 20, 2); fx(p, MobEffects.RESISTANCE, 20, 3); fx(p, MobEffects.FIRE_RESISTANCE, 20, 0); }
                case 4 -> { s.god = 600; p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(40); p.heal(40);
                    fx(p, MobEffects.SPEED, 30, 2); fx(p, MobEffects.STRENGTH, 30, 9); fx(p, MobEffects.RESISTANCE, 30, 49);
                    minions(p, "wolf", "Alpha", p.position(), 30, 30, 9); }
            } }
            case "spoke" -> { switch (slot) {
                case 0 -> { Vec3 c = aim(p); for (int i = 0; i < 10; i++) later(i * 20, () -> skulls(p, c, 8, 15)); }
                case 1 -> on(p, t -> { Vec3 a = p.position(), b = t.position(); blink(p, b); t.teleportTo(a.x, a.y, a.z); });
                case 2 -> minions(p, "husk", "Null", p.position(), 10, 60, 1);
                case 3 -> each(p, 12, e -> { fx(e, MobEffects.SLOWNESS, 6, 4); fx(e, MobEffects.BLINDNESS, 6, 0); });
                case 4 -> { minions(p, "husk", "Null", p.position(), 25, 60, 1); skulls(p, p.position(), 40, 20); fx(p, MobEffects.INVISIBILITY, 60, 0);
                    each(p, 25, e -> { fx(e, MobEffects.BLINDNESS, 4, 0); fx(e, MobEffects.SLOWNESS, 4, 4); fx(e, MobEffects.WITHER, 4, 2); }); }
            } }
            case "parrot" -> { switch (slot) {
                case 0 -> minions(p, "husk", "Royal Guard", p.position(), 6, 20, 2);
                case 1 -> { p.removeEffect(MobEffects.SLOWNESS); KitManager.run(p, "fill ~-2 ~ ~-2 ~2 ~2 ~2 air replace cobweb");
                    fx(p, MobEffects.SPEED, 5, 2); fx(p, MobEffects.INVISIBILITY, 5, 0); }
                case 2 -> allies(p, 8, a -> { a.removeAllEffects(); fx(a, MobEffects.REGENERATION, 6, 2); fx(a, MobEffects.RESISTANCE, 6, 1); });
                case 3 -> { minions(p, "husk", "Decoy", p.position(), 1, 20, 2); blink(p, p.position().subtract(flat(p).scale(15))); }
                case 4 -> { minions(p, "husk", "Royal Guard", p.position(), 10, 20, 2); on(p, t -> carts(p, t.position(), 12)); each(p, 20, Powers::strip);
                    allies(p, 20, a -> { fx(a, MobEffects.REGENERATION, 8, 3); fx(a, MobEffects.RESISTANCE, 8, 2); fx(a, MobEffects.ABSORPTION, 8, 3); }); }
            } }
            case "clown" -> { switch (slot) {
                case 0 -> { dash(p, 2.0, 0.2); each(p, 6, e -> { e.stopUsingItem(); hurt(p, e, e.getHealth() < e.getMaxHealth() * 0.4f ? 16 : 10); }); }
                case 1 -> { s.arena = p.position(); s.arenaRadius = 12; s.arenaTicks = 200; fx(p, MobEffects.FIRE_RESISTANCE, 10, 0); fx(p, MobEffects.STRENGTH, 10, 1); }
                case 2 -> s.breaker = true;
                case 3 -> slash(p, 7, 0.0, 14);
                case 4 -> { s.reign = 240; s.arena = p.position(); s.arenaRadius = 20; s.arenaTicks = 100;
                    fx(p, MobEffects.HASTE, 12, 4); fx(p, MobEffects.STRENGTH, 12, 3); fx(p, MobEffects.SPEED, 12, 2); }
            } }
            case "ashswagg" -> { switch (slot) {
                case 0 -> { Vec3 c = p.position(); fx(p, MobEffects.INVISIBILITY, 20, 0); fx(p, MobEffects.SPEED, 20, 2);
                    for (int i = 0; i < 40; i++) later(i * 10, () -> { vfx(p, c.add(0, 1, 0), 6, 60, "large_smoke", "campfire_cosy_smoke");
                        for (LivingEntity e : near(p, c, 10)) { fx(e, MobEffects.BLINDNESS, 2, 0); fx(e, MobEffects.DARKNESS, 2, 0); } }); }
                case 1 -> on(p, t -> minions(p, "husk", "Assassin", t.position(), 5, 12, 1));
                case 2 -> on(p, t -> { Vec3 c = t.position(); fx(t, MobEffects.SLOWNESS, 4, 5);
                    for (int i = 0; i < 8; i++) { Vec3 at = ring(c, i, 8, 1.2); block(p, at, "gold_block");
                        cleanupLater(70, () -> KitManager.run(p, "execute if block " + xyz(at) + " gold_block run setblock " + xyz(at) + " air")); }
                    if (t instanceof ServerPlayer o) o.getCooldowns().addCooldown(new ItemStack(Items.ENDER_PEARL), 70); });
                case 3 -> on(p, t -> { s.marked = t.getUUID(); fx(t, MobEffects.GLOWING, 8, 0); later(160, () -> s.marked = null); });
                case 4 -> { fx(p, MobEffects.INVISIBILITY, 25, 0); fx(p, MobEffects.SPEED, 25, 3); fx(p, MobEffects.STRENGTH, 25, 3); s.execution = 500;
                    each(p, 25, e -> { fx(e, MobEffects.BLINDNESS, 5, 0); fx(e, MobEffects.GLOWING, 8, 0); });
                    on(p, t -> minions(p, "husk", "Assassin", t.position(), 10, 25, 2)); }
            } }
            case "manepear" -> { switch (slot) {
                case 0 -> { dash(p, 2.4, 0.15); for (int i = 1; i <= 10; i++) for (LivingEntity e : near(p, p.position().add(flat(p).scale(i)), 1.5)) {
                    e.stopUsingItem(); hurt(p, e, 14); launch(p, e, flat(p).scale(1.5)); } }
                case 1 -> { for (int i = 0; i < 10; i++) { Vec3 from = ring(p.position().add(0, 2, 0), i, 10, 2.5);
                    later(10 + i * 2, () -> on(p, t -> { Vec3 d = t.getEyePosition().subtract(from).normalize().scale(2.5);
                        summon(p, "trident", from, "{Motion:[" + d.x + "," + d.y + "," + d.z + "]}"); hurt(p, t, 4); })); } }
                case 2 -> { for (int r = 2; r <= 20; r += 2) { int radius = r; later(r / 2, () -> {
                    for (int i = 0; i < 24; i++) vfx(p, ring(p.position().add(0, 1, 0), i, 24, radius), 0.2, 2, "flame", "sweep_attack"); }); }
                    each(p, 20, e -> { e.igniteForSeconds(5); hurt(p, e, 14); fx(e, MobEffects.SLOWNESS, 3, 6); }); }
                case 3 -> dash(p, -1.6, 1.0);
                case 4 -> { Vec3 c = aim(p); launch(p, p, new Vec3(0, 1.8, 0)); fx(p, MobEffects.SLOW_FALLING, 5, 0);
                    for (int i = 0; i < 12; i++) { int n = i; later(15 + i * 3, () -> { Vec3 at = ring(c, n, 12, 6);
                        for (int y = 0; y < 15; y++) vfx(p, at.add(0, y, 0), 0.1, 3, "end_rod");
                        for (LivingEntity e : near(p, c, 6)) { hurt(p, e, 6); fx(e, MobEffects.SLOWNESS, 3, 3); } }); } }
            } }
            case "theo" -> { switch (slot) {
                case 0 -> later(12, () -> { for (int i = 1; i <= 60; i++) { Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(i));
                    vfx(p, at, 0.1, 2, "electric_spark", "end_rod"); for (LivingEntity e : near(p, at, 1.2)) { e.stopUsingItem(); hurt(p, e, 14); } } });
                case 1 -> { for (int i = -1; i <= 1; i++) { Vec3 d = p.getLookAngle().yRot(i * 0.2f).scale(1.6);
                    summon(p, "tnt_minecart", p.getEyePosition().add(d), "{fuse:30,Motion:[" + d.x + "," + d.y + "," + d.z + "]}"); } }
                case 2 -> { dash(p, 2.6, 0.2); for (int i = 0; i < 5; i++) later(i * 2, () -> tnt(p, p.position(), 30)); }
                case 3 -> KitManager.run(p, "execute as @e[type=tnt_minecart,distance=..25] run data merge entity @s {fuse:0}");
                case 4 -> { Vec3 c = aim(p);
                    for (int row = 0; row < 20; row++) { int x = row - 10; later(row, () -> {
                        for (int z = -10; z < 10; z++) {
                            summon(p, "tnt_minecart", c.add(x, 5, z), "{fuse:60}");
                            tnt(p, c.add(x, 10, z), 70);
                            block(p, c.add(x, 0, z), "fire");
                        } }); }
                    fx(p, MobEffects.STRENGTH, 20, 1); fx(p, MobEffects.SPEED, 20, 1); fx(p, MobEffects.RESISTANCE, 20, 1); }
            } }
            case "shoebilly" -> { switch (slot) {
                case 0 -> { if (p.isFallFlying()) { launch(p, p, p.getLookAngle().scale(3)); vfx(p, p.position(), 2, 60, "cloud", "gust");
                    each(p, 8, e -> fx(e, MobEffects.BLINDNESS, 3, 0)); } }
                case 1 -> { each(p, 7, e -> launch(p, e, e.position().subtract(p.position()).normalize().add(0, 0.6, 0))); launch(p, p, new Vec3(0, 2.0, 0)); }
                case 2 -> on(p, t -> { launch(p, p, t.position().subtract(p.position()).normalize().scale(2.5));
                    later(10, () -> each(p, 5, e -> { hurt(p, e, 9); launch(p, e, new Vec3(0, 0.9, 0)); })); });
                case 3 -> { launch(p, p, new Vec3(0, 2.0, 0)); later(12, p::startFallFlying); }
                case 4 -> { s.vortex = 600; p.getAbilities().mayfly = true; p.onUpdateAbilities(); }
            } }
            default -> {}
        }
    }

    // hold the target's totem back for 1.5s, then return it
    static void stashTotem(LivingEntity e) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = e.getItemInHand(hand);
            if (!held.is(Items.TOTEM_OF_UNDYING)) continue;
            ItemStack saved = held.copy();
            e.setItemInHand(hand, ItemStack.EMPTY);
            cleanupLater(30, () -> {
                if (e.getItemInHand(hand).isEmpty()) e.setItemInHand(hand, saved);
                else if (e instanceof ServerPlayer o) o.getInventory().add(saved);
            });
        }
    }

    // True Invisibility: other players receive empty equipment
    static void showGear(ServerPlayer p, boolean hide) {
        List<Pair<EquipmentSlot, ItemStack>> gear = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            gear.add(Pair.of(slot, hide ? ItemStack.EMPTY : p.getItemBySlot(slot).copy()));
        for (ServerPlayer o : ((ServerLevel) p.level()).players())
            if (o != p) o.connection.send(new ClientboundSetEquipmentPacket(p.getId(), gear));
    }

    private static final String[] WHITE = {"flash{color:[1.0,1.0,1.0,1.0]}", "cloud", "white_ash", "poof", "firework", "end_rod"};
    private static final String[] DARK = {"squid_ink", "large_smoke", "dust{color:[0.0,0.0,0.0],scale:4}"};

    record Beam(Vec3 at, int end, String tag) {}
    private static int beamCount;

    static void addBeam(ServerPlayer p, State s, Vec3 at) {
        // keep at most 10 running so spamming does not freeze the game
        if (s.beams.size() >= 10) removeBeam(p, s.beams.remove(0).tag());
        String tag = "usbeam" + p.getId() + "_" + (beamCount++);
        s.beams.add(new Beam(at, now + 400, tag));
        nuke(p, s, at);
        double height = ((ServerLevel) p.level()).getMaxY() + 1 - at.y;
        if (height > 0) {
            // solid white core inside a glassy 20x20 shell
            pillar(p, tag, at, "white_concrete", 14, height);
            pillar(p, tag, at, "white_stained_glass", 20, height);
        }
        cleanupLater(400, () -> removeBeam(p, tag));
        ServerLevel level = (ServerLevel) p.level();
        BlockPos mid = BlockPos.containing(at);
        // round bowl, 40 wide and about 12 deep, cleared up to the build limit (one row per tick)
        for (int i = 0; i <= 44; i++) {
            int x = i - 22;
            later(i, () -> {
                for (int z = -22; z <= 22; z++) {
                    // random edge and floor so it does not look cut out
                    double edge = 20 + Math.random() * 2 - 1;
                    double d = Math.sqrt(x * x + z * z) / edge;
                    if (d > 1) continue;
                    int floor = mid.getY() - (int) Math.round(12 * (1 - d * d) + Math.random() * 1.5);
                    for (int y = level.getMaxY(); y > floor; y--)
                        erase(level, new BlockPos(mid.getX() + x, y, mid.getZ() + z));
                }
            });
        }
        // then a blast wave flattens everything above impact height, out to 50x50
        for (int r = 21; r <= 25; r++) {
            int radius = r;
            later(r, () -> {
                for (int i = 0; i < radius * 9; i++) {
                    BlockPos col = BlockPos.containing(ring(at, i, radius * 9, radius));
                    for (int y = 40; y >= 0; y--) {
                        BlockPos pos = col.above(y);
                        var state = level.getBlockState(pos);
                        // fling some of the surface as flying debris
                        if (y == 0 && i % 8 == 0 && !state.isAir() && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0) {
                            var debris = FallingBlockEntity.fall(level, pos, state);
                            debris.setDeltaMovement(new Vec3(pos.getX() - at.x, 0, pos.getZ() - at.z).normalize().scale(1.2).add(0, 1.0, 0));
                        } else erase(level, pos);
                    }
                }
                for (int i = 0; i < 12; i++) particles(p, "minecraft:explosion_emitter", ring(at.add(0, 2, 0), i, 12, radius), 0.5, 0.5, 1);
            });
        }
    }

    static void pillar(ServerPlayer p, String tag, Vec3 at, String block, int width, double height) {
        summon(p, "item_display", at.add(0, height / 2, 0), String.format(Locale.ROOT,
            "{Tags:[\"usbeam\",\"%s\"],item:{id:\"minecraft:%s\",count:1},brightness:{sky:15,block:15},view_range:20f,"
            + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[%df,%.1ff,%df]}}",
            tag, block, width, height, width));
    }

    static void removeBeam(ServerPlayer p, String tag) { KitManager.run(p, "kill @e[type=item_display,tag=" + tag + "]"); }

    static void orbital(ServerPlayer p, State s, Vec3 c, int t) {
        // sparkle around the pillar, all the way to the build limit
        int top = ((ServerLevel) p.level()).getMaxY() + 1 - (int) c.y;
        for (int y = t % 4 * 4; y <= top; y += 16) {
            particles(p, "minecraft:end_rod", c.add(0, y, 0), 7, 4, 16);
            if (t % 8 == 0) particles(p, "minecraft:flash{color:[1.0,1.0,1.0,1.0]}", c.add(0, y, 0), 7, 4, 3);
        }
        // black rings that expand and swirl at the base
        if (t % 3 == 0) {
            double r = 11 + (t % 36) * 0.4;
            for (int i = 0; i < 28; i++)
                particles(p, "minecraft:" + DARK[(i + t) % DARK.length], ring(c.add(0, 1, 0), i * 2 + t / 3, 56, r), 0.6, 0.4, 8);
            for (int i = 0; i < 6; i++) {
                Vec3 at = ring(c.add(0, 1.5, 0), i * 4 + t / 3, 24, 13);
                particles(p, "minecraft:campfire_cosy_smoke", at, 1.5, 1, 4);
                particles(p, "minecraft:sculk_soul", at, 1.5, 1, 3);
            }
        }
        if (t % 10 != 0) return;
        particles(p, "minecraft:sonic_boom", c.add(0, 1, 0), 12, 1, 20);
        particles(p, "minecraft:gust_emitter_large", c.add(0, 1, 0), 15, 1, 12);
        ServerLevel level = (ServerLevel) p.level();
        // throw every entity within 50x50 except Wemmbu
        var area = new AABB(c.x - 25, c.y - 20, c.z - 25, c.x + 25, c.y + 60, c.z + 25);
        for (var e : level.getEntities(p, area)) {
            if (e instanceof Display || e instanceof ServerPlayer o && (o.isCreative() || o.isSpectator())) continue;
            if (inBeam(s, e)) {
                // caught by the laser: absolute damage, and held in place so they cannot be blown clear
                if (e instanceof LivingEntity living) living.hurtServer(level, level.damageSources().fellOutOfWorld(), 12);
                e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
                if (e instanceof ServerPlayer held) held.connection.send(new ClientboundSetEntityMotionPacket(held));
                continue;
            }
            if (e instanceof LivingEntity living) hurt(p, living, 6);
            Vec3 out = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z).normalize().scale(2.8).add(0, 1.3, 0);
            e.setDeltaMovement(out);
            if (e instanceof ServerPlayer other) other.connection.send(new ClientboundSetEntityMotionPacket(other));
        }
    }

    // inside any running beam's 20x20 column
    static boolean inBeam(State s, Entity e) {
        return s.beams.stream().anyMatch(b -> Math.abs(e.getX() - b.at().x) <= 10 && Math.abs(e.getZ() - b.at().z) <= 10);
    }

    static void nuke(ServerPlayer p, State s, Vec3 at) {
        ServerLevel level = (ServerLevel) p.level();
        // blinding flash in front of everyone within 200 blocks
        for (ServerPlayer o : level.players())
            if (o.position().distanceTo(at) <= 200) {
                particles(p, "minecraft:flash{color:[1.0,1.0,0.9,1.0]}", o.getEyePosition().add(o.getLookAngle()), 0.1, 0.1, 3);
                sound(p, o, "entity.lightning_bolt.thunder", 0.5);
            }
        // shockwave front: 5 blocks per tick, out to 200
        for (int step = 1; step <= 40; step++) {
            double radius = step * 5;
            later(step, () -> {
                int points = (int) Math.min(120, 16 + radius);
                for (int i = 0; i < points; i++) {
                    Vec3 v = ring(at, i, points, radius);
                    int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(v.x), (int) Math.floor(v.z));
                    Vec3 g = new Vec3(v.x, ground + 1, v.z);
                    particles(p, i % 6 == 0 ? "minecraft:explosion" : "minecraft:cloud", g, 1.5, 1, i % 6 == 0 ? 1 : 6);
                }
                for (var e : level.getEntities((Entity) null, new AABB(at, at).inflate(radius, 100, radius))) {
                    double d = Math.hypot(e.getX() - at.x, e.getZ() - at.z);
                    if (e instanceof Display || d > radius || d <= radius - 5) continue;
                    if (e instanceof ServerPlayer o) {
                        // screen shake and a boom when the wave reaches them
                        o.connection.send(new ClientboundHurtAnimationPacket(o.getId(), o.getYRot() + 90));
                        sound(p, o, "entity.generic.explode", 0.5);
                        if (o == p || o.isCreative() || o.isSpectator()) continue;
                    }
                    if (inBeam(s, e)) continue;
                    double force = 3.0 * (1 - radius / 220);
                    e.setDeltaMovement(new Vec3(e.getX() - at.x, 0, e.getZ() - at.z).normalize().scale(force).add(0, force * 0.4, 0));
                    if (e instanceof ServerPlayer o) o.connection.send(new ClientboundSetEntityMotionPacket(o));
                }
            });
        }
        // particle mushroom: starts when the beam ends and lasts 1 minute (redrawn every 5 ticks)
        for (int t = 0; t < 1200; t += 5) {
            int age = t;
            later(400 + age, () -> mushroom(p, at, age));
        }
    }

    private static final String BLACK = "minecraft:dust{color:[0.05,0.05,0.05],scale:4}";
    private static final String ORANGE = "minecraft:dust{color:[1.0,0.45,0.05],scale:4}";

    static void mushroom(ServerPlayer p, Vec3 at, int age) {
        double grow = Math.min(1, 0.1 + age / 80.0); // full 50 blocks after 4 seconds
        int frame = age / 5;
        // stem: dark at the bottom, glowing higher up
        for (int y = 0; y < 36 * grow; y += 3) {
            double radius = y < 9 ? 7 - y * 0.4 : 3.5;
            for (int i = 0; i < 8; i++) {
                String type = y < 12 ? (i % 2 == 0 ? BLACK : "minecraft:large_smoke")
                    : (i % 3 == 0 ? BLACK : i % 3 == 1 ? ORANGE : "minecraft:flame");
                particles(p, type, ring(at.add(0, y, 0), i, 8, radius), 0.8, 1.2, 6);
            }
        }
        // donut cap: fiery underside, black smoke on top
        for (int j = 0; j < 10; j++) {
            double phi = j * Math.PI / 5;
            double radius = (13 + 8 * Math.cos(phi)) * grow;
            double y = (41 + 8 * Math.sin(phi)) * grow;
            for (int i = 0; i < 24; i++) {
                String type = Math.sin(phi) < -0.3 ? (i % 2 == 0 ? ORANGE : "minecraft:flame")
                    : (i + j) % 7 == 0 ? ORANGE : (i + j) % 2 == 0 ? BLACK : "minecraft:large_smoke";
                particles(p, type, ring(at.add(0, y, 0), i * 2 + (frame % 2), 48, radius), 1.2, 0.8, 5);
            }
        }
        // fill the top and add the smoke ring around the stem
        particles(p, BLACK, at.add(0, 47 * grow, 0), 5, 1, 80);
        particles(p, "minecraft:large_smoke", at.add(0, 45 * grow, 0), 6, 1.5, 60);
        for (int i = 0; i < 32; i++)
            particles(p, "minecraft:large_smoke", ring(at.add(0, 24 * grow, 0), i, 32, 12), 0.4, 0.3, 3);
    }

    static void sound(ServerPlayer p, ServerPlayer listener, String id, double pitch) {
        KitManager.run(p, "playsound minecraft:" + id + " master " + listener.getStringUUID() + " "
            + xyz(listener.position()) + " 4 " + pitch);
    }

    // leaves bedrock and blocks such as chests alone
    static void erase(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) return;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }

    // real fire at FlameFrags' feet: air only, never on flammable ground
    static void fireWalk(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();
        for (BlockPos pos : new BlockPos[]{p.blockPosition(), BlockPos.containing(p.position().subtract(flat(p)))}) {
            var ground = level.getBlockState(pos.below());
            if (level.getBlockState(pos).is(Blocks.AIR) && !ground.ignitedByLava()
                    && ground.isFaceSturdy(level, pos.below(), Direction.UP))
                level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
        }
    }

    // a 10x10 glass dome where FlameFrags cast it, for 60 seconds
    static void raiseDome(ServerPlayer p, State s) {
        if (s.domeTag != null) removeBeam(p, s.domeTag);
        String tag = "usdome" + p.getId() + "_" + (beamCount++);
        s.domeTag = tag;
        s.domeAt = p.position();
        s.dome = 1200;
        s.trapped.clear();
        for (LivingEntity e : near(p, s.domeAt, 6))
            if (e.position().distanceTo(s.domeAt) < 6) s.trapped.add(e.getUUID());
        fx(p, MobEffects.STRENGTH, 60, 2);
        for (int layer = 0; layer <= 7; layer++) {
            double phi = layer * Math.PI / 16;
            double radius = 5 * Math.cos(phi), y = 5 * Math.sin(phi) + 0.5;
            int count = (int) Math.ceil(2 * Math.PI * radius);
            for (int i = 0; i < count; i++)
                pane(p, tag, ring(s.domeAt.add(0, y, 0), i, count, radius), i * 2 * Math.PI / count);
        }
        pane(p, tag, s.domeAt.add(0, 5.5, 0), 0);
        cleanupLater(1200, () -> removeBeam(p, tag));
        KitManager.run(p, "playsound minecraft:block.beacon.activate player @a ~ ~ ~ 2 1.4");
    }

    static void pane(ServerPlayer p, String tag, Vec3 pos, double angle) {
        summon(p, "item_display", pos, String.format(Locale.ROOT,
            "{Tags:[\"usbeam\",\"%s\"],item:{id:\"minecraft:orange_stained_glass\",count:1},brightness:{sky:15,block:15},"
            + "transformation:{left_rotation:[0f,%.4ff,0f,%.4ff],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.1f,1.1f,1.1f]}}",
            tag, Math.sin(-angle / 2), Math.cos(-angle / 2)));
    }

    static void dome(ServerPlayer p, State s) {
        s.dome--;
        boolean inside = p.position().distanceTo(s.domeAt) <= 5.5;
        // no knockback of any kind while inside the dome
        var attributes = net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE;
        p.getAttribute(attributes).setBaseValue(inside && s.dome > 0 ? 1 : 0);
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.EXPLOSION_KNOCKBACK_RESISTANCE)
            .setBaseValue(inside && s.dome > 0 ? 1 : 0);
        if (inside) fx(p, MobEffects.RESISTANCE, 1, 2);
        // trapped enemies are crippled; anyone else who tries to enter is thrown about 50 blocks
        s.trapped.removeIf(id -> near(p, s.domeAt, 8).stream()
            .noneMatch(e -> e.getUUID().equals(id) && e.position().distanceTo(s.domeAt) < 7));
        for (LivingEntity e : near(p, s.domeAt, 6)) {
            if (e.position().distanceTo(s.domeAt) >= 6) continue;
            if (s.trapped.contains(e.getUUID())) {
                fx(e, MobEffects.WEAKNESS, 1, 99);
                fx(e, MobEffects.SLOWNESS, 1, 4);
            } else {
                Vec3 out = e.position().subtract(s.domeAt).multiply(1, 0, 1).normalize();
                e.igniteForSeconds(3);
                launch(p, e, out.scale(4.8).add(0, 1.2, 0));
                vfx(p, e.position(), 1, 10, "explosion", "flame");
            }
        }
        var box = new AABB(s.domeAt, s.domeAt).inflate(6);
        for (Projectile shot : p.level().getEntitiesOfClass(Projectile.class, box, x -> x.getOwner() != p))
            if (shot.position().distanceTo(s.domeAt) < 6) shot.discard();
        if (now % 4 == 0)
            for (int i = 0; i < 24; i++)
                particles(p, "minecraft:flame", ring(s.domeAt.add(0, 0.2, 0), i, 24, 5.4), 0.1, 0.2, 2);
    }

    // dash with 5 real spears circling FlameFrags, tips forward
    static void spearDash(ServerPlayer p) {
        String tag = "usspear" + p.getId() + "_" + (beamCount++);
        float yaw = p.getYRot();
        Vec3 forward = flat(p), side = new Vec3(-forward.z, 0, forward.x);
        for (int i = 0; i < 5; i++)
            summon(p, "item_display", spearPos(p, forward, side, i, 0), String.format(Locale.ROOT,
                "{Tags:[\"usbeam\",\"%s\",\"%s_%d\"],Rotation:[%.1ff,0f],teleport_duration:2,brightness:{sky:15,block:15},"
                + "item:{id:\"minecraft:netherite_spear\",count:1,components:{\"minecraft:enchantment_glint_override\":true}},"
                + "transformation:{left_rotation:[0.7071f,0f,0f,0.7071f],right_rotation:[0f,0f,-0.3827f,0.9239f],"
                + "translation:[0f,0f,0f],scale:[2f,2f,2f]}}", tag, tag, i, yaw));
        for (int t = 0; t < 24; t++) {
            int age = t;
            later(age, () -> {
                if (age < 12 && age % 2 == 0) {
                    dash(p, 2.5, 0.05);
                    vfx(p, p.position(), 1.5, 10, "crit", "flame", "sweep_attack");
                    each(p, 3, e -> hurt(p, e, 10));
                }
                for (int i = 0; i < 5; i++)
                    KitManager.run(p, "tp @e[type=item_display,tag=" + tag + "_" + i + ",limit=1] "
                        + xyz(spearPos(p, forward, side, i, age)) + " " + yaw + " 0");
            });
        }
        cleanupLater(24, () -> removeBeam(p, tag));
    }

    static Vec3 spearPos(ServerPlayer p, Vec3 forward, Vec3 side, int i, int age) {
        double a = i * Math.PI * 2 / 5 + age * 0.5;
        return p.position().add(forward.scale(1.2)).add(side.scale(Math.cos(a) * 1.8))
            .add(0, 1 + Math.sin(a) * 1.5, 0);
    }

    // Wemmbu Super-Ultimate (hold Y, then X + Z)
    static void annihilation(ServerPlayer p, State s) {
        if (now < s.superUntil) return; // one at a time, or the game would freeze
        s.superUntil = now + 500;
        ServerLevel level = (ServerLevel) p.level();
        Vec3 at = aim(p);
        BlockPos mid = BlockPos.containing(at);
        String tag = "ussuper" + p.getId() + "_" + (beamCount++);
        double height = Math.max(1, level.getMaxY() + 1 - at.y);
        KitManager.run(p, "title @a times 5 40 10");
        KitManager.run(p, "title @a title {text:\"ANNIHILATION\",color:\"dark_red\",bold:true}");
        // 3 second warning ring
        for (int t = 0; t < 60; t += 5)
            later(t, () -> {
                for (int i = 0; i < 100; i++)
                    particles(p, "minecraft:dust{color:[1.0,0.0,0.0],scale:4}", ring(at.add(0, 1, 0), i, 100, 50), 0.3, 1, 4);
                KitManager.run(p, "playsound minecraft:block.note_block.bell master @a ~ ~ ~ 4 0.5");
            });
        // eight beams slam down one after another
        for (int k = 0; k < 8; k++) {
            Vec3 spot = ring(at, k, 8, 36);
            later(60 + k * 6, () -> {
                pillar(p, tag, spot, "white_concrete", 8, height);
                particles(p, "minecraft:explosion_emitter", spot.add(0, 1, 0), 4, 2, 8);
                KitManager.run(p, "playsound minecraft:entity.lightning_bolt.thunder master @a ~ ~ ~ 4 0.7");
            });
        }
        // the final strike
        later(120, () -> {
            pillar(p, tag, at, "white_concrete", 28, height);
            pillar(p, tag, at, "white_stained_glass", 40, height);
            nuke(p, s, at);
            for (LivingEntity e : near(p, at, 50)) e.hurtServer(level, level.damageSources().fellOutOfWorld(), 200);
        });
        // crater 100 wide and 25 deep, one row per tick
        for (int i = 0; i <= 100; i++) {
            int x = i - 50;
            later(121 + i, () -> {
                for (int z = -50; z <= 50; z++) {
                    double d = Math.sqrt(x * x + z * z) / (49 + Math.random() * 2);
                    if (d > 1) continue;
                    int floor = mid.getY() - (int) Math.round(25 * (1 - d * d) + Math.random() * 2);
                    for (int y = level.getMaxY(); y > floor; y--)
                        erase(level, new BlockPos(mid.getX() + x, y, mid.getZ() + z));
                }
            });
        }
        cleanupLater(400, () -> removeBeam(p, tag));
    }

    // Wemmbu's fiery walk: the ground turns to burning magma (sneak to pause)
    static void hotWalk(ServerPlayer p) {
        fx(p, MobEffects.FIRE_RESISTANCE, 2, 0);
        p.clearFire();
        if (!p.onGround() || p.isShiftKeyDown() || !Destroyer.inCrater(p)) return;
        ServerLevel level = (ServerLevel) p.level();
        BlockPos feet = p.blockPosition();
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = feet.offset(x, 0, z), under = pos.below();
                var ground = level.getBlockState(under);
                if (ground.hasBlockEntity() || ground.getDestroySpeed(level, under) < 0
                        || !ground.isFaceSturdy(level, under, Direction.UP)) continue;
                level.setBlockAndUpdate(under, Blocks.MAGMA_BLOCK.defaultBlockState());
                if (level.getBlockState(pos).isAir() && (x == 0 && z == 0 || Math.random() < 0.3))
                    level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
            }
        for (LivingEntity e : near(p, p.position(), 4)) e.igniteForSeconds(8);
        if (now % 3 == 0) vfx(p, p.position().add(0, 0.3, 0), 1.5, 6, "lava", "flame", "campfire_cosy_smoke", "cloud");
    }

    // timed effects
    static void tick(ServerPlayer p, State s) {
        boolean hide = p.isInvisible() && (s.kit.equals("ashswagg") || s.kit.equals("spoke"));
        if (hide && now % 2 == 0) showGear(p, true);
        if (!hide && s.hidden) showGear(p, false);
        s.hidden = hide;
        // totem pop: a held totem vanished at very low health
        int totems = 0;
        for (InteractionHand hand : InteractionHand.values())
            if (p.getItemInHand(hand).is(Items.TOTEM_OF_UNDYING)) totems++;
        if (totems < s.totems && p.getHealth() <= 2) {
            if (s.kit.equals("parrot")) { fx(p, MobEffects.SPEED, 3, 2); fx(p, MobEffects.RESISTANCE, 3, 2); }
            if (s.kit.equals("clown")) { p.heal(8); fx(p, MobEffects.SPEED, 8, 1); }
        }
        s.totems = totems;
        if (s.kit.equals("manepear"))
            p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE)
                .setBaseValue(p.getMainHandItem().is(Items.NETHERITE_SPEAR) ? 5 : 3);
        if (s.reign > 0 && s.arenaTicks > 0) near(p, s.arena, s.arenaRadius).forEach(Powers::stashTotem);
        s.beams.removeIf(beam -> beam.end() <= now);
        for (Beam beam : s.beams) orbital(p, s, beam.at(), beam.end() - now);
        if (s.kit.equals("wemmbu")) hotWalk(p);
        if (s.kit.equals("flame") && (s.god > 0 || s.lifesteal > 0)) {
            fx(p, MobEffects.FIRE_RESISTANCE, 3, 0);
            fireWalk(p);
            if (now % 3 == 0) vfx(p, p.position().add(0, 0.3, 0), 0.6, 4, "flame", "lava", "soul_fire_flame");
        }
        if (s.resonance > 0) s.resonance--;
        if (s.launched > 0) s.launched--;
        if ((s.overdrive > 0 && --s.overdrive == 0) || (s.vortex > 0 && --s.vortex == 0)) {
            p.getAbilities().mayfly = p.isCreative();
            if (!p.isCreative()) p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        if (s.god > 0 && --s.god == 0) p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
        if (s.reign > 0) s.reign--;
        if (s.dome > 0) dome(p, s);
        if (s.kit.equals("parrot") && p.getHealth() <= 6 && s.launched == 0) {
            s.launched = 600; launch(p, p, new Vec3(0, 2.0, 0)); vfx(p, p.position(), 3, 80, "firework", "cherry_leaves");
            each(p, 8, e -> { fx(e, MobEffects.SLOWNESS, 4, 2); fx(e, MobEffects.NAUSEA, 4, 0); });
        }
        if (s.kit.equals("shoebilly")) {
            s.still = p.getDeltaMovement().horizontalDistanceSqr() < 0.001 && p.onGround() ? s.still + 1 : 0;
            if (s.still >= 30) fx(p, MobEffects.INVISIBILITY, 1, 0);
        }
        if (now % 5 != 0) return;
        Vec3 c = p.position().add(0, 1, 0);
        for (int i = 0; i < 16; i++) {
            if (s.reign > 0) vfx(p, ring(c.add(0, 4, 0), i, 16, 15), 0.5, 3, "crimson_spore");
            if (s.vortex > 0) vfx(p, ring(c.add(0, i * 0.6, 0), i + now / 5, 8, 2 + i * 0.35), 0.2, 4, "cloud", "gust");
        }
        if (s.overdrive > 0) vfx(p, c, 0.5, 12, "end_rod", "witch");
        if (s.god > 0) { vfx(p, c, 0.8, 15, "flame", "lava"); }
        if (s.vortex > 0 && now % 10 == 0) each(p, 8, e -> { hurt(p, e, 3);
            launch(p, e, now % 40 == 0 ? e.position().subtract(p.position()).normalize().scale(1.5).add(0, 0.6, 0)
                : p.position().subtract(e.position()).normalize().scale(0.6).add(0, 0.7, 0)); });
    }
}
