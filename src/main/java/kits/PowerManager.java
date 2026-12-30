package kits;

import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

public final class PowerManager {
    static final class State {
        String kit;
        Vec3 domeAt;
        String domeTag;
        int superUntil;
        final Set<UUID> trapped = new HashSet<>();
        final List<Powers.Beam> beams = new ArrayList<>();
        int totems;
        boolean hidden, breakNow;
        int resonance, overdrive, dome, god, reign, vortex, still, launched;
        Vec3 arena;
        double arenaRadius;
        int arenaTicks, lifesteal, execution, tornado, shield, combo, comboAt;
        boolean breaker;
        UUID marked;
        double fall;
        int overclock, braced;
    }
    private record Task(int at, Runnable run, UUID owner, boolean cleanup) {}
    static UUID current;
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<PrimedTnt> TNT = new ArrayList<>();
    static int now;

    static void setKit(ServerPlayer p, String id) {
        State s = new State();
        s.kit = id;
        STATES.put(p.getUUID(), s);
        if (id.equals("lettuce")) p.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
    }
    static boolean isWemmbu(UUID id) {
        State s = STATES.get(id);
        return s != null && s.kit.equals("wemmbu");
    }
    static boolean isMaceUser(String kit) { return kit.equals("wemmbu") || kit.equals("ashswagg") || kit.equals("shoebilly"); }
    static boolean isMinion(ServerPlayer p, net.minecraft.world.entity.Entity e) {
        return e != null && e.getName().getString().startsWith(p.getScoreboardName() + "'s ");
    }
    static void clear(ServerPlayer p) {
        Destroyer.cancel(p);
        p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).setBaseValue(3);
        var mine = TASKS.stream().filter(t -> p.getUUID().equals(t.owner())).toList();
        TASKS.removeAll(mine);
        mine.stream().filter(Task::cleanup).forEach(t -> t.run().run());
        KitManager.run(p, "kill @e[name=\"" + p.getScoreboardName() + "'s Minion\"]");
        for (var e : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(128), e -> isMinion(p, e))) e.discard();
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
        p.getAbilities().mayfly = p.isCreative() || p.isSpectator();
        if (!p.getAbilities().mayfly) p.getAbilities().flying = false;
        p.onUpdateAbilities();
        STATES.remove(p.getUUID());
        p.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        p.getAttribute(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE).setBaseValue(0);
    }
    static void later(int ticks, Runnable r) { TASKS.add(new Task(now + ticks, r, current, false)); }
    static void cleanupLater(int ticks, Runnable r) { TASKS.add(new Task(now + ticks, r, current, true)); }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            now++;
            var due = TASKS.stream().filter(t -> t.at() <= now).toList();
            TASKS.removeAll(due);
            due.forEach(t -> { current = t.owner(); t.run().run(); });
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                State s = STATES.get(p.getUUID());
                if (s != null) tick(p, s);
            }
            TNT.removeIf(t -> t.isRemoved());
        });
        // Zero fall damage, and no damage from your own explosions
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            State s = STATES.get(entity.getUUID());
            if (s == null || !(entity instanceof ServerPlayer p)) return true;
            if (isMinion(p, source.getEntity())) return false;
            if (s.kit.equals("wemmbu") && source.is(DamageTypeTags.IS_FIRE)) return false;
            boolean boom = source.is(DamageTypeTags.IS_EXPLOSION);
            if (source.is(DamageTypeTags.IS_FALL) && (s.kit.equals("wemmbu") || s.kit.equals("shoebilly"))) return false;
            if (boom && (source.getEntity() == p || s.kit.equals("spoke") || s.kit.equals("theo") || s.kit.equals("parrot"))) return false;
            if (s.kit.equals("spoke") && source.getEntity() != null && Math.random() < 0.2) return false;
            if (s.shield > 0 && source.getEntity() != null) { s.shield--; return false; }
            return true;
        });
        // on-hit passives, applied one tick after the hit
        AttackEntityCallback.EVENT.register((player, level, hand, target, hitResult) -> {
            if (!(player instanceof ServerPlayer p) || !(target instanceof LivingEntity e)) return InteractionResult.PASS;
            current = p.getUUID();
            State s = STATES.get(p.getUUID());
            if (s == null || isMinion(p, e)) return InteractionResult.PASS;
            float bonus = 0;
            if (s.kit.equals("flame")) {
                s.combo = now - s.comboAt < 30 ? Math.min(5, s.combo + 1) : 1;
                s.comboAt = now;
                bonus = s.combo + (p.isOnFire() ? 3 : 0);
                launch(p, p, p.getDeltaMovement().add(Powers.flat(p).scale(0.15)));
                for (var m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30), m -> isMinion(p, m))) m.heal(2);
            }
            if (s.kit.equals("clown") && e.getHealth() < e.getMaxHealth() * 0.4f) bonus = 3;
            if (s.kit.equals("ashswagg") && (p.isInvisible() || p.getLookAngle().dot(e.getLookAngle()) > 0.5)) bonus = s.execution > 0 ? 10 : 5;
            if (e.getUUID().equals(s.marked)) bonus += 4;
            if (s.kit.equals("manepear") && p.distanceTo(e) > 3.5) { bonus = 4; launch(p, e, Powers.flat(p).scale(0.8).add(0, 0.3, 0)); }
            if (s.breaker) { s.breaker = false; s.breakNow = true; bonus += 6; launch(p, e, Powers.flat(p).scale(1.8).add(0, 0.5, 0)); }
            if (s.lifesteal > 0) p.heal(2);
            if (s.reign > 0) Powers.blast(p, e);
            if (s.god > 0) Powers.each(p, 5, o -> launch(p, o, o.position().subtract(p.position()).normalize().add(0, 0.4, 0)));
            if (s.kit.equals("clown") && s.breakNow) { s.breakNow = false; Powers.stashTotem(e); }
            float extra = bonus;
            if (extra > 0) later(11, () -> Powers.hurt(p, e, extra));
            return InteractionResult.PASS;
        });
        // Bloodthirst: kills heal ClownPierce
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer p && STATES.get(p.getUUID()) instanceof State s && s.kit.equals("clown")) {
                p.heal(8);
                if (s.reign > 0) s.reign += 80;
                Powers.fx(p, MobEffects.SPEED, 8, 1);
            }
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            var data = player.getItemInHand(hand).get(DataComponents.CUSTOM_DATA);
            if (data == null || !data.copyTag().contains("us_rod")) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            if (data.copyTag().getStringOr("us_rod", "").equals("selector")) {
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new OpenMenuPacket(""));
                return InteractionResult.SUCCESS;
            }
            if (!STATES.containsKey(p.getUUID())) return InteractionResult.PASS;
            current = p.getUUID();
            Vec3 hit = p.pick(100, 1f, false).getLocation();
            String rod = data.copyTag().getStringOr("us_rod", "");
            if (rod.equals("wolf")) Powers.minions(p, "wolf", "Pack", p.position(), 4, 15, 1);
            else if (rod.equals("skull")) {
                Vec3 d = p.getLookAngle();
                Powers.summon(p, "wither_skull", p.getEyePosition().add(d.scale(2)),
                    "{dangerous:1b,acceleration_power:0.1d,Motion:[" + d.x + "," + d.y + "," + d.z + "]}");
            } else if (rod.equals("null")) Powers.on(p, t -> Powers.minions(p, "husk", "Null", t.position(), 2, 10, 0));
            else if (rod.equals("horn")) Powers.allies(p, 16, a -> {
                Powers.fx(a, MobEffects.RESISTANCE, 10, 1); Powers.fx(a, MobEffects.REGENERATION, 10, 1); Powers.fx(a, MobEffects.STRENGTH, 10, 0); });
            else if (rod.equals("cart")) Powers.carts(p, hit, 1);
            else if (rod.equals("nuke")) {
                for (int x = -1; x <= 1; x++)
                    for (int z = -1; z <= 1; z++) tnt(p, hit.add(x * 2, 1, z * 2), 2);
            } else {
                ServerLevel world = (ServerLevel) p.level();
                for (LivingEntity e : near(p, hit, 2.5))
                    e.hurtServer(world, world.damageSources().indirectMagic(p, p), 30);
                particles(p, "minecraft:sonic_boom", hit, 0.2, 3, 8);
            }
            return InteractionResult.SUCCESS;
        });
    }

    static List<LivingEntity> near(ServerPlayer p, Vec3 at, double r) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().move(at.subtract(p.position())).inflate(r),
            e -> e != p && e.isAlive() && !e.isAlliedTo(p) && !isMinion(p, e));
    }

    static void particles(ServerPlayer p, String type, Vec3 at, double spread, double height, int count) {
        KitManager.run(p, String.format(Locale.ROOT, "particle %s %.2f %.2f %.2f %.2f %.2f %.2f 0 %d force",
            type, at.x, at.y, at.z, spread, height, spread, count));
    }

    static void tnt(ServerPlayer p, Vec3 at, int fuse) {
        PrimedTnt t = new PrimedTnt(p.level(), at.x, at.y, at.z, p);
        t.setFuse(fuse);
        p.level().addFreshEntity(t);
        TNT.add(t);
    }

    static void launch(ServerPlayer p, LivingEntity e, Vec3 velocity) {
        e.setDeltaMovement(velocity);
        if (e instanceof ServerPlayer other) other.connection.send(new ClientboundSetEntityMotionPacket(other));
    }

    private static void tick(ServerPlayer p, State s) {
        // minions chase the nearest enemy
        var foe = nearest(p, 30).orElse(null);
        for (var m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40), m -> isMinion(p, m))) m.setTarget(foe);
        if (s.lifesteal > 0) s.lifesteal--;
        if (s.execution > 0) s.execution--;
        if (s.tornado > 0) {
            s.tornado--;
            for (Projectile pr : p.level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(5), pr -> pr.getOwner() != p))
                pr.setDeltaMovement(pr.position().subtract(p.position()).normalize().scale(1.5));
            if (s.tornado % 4 == 0) particles(p, "minecraft:happy_villager", p.position().add(0, 1, 0), 2, 1, 30);
        }
        if (s.arenaTicks > 0) {
            s.arenaTicks--;
            for (LivingEntity e : near(p, s.arena, s.arenaRadius)) {
                Powers.fx(e, MobEffects.SLOWNESS, 1, 0);
                if (e instanceof ServerPlayer flyer) flyer.stopFallFlying();
                if (e instanceof ServerPlayer o) o.getCooldowns().addCooldown(new net.minecraft.world.item.ItemStack(Items.ENDER_PEARL), 20);
            }
            if (s.arenaTicks % 5 == 0) for (int i = 0; i < 24; i++)
                particles(p, "minecraft:flame", Powers.ring(s.arena, i, 24, s.arenaRadius), 0.1, 0.5, 2);
        }
        Powers.tick(p, s);
        if (now % 10 == 0) switch (s.kit) {
            case "flame" -> Powers.fx(p, MobEffects.FIRE_RESISTANCE, 2, 0);
            case "spoke" -> {
                p.removeEffect(MobEffects.WITHER); p.removeEffect(MobEffects.SLOWNESS); p.removeEffect(MobEffects.POISON);
                if (p.isShiftKeyDown() || p.getHealth() < p.getMaxHealth() * 0.4f) Powers.fx(p, MobEffects.INVISIBILITY, 1, 0);
            }
            case "parrot" -> Powers.each(p, 30, e -> Powers.fx(e, MobEffects.GLOWING, 1, 0));
            case "shoebilly" -> Powers.each(p, 50, e -> { if (p.distanceTo(e) > 15) Powers.fx(e, MobEffects.GLOWING, 1, 0); });
            case "zam" -> {
                if (p.isBlocking()) Powers.fx(p, MobEffects.RESISTANCE, 1, 0);
                Powers.allies(p, 10, a -> { if (a != p) { Powers.fx(a, MobEffects.RESISTANCE, 2, 0); Powers.fx(a, MobEffects.REGENERATION, 3, 0); } });
            }
            case "manepear" -> { if (p.getMainHandItem().is(Items.NETHERITE_SPEAR)) Powers.fx(p, MobEffects.SPEED, 1, 0); }
            default -> {}
        }
        if (s.kit.equals("shoebilly") && p.isFallFlying()) Powers.fx(p, MobEffects.SPEED, 1, 1);
        if (!s.kit.equals("wemmbu")) return;
        // Gravity Slam
        if (p.onGround()) {
            if (s.fall > 5) {
                for (LivingEntity e : near(p, p.position(), 6)) launch(p, e, new Vec3(0, 1.0, 0));
                particles(p, "minecraft:dragon_breath{power:1.0}", p.position(), 3, 0.2, 150);
            }
            s.fall = 0;
        } else {
            s.fall = p.fallDistance;
            // Aerial Momentum
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, 10, 1, false, false));
        }
        // Artillery Immunity: brace only as your own TNT explodes, so wind charges still work
        for (PrimedTnt t : TNT)
            if (t.getOwner() == p && t.getFuse() <= 1) s.braced = 3;
        p.getAttribute(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE).setBaseValue(s.braced > 0 ? 1 : 0);
        if (s.braced > 0) s.braced--;
        // Time-Warp
        if (s.overclock > 0) {
            s.overclock--;
            for (LivingEntity e : near(p, p.position(), 8))
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 10, 2));
            for (Projectile pr : p.level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(6),
                    pr -> pr.getOwner() == p && pr.tickCount == 1))
                pr.setDeltaMovement(pr.getDeltaMovement().scale(1.5));
            if (s.overclock % 5 == 0) particles(p, "minecraft:witch", p.position(), 4, 1, 40);
        }
    }

    // Zero cooldown on everything
    public static void activate(ServerPlayer p, int slot) {
        State s = STATES.get(p.getUUID());
        if (s == null || p.isSpectator()) return;
        current = p.getUUID();
        if (slot == 7) { if (s.kit.equals("wemmbu")) Destroyer.start(p); return; }
        if (slot == 6) { if (s.kit.equals("wemmbu")) Powers.annihilation(p, s); return; }
        if (slot < 5) { Powers.use(p, s, slot); return; }
        if (s.overdrive > 0) Powers.slash(p, 6, 0.3, 10);
        switch (slot) {
            case 0 -> { // R: Orbital Strike
                Vec3 hit = p.pick(100, 1f, false).getLocation();
                beam(p, hit);
                later(20, () -> strike(p, hit, 10, 4));
            }
            case 1 -> { // G: Sky-Launch
                particles(p, "minecraft:gust", p.position(), 1, 0.5, 12);
                launch(p, p, new Vec3(0, 2.4, 0));
            }
            case 2 -> { // V: Time-Warp
                p.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 2));
                p.addEffect(new MobEffectInstance(MobEffects.HASTE, 120, 2));
                s.overclock = 120;
            }
            case 3 -> // X: Mace Blink above the nearest enemy
                nearest(p, 32).ifPresent(e -> {
                    p.teleportTo(e.getX(), e.getY() + 6, e.getZ());
                    particles(p, "minecraft:portal", e.position().add(0, 6, 0), 0.5, 0.5, 60);
                });
            case 4 -> { // Z: Zero-Day Orbital Apocalypse
                Vec3 hit = p.pick(100, 1f, false).getLocation();
                beam(p, hit);
                for (int wave = 0; wave < 3; wave++) {
                    double radius = 10 * (wave + 1);
                    later(20 + wave * 15, () -> {
                        for (LivingEntity e : near(p, hit, 30)) launch(p, e, new Vec3(0, 1.1, 0));
                        strike(p, hit, 24, radius);
                    });
                }
                p.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 3));
                p.addEffect(new MobEffectInstance(MobEffects.HASTE, 200, 3));
            }
            case 5 -> { // Mace Click Aura
                if (isMaceUser(s.kit) && p.getMainHandItem().is(Items.MACE))
                    nearest(p, 6.5).ifPresent(e -> Powers.smash(p, s, e));
            }
            default -> {}
        }
    }

    static Optional<LivingEntity> nearest(ServerPlayer p, double range) {
        return near(p, p.position(), range).stream()
            .filter(e -> p.distanceToSqr(e) <= range * range)
            .min(Comparator.comparingDouble(p::distanceToSqr));
    }

    private static void beam(ServerPlayer p, Vec3 hit) {
        particles(p, "minecraft:end_rod", hit.add(0, 20, 0), 0.1, 10, 600);
        particles(p, "minecraft:dust{color:[0.6,0.2,1.0],scale:3}", hit.add(0, 20, 0), 0.3, 10, 600);
        KitManager.run(p, "playsound minecraft:block.note_block.chime master @a ~ ~ ~ 4 1");
    }

    private static void strike(ServerPlayer p, Vec3 hit, int count, double radius) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            Vec3 at = hit.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            tnt(p, at.add(0, 12, 0), 30);
            if (i % 4 == 0)
                KitManager.run(p, String.format(Locale.ROOT, "summon lightning_bolt %.2f %.2f %.2f", at.x, at.y, at.z));
        }
    }
}
