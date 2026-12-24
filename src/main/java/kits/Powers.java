package kits;

import static kits.PowerManager.*;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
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
        for (int i = 0; i < n; i++)
            summon(p, type, ring(c, i, n, 3), "{CustomName:\"" + name + "\",PersistenceRequired:1b,"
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

    static void use(ServerPlayer p, State s, int slot) {
        switch (s.kit) {
            case "flame" -> { switch (slot) {
                case 0 -> on(p, t -> minions(p, "wolf", "Pack", t.position(), 9, 10, 1));
                case 1 -> { dash(p, 2.0, 0.2);
                    for (int i = 1; i <= 8; i++) { Vec3 at = p.position().add(flat(p).scale(i)); block(p, at, "fire");
                        for (LivingEntity e : near(p, at, 1.5)) hurt(p, e, 8); } }
                case 2 -> { fx(p, MobEffects.STRENGTH, 6, 2); fx(p, MobEffects.SPEED, 6, 2); fx(p, MobEffects.HASTE, 6, 2); s.lifesteal = 120; }
                case 3 -> on(p, t -> { for (int i = 0; i < 5; i++) block(p, ring(t.position(), i, 4, i == 4 ? 0 : 1), "cobweb"); });
                case 4 -> { minions(p, "wolf", "Alpha Pack", p.position(), 20, 10, 3); fx(p, MobEffects.STRENGTH, 10, 3); s.lifesteal = 200;
                    each(p, 25, e -> { e.igniteForSeconds(8); block(p, e.position(), "fire"); }); }
            } }
            case "spoke" -> { switch (slot) {
                case 0 -> skulls(p, aim(p), 40, 5);
                case 1 -> on(p, t -> { Vec3 a = p.position(), b = t.position(); blink(p, b); t.teleportTo(a.x, a.y, a.z); });
                case 2 -> minions(p, "husk", "Null", p.position(), 10, 10, 0);
                case 3 -> each(p, 10, e -> { fx(e, MobEffects.SLOWNESS, 3, 4); fx(e, MobEffects.BLINDNESS, 3, 0); });
                case 4 -> { minions(p, "husk", "Null", p.position(), 25, 12, 1); skulls(p, p.position(), 40, 20);
                    each(p, 25, e -> { fx(e, MobEffects.BLINDNESS, 4, 0); fx(e, MobEffects.SLOWNESS, 4, 4); fx(e, MobEffects.WITHER, 4, 2); }); }
            } }
            case "parrot" -> { switch (slot) {
                case 0 -> minions(p, "husk", "Royal Guard", p.position(), 4, 12, 1);
                case 1 -> on(p, t -> carts(p, t.position(), 3));
                case 2 -> allies(p, 8, a -> { a.removeAllEffects(); fx(a, MobEffects.REGENERATION, 6, 2); fx(a, MobEffects.RESISTANCE, 6, 1); });
                case 3 -> { particles(p, "minecraft:campfire_cosy_smoke", p.position(), 1, 1, 60);
                    minions(p, "armor_stand", "Decoy", p.position(), 1, 4, 0); dash(p, -2.8, 0.5); }
                case 4 -> { minions(p, "husk", "Royal Guard", p.position(), 8, 12, 2); on(p, t -> carts(p, t.position(), 12));
                    each(p, 20, Powers::strip);
                    allies(p, 20, a -> { fx(a, MobEffects.REGENERATION, 8, 3); fx(a, MobEffects.RESISTANCE, 8, 2); fx(a, MobEffects.ABSORPTION, 8, 3); }); }
            } }
            case "clown" -> { switch (slot) {
                case 0 -> { dash(p, 2.0, 0.2); each(p, 6, e -> hurt(p, e, e.getHealth() < e.getMaxHealth() * 0.4f ? 16 : 10)); }
                case 1, 4 -> { Vec3 c = p.position(); boolean ult = slot == 4; int time = ult ? 100 : 160;
                    s.arena = c; s.arenaRadius = ult ? 20 : 12; s.arenaTicks = time;
                    fx(p, MobEffects.STRENGTH, time / 20, ult ? 3 : 2);
                    if (ult) { fx(p, MobEffects.SPEED, 5, 2); for (int i = 0; i < 5; i++) later(i * 20, () -> each(p, 8, e -> hurt(p, e, 8))); } }
                case 2 -> s.breaker = true;
                case 3 -> { Vec3 from = p.getEyePosition(), dir = p.getLookAngle();
                    for (int i = 1; i <= 24; i++) { int n = i; later(i, () -> { Vec3 at = from.add(dir.scale(n <= 12 ? n : 24 - n));
                        particles(p, "minecraft:sweep_attack", at, 0.1, 0.1, 1);
                        for (LivingEntity e : near(p, at, 1.5)) { e.stopUsingItem(); hurt(p, e, 7); } }); } }
            } }
            case "zam" -> { switch (slot) {
                case 0 -> { dash(p, 1.8, 0.1); each(p, 5, e -> { hurt(p, e, 8); launch(p, e, flat(p).scale(1.6).add(0, 0.4, 0)); fx(e, MobEffects.SLOWNESS, 2, 3); }); }
                case 1 -> minions(p, "husk", "Golden Knight", p.position(), 6, 15, 1);
                case 2 -> each(p, 10, e -> { strip(e); launch(p, e, new Vec3(0, 0.6, 0)); });
                case 3 -> { Vec3 c = p.position(), look = flat(p), side = new Vec3(-look.z, 0, look.x);
                    for (int x = -3; x <= 3; x++) for (int y = 0; y < 3; y++) {
                        Vec3 at = c.add(look.scale(3 - Math.abs(x) / 2.0)).add(side.scale(x)).add(0, y, 0);
                        block(p, at, "gilded_blackstone");
                        later(160, () -> KitManager.run(p, "execute if block " + xyz(at) + " gilded_blackstone run setblock " + xyz(at) + " air")); } }
                case 4 -> { minions(p, "husk", "Golden Knight", p.position(), 12, 20, 2);
                    Vec3 c = p.position();
                    for (int i = 0; i < 48; i++) for (int y = 0; y < 3; y++) { Vec3 at = ring(c, i, 48, 9).add(0, y, 0); block(p, at, "gilded_blackstone");
                        later(200, () -> KitManager.run(p, "execute if block " + xyz(at) + " gilded_blackstone run setblock " + xyz(at) + " air")); }
                    each(p, 12, e -> { strip(e); hurt(p, e, 10); launch(p, e, e.position().subtract(c).normalize().scale(1.5).add(0, 0.5, 0)); }); }
            } }
            case "ashswagg" -> { switch (slot) {
                case 0 -> { particles(p, "minecraft:large_smoke", p.position(), 3, 1, 300); fx(p, MobEffects.INVISIBILITY, 4, 0); fx(p, MobEffects.SPEED, 4, 2);
                    each(p, 8, e -> { fx(e, MobEffects.BLINDNESS, 4, 0); fx(e, MobEffects.DARKNESS, 4, 0); }); }
                case 1 -> on(p, t -> minions(p, "husk", "Assassin", t.position().subtract(t.getLookAngle().scale(2)), 3, 8, 1));
                case 2 -> { fx(p, MobEffects.INVISIBILITY, 5, 0); each(p, 30, e -> { if (e instanceof net.minecraft.world.entity.Mob m) m.setTarget(null); }); dash(p, -2.4, 0.3); }
                case 3 -> on(p, t -> { s.marked = t.getUUID(); fx(t, MobEffects.GLOWING, 8, 0); later(160, () -> s.marked = null); });
                case 4 -> { fx(p, MobEffects.INVISIBILITY, 8, 0); fx(p, MobEffects.SPEED, 8, 3); fx(p, MobEffects.STRENGTH, 8, 3); s.execution = 160;
                    each(p, 25, e -> { fx(e, MobEffects.BLINDNESS, 5, 0); fx(e, MobEffects.GLOWING, 8, 0); });
                    on(p, t -> minions(p, "husk", "Assassin", t.position(), 8, 8, 2)); }
            } }
            case "manepear" -> { switch (slot) {
                case 0 -> { dash(p, 2.4, 0.15);
                    for (int i = 1; i <= 10; i++) for (LivingEntity e : near(p, p.position().add(flat(p).scale(i)), 1.5)) {
                        e.stopUsingItem(); hurt(p, e, 9); launch(p, e, flat(p).scale(1.5)); } }
                case 1 -> { for (int i = -2; i <= 2; i++) { Vec3 d = p.getLookAngle().yRot(i * 0.15f);
                        for (int n = 2; n <= 16; n += 2) { Vec3 at = p.getEyePosition().add(d.scale(n)); particles(p, "minecraft:end_rod", at, 0.05, 0.05, 3);
                            for (LivingEntity e : near(p, at, 1.0)) { hurt(p, e, 7); launch(p, e, d.scale(1.2).add(0, 0.5, 0)); } } } }
                case 2 -> { particles(p, "minecraft:sweep_attack", p.position().add(0, 1, 0), 3, 0.2, 30);
                    each(p, 6, e -> { hurt(p, e, 10); launch(p, e, e.position().subtract(p.position()).normalize().add(0, 0.5, 0)); }); }
                case 3 -> dash(p, -1.6, 1.0);
                case 4 -> { Vec3 c = p.position(); rain(p, c.add(flat(p).scale(6)), 30, 20, "spectral_arrow");
                    each(p, 20, e -> { fx(e, MobEffects.WITHER, 5, 1); hurt(p, e, 8); launch(p, e, c.subtract(e.position()).normalize().scale(1.4).add(0, 0.3, 0)); }); }
            } }
            case "lettuce" -> { switch (slot) {
                case 0 -> s.tornado = 100;
                case 1 -> { for (int i = 0; i < 3; i++) later(i * 6, () -> on(p, t -> { particles(p, "minecraft:spore_blossom_air", p.position(), 1, 1, 80);
                        blink(p, p.position().lerp(t.position(), 0.7)); })); }
                case 2 -> each(p, 8, e -> { block(p, e.position(), "cobweb"); fx(e, MobEffects.SLOWNESS, 3, 6); });
                case 3 -> { Vec3 at = p.position().add(flat(p).scale(8)); particles(p, "minecraft:happy_villager", at, 2, 1, 150);
                    for (LivingEntity e : near(p, at, 5)) { fx(e, MobEffects.NAUSEA, 6, 0); fx(e, MobEffects.BLINDNESS, 4, 0); } }
                case 4 -> { s.tornado = 160;
                    each(p, 18, e -> { fx(e, MobEffects.LEVITATION, 4, 2); fx(e, MobEffects.NAUSEA, 8, 0); fx(e, MobEffects.BLINDNESS, 5, 0); block(p, e.position(), "cobweb"); });
                    for (int i = 0; i < 5; i++) particles(p, "minecraft:campfire_cosy_smoke", ring(p.position(), i, 5, 9), 2, 1, 60); }
            } }
            case "theo" -> { switch (slot) {
                case 0 -> on(p, t -> { carts(p, t.position(), 3);
                    later(4, () -> summon(p, "arrow", t.position().add(0, 3, 0), "{Fire:100s,Motion:[0.0,-2.0,0.0]}")); });
                case 1 -> { for (int i = -1; i <= 1; i++) { Vec3 d = p.getLookAngle().yRot(i * 0.2f).scale(1.6);
                        summon(p, "tnt_minecart", p.getEyePosition().add(d), "{fuse:30,Motion:[" + d.x + "," + d.y + "," + d.z + "]}"); } }
                case 2 -> { dash(p, 2.6, 0.2); for (int i = 0; i < 5; i++) later(i * 2, () -> tnt(p, p.position(), 30)); }
                case 3 -> KitManager.run(p, "execute as @e[type=tnt_minecart,distance=..25] run data merge entity @s {fuse:0}");
                case 4 -> { each(p, 25, e -> carts(p, e.position(), 16));
                    later(3, () -> KitManager.run(p, "execute as @e[type=tnt_minecart,distance=..30] run data merge entity @s {fuse:0}")); }
            } }
            case "shoebilly" -> { switch (slot) {
                case 0 -> rain(p, aim(p), 12, 3, "arrow");
                case 1 -> { each(p, 7, e -> launch(p, e, e.position().subtract(p.position()).normalize().add(0, 0.6, 0)));
                    particles(p, "minecraft:gust", p.position(), 1, 1, 15); launch(p, p, new Vec3(0, 2.0, 0)); }
                case 2 -> on(p, t -> { launch(p, p, t.position().subtract(p.position()).normalize().scale(2.5));
                    later(10, () -> { particles(p, "minecraft:gust", p.position(), 2, 0.5, 20); each(p, 5, e -> { hurt(p, e, 9); launch(p, e, new Vec3(0, 0.9, 0)); }); }); });
                case 3 -> { s.shield = 3; later(80, () -> s.shield = 0); particles(p, "minecraft:end_rod", p.position().add(0, 1, 0), 1.2, 0.8, 60); }
                case 4 -> { launch(p, p, new Vec3(0, 3.0, 0));
                    later(30, () -> { for (LivingEntity e : near(p, p.position(), 50).stream().limit(8).toList()) rain(p, e.position(), 5, 1, "arrow");
                        on(p, t -> blink(p, t.position().add(0, 8, 0))); }); }
            } }
            default -> {}
        }
    }
}
