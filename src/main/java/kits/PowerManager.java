package kits;

import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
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
    private static final class State {
        final int[] ready = new int[4];
        double fall;
        int overclock, braced;
        boolean rapid;
    }
    private record Task(int at, Runnable run) {}
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<PrimedTnt> TNT = new ArrayList<>();
    private static int now;

    static void setKit(ServerPlayer p) { STATES.put(p.getUUID(), new State()); }
    static void clear(ServerPlayer p) {
        STATES.remove(p.getUUID());
        p.getAttribute(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE).setBaseValue(0);
    }
    private static void later(int ticks, Runnable r) { TASKS.add(new Task(now + ticks, r)); }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            now++;
            var due = TASKS.stream().filter(t -> t.at() <= now).toList();
            TASKS.removeAll(due);
            due.forEach(t -> t.run().run());
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                State s = STATES.get(p.getUUID());
                if (s != null) tick(p, s);
            }
            TNT.removeIf(t -> t.isRemoved());
        });
        // Zero fall damage, and no damage from your own explosions
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
            !(STATES.containsKey(entity.getUUID()) && (source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_EXPLOSION) && source.getEntity() == entity)));
        UseItemCallback.EVENT.register((player, level, hand) -> {
            var data = player.getItemInHand(hand).get(DataComponents.CUSTOM_DATA);
            if (data == null || !data.copyTag().contains("us_rod")) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            if (!STATES.containsKey(p.getUUID())) return InteractionResult.PASS;
            Vec3 hit = p.pick(100, 1f, false).getLocation();
            if (data.copyTag().getStringOr("us_rod", "").equals("nuke")) {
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

    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double r) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().move(at.subtract(p.position())).inflate(r),
            e -> e != p && e.isAlive() && !e.isAlliedTo(p));
    }

    private static void particles(ServerPlayer p, String type, Vec3 at, double spread, double height, int count) {
        KitManager.run(p, String.format(Locale.ROOT, "particle %s %.2f %.2f %.2f %.2f %.2f %.2f 0 %d force",
            type, at.x, at.y, at.z, spread, height, spread, count));
    }

    private static void tnt(ServerPlayer p, Vec3 at, int fuse) {
        PrimedTnt t = new PrimedTnt(p.level(), at.x, at.y, at.z, p);
        t.setFuse(fuse);
        p.level().addFreshEntity(t);
        TNT.add(t);
    }

    private static void launch(ServerPlayer p, LivingEntity e, Vec3 velocity) {
        e.setDeltaMovement(velocity);
        if (e instanceof ServerPlayer other) other.connection.send(new ClientboundSetEntityMotionPacket(other));
    }

    private static void tick(ServerPlayer p, State s) {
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

    public static void activate(ServerPlayer p, int slot) {
        State s = STATES.get(p.getUUID());
        if (s == null || slot < 0 || slot > 3 || p.isSpectator() || now < s.ready[slot]) return;
        int cooldown = 0;
        switch (slot) {
            case 0 -> { // R: Orbital Strike. Sneak + R toggles rapid fire
                if (p.isShiftKeyDown()) { s.rapid = !s.rapid; cooldown = 10; break; }
                Vec3 hit = p.pick(100, 1f, false).getLocation();
                particles(p, "minecraft:end_rod", hit.add(0, 20, 0), 0.1, 10, 600);
                particles(p, "minecraft:dust{color:[0.6,0.2,1.0],scale:3}", hit.add(0, 20, 0), 0.3, 10, 600);
                KitManager.run(p, "playsound minecraft:block.note_block.chime master @a ~ ~ ~ 4 1");
                later(20, () -> {
                    for (int i = 0; i < 10; i++) {
                        double a = i * Math.PI / 5;
                        tnt(p, hit.add(Math.cos(a) * 4, 12, Math.sin(a) * 4), 30);
                    }
                    KitManager.run(p, String.format(Locale.ROOT, "summon lightning_bolt %.2f %.2f %.2f", hit.x, hit.y, hit.z));
                });
                cooldown = s.rapid ? 40 : 200;
            }
            case 1 -> { // G: Sky-Launch
                particles(p, "minecraft:gust", p.position(), 1, 0.5, 12);
                launch(p, p, new Vec3(0, 2.4, 0));
                cooldown = 120;
            }
            case 2 -> { // V: Time-Warp
                p.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 2));
                p.addEffect(new MobEffectInstance(MobEffects.HASTE, 120, 2));
                s.overclock = 120;
                cooldown = 400;
            }
            case 3 -> { // X: Mace Blink
                Vec3 look = p.getLookAngle();
                var target = near(p, p.position(), 24).stream()
                    .filter(e -> e.getEyePosition().subtract(p.getEyePosition()).normalize().dot(look) > 0.95)
                    .min(Comparator.comparingDouble(p::distanceToSqr));
                if (target.isEmpty()) return;
                LivingEntity e = target.get();
                p.teleportTo(e.getX(), e.getY() + 6, e.getZ());
                particles(p, "minecraft:portal", e.position().add(0, 6, 0), 0.5, 0.5, 60);
                cooldown = 160;
            }
        }
        s.ready[slot] = now + cooldown;
    }
}
