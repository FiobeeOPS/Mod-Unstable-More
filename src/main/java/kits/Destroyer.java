package kits;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

// Civilization Destroyer: sky beam, black hole, 1000-wide crater, 3 days of heat
final class Destroyer {
    private static final int RADIUS = 500, DEPTH = 90;
    private record Heat(int x, int z, long until, UUID owner) {}
    private static final class Job {
        ServerPlayer owner;
        Vec3 at, hole;
        String tag;
        int age;
        Crater crater;
    }
    private static final List<Heat> ZONES = new ArrayList<>();
    private record Crater(Vec3 at, List<int[]> pending) {}
    private static final List<Crater> CRATERS = new ArrayList<>();
    private static Job job;
    private static int count;

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Destroyer::tick);
        ServerLifecycleEvents.SERVER_STARTED.register(Destroyer::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            saveCraters(server);
            job = null;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) ->
            {
            dispatcher.register(Commands.literal("unstabledoom").executes(c -> {
                start(c.getSource().getPlayerOrException());
                return 1;
            }));
            dispatcher.register(Commands.literal("unstablecool").executes(c -> {
                ZONES.clear();
                CRATERS.clear();
                saveCraters(c.getSource().getServer());
                save(c.getSource().getServer());
                return 1;
            }));
            });
    }

    // heat zones are kept in a file in the world folder, so they survive a restart
    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("unstablesmp_heat.txt");
    }
    private static void save(MinecraftServer server) {
        try {
            Files.write(file(server), ZONES.stream()
                .map(h -> h.x() + ";" + h.z() + ";" + h.until() + ";" + h.owner()).toList());
        } catch (Exception e) { e.printStackTrace(); }
    }
    private static Path craterFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("unstablesmp_craters.txt");
    }
    private static void saveCraters(MinecraftServer server) {
        try {
            List<String> lines = new ArrayList<>();
            for (Crater c : CRATERS) {
                StringBuilder line = new StringBuilder(c.at().x + ";" + c.at().y + ";" + c.at().z + ";");
                for (int[] chunk : c.pending()) line.append(chunk[0]).append(',').append(chunk[1]).append(' ');
                lines.add(line.toString());
            }
            Files.write(craterFile(server), lines);
        } catch (Exception e) { e.printStackTrace(); }
    }
    private static void loadCraters(MinecraftServer server) {
        CRATERS.clear();
        try {
            if (Files.exists(craterFile(server)))
                for (String line : Files.readAllLines(craterFile(server))) {
                    String[] a = line.split(";");
                    if (a.length < 4) continue;
                    List<int[]> pending = new ArrayList<>();
                    for (String pair : a[3].trim().split(" ")) {
                        String[] xz = pair.split(",");
                        pending.add(new int[]{Integer.parseInt(xz[0]), Integer.parseInt(xz[1])});
                    }
                    CRATERS.add(new Crater(new Vec3(Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2])), pending));
                }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void load(MinecraftServer server) {
        loadCraters(server);
        ZONES.clear();
        try {
            if (Files.exists(file(server)))
                for (String line : Files.readAllLines(file(server))) {
                    String[] a = line.split(";");
                    ZONES.add(new Heat(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Long.parseLong(a[2]), UUID.fromString(a[3])));
                }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void command(MinecraftServer server, String text) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), text);
    }

    static void start(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();
        if (job != null || level != level.getServer().overworld()) return;
        Job j = new Job();
        j.owner = p;
        j.at = p.pick(200, 1f, false).getLocation();
        j.hole = j.at.add(0, 200, 0);
        j.tag = "usbh" + (count++) + "_" + p.getId();
        // chunks sorted from the centre outwards
        List<int[]> list = new ArrayList<>();
        int cx = (int) Math.floor(j.at.x) >> 4, cz = (int) Math.floor(j.at.z) >> 4, r = RADIUS / 16 + 1;
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++)
                if (x * x + z * z <= r * r) list.add(new int[]{cx + x, cz + z, x * x + z * z});
        list.sort(Comparator.comparingInt(a -> a[2]));
        j.crater = new Crater(j.at, list);
        job = j;
        command(level.getServer(), "title @a title {text:\"CIVILIZATION DESTROYER\",color:\"dark_purple\",bold:true}");
        double height = level.getMaxY() + 1 - j.at.y;
        Powers.pillar(p, j.tag + "beam", j.at, "white_concrete", 10, height);
        Powers.pillar(p, j.tag + "beam", j.at, "purple_stained_glass", 20, height);
        model(j);
    }

    // every cube sits at the hole's centre and is offset by its transformation, so turning it makes it orbit
    private static void cube(Job j, String extra, String block, double x, double y, double z, double sx, double sy) {
        Powers.summon(j.owner, "item_display", j.hole, String.format(Locale.ROOT,
            "{Tags:[\"usbeam\",\"%s\"%s],teleport_duration:2,view_range:30f,brightness:{sky:15,block:%d},"
            + "item:{id:\"minecraft:%s\",count:1},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
            + "translation:[%.2ff,%.2ff,%.2ff],scale:[%.1ff,%.1ff,%.1ff]}}",
            j.tag, extra, block.equals("black_concrete") ? 0 : 15, block, x, y, z, sx, sy, sx));
    }

    private static void model(Job j) {
        // black core: a solid cube inside a shell of smaller cubes
        cube(j, "", "black_concrete", 0, 0, 0, 13, 13);
        for (int layer = -6; layer <= 6; layer++) {
            double phi = layer * Math.PI / 14, ring = 10 * Math.cos(phi), y = 10 * Math.sin(phi);
            int n = (int) Math.ceil(2 * Math.PI * ring / 4);
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n;
                cube(j, "", "black_concrete", ring * Math.cos(a), y, ring * Math.sin(a), 4, 4);
            }
        }
        // tilted accretion disk, white-hot inside and orange outside
        String disk = ",\"" + j.tag + "disk\"";
        String[] colours = {"ochre_froglight", "shroomlight", "magma_block", "orange_stained_glass"};
        for (int band = 0; band < 4; band++) {
            double radius = 17 + band * 4;
            for (int i = 0; i < 48; i++) {
                double a = i * 2 * Math.PI / 48 + band * 0.07;
                cube(j, disk, colours[band], radius * Math.cos(a), radius * Math.sin(a) * 0.22, radius * Math.sin(a), 3, 0.8);
            }
        }
        // bright halo arching over the core
        for (int i = 0; i < 48; i++) {
            double a = i * 2 * Math.PI / 48;
            cube(j, "", "shroomlight", 13.5 * Math.cos(a), 13.5 * Math.sin(a), 0, 1.5, 1.5);
        }
    }

    // is this player standing inside a Destroyer crater that is still hot?
    static boolean inCrater(ServerPlayer p) {
        return p.level() == p.level().getServer().overworld()
            && ZONES.stream().anyMatch(h -> Math.hypot(p.getX() - h.x(), p.getZ() - h.z()) <= RADIUS);
    }

    static void cancel(ServerPlayer p) {
        if (job != null && job.owner.getUUID().equals(p.getUUID())) {
            remove(p.level().getServer(), job);
            CRATERS.remove(job.crater);
            job = null;
        }
    }

    private static void remove(MinecraftServer server, Job j) {
        command(server, "kill @e[type=item_display,tag=" + j.tag + "]");
        command(server, "kill @e[type=item_display,tag=" + j.tag + "beam]");
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        long time = level.getGameTime();
        if (time % 10 == 0 && !ZONES.isEmpty()) heat(server, level, time);
        if (!CRATERS.isEmpty()) absorb(server, level, time);
        if (job == null) return;
        Job j = job;
        j.age++;
        String all = "execute as @e[type=item_display,tag=" + j.tag;
        if (j.age <= 100) { // descend down the beam
            j.hole = j.hole.add(0, -1.4, 0);
            command(server, all + "] at @s run tp @s ~ ~-1.4 ~");
        }
        if (j.age % 2 == 0) command(server, all + "disk] at @s run tp @s ~ ~ ~ ~9 ~");
        if (j.age == 100) command(server, "kill @e[type=item_display,tag=" + j.tag + "beam]");
        suck(server, level, j);
        if (j.age < 100) return;
        if (j.age == 100) {
            CRATERS.add(j.crater);
            saveCraters(server);
        }
        if (j.age % 5 == 0) command(server, "title " + j.owner.getStringUUID()
            + " actionbar {text:\"Black hole absorbing\",color:\"light_purple\"}");
        if (j.age > 400) {
            for (int r = 40; r <= RADIUS; r += 40)
                for (int i = 0; i < 40; i++)
                    command(server, "particle minecraft:explosion_emitter " + Powers.xyz(Powers.ring(j.at.add(0, 3, 0), i, 40, r)) + " 3 3 3 0 3 force");
            command(server, "playsound minecraft:entity.generic.explode master @a ~ ~ ~ 1000 0.4 1");
            remove(server, j);
            command(server, "particle minecraft:explosion_emitter " + Powers.xyz(j.hole) + " 30 30 30 0 200 force");
            Powers.nuke(j.owner, new PowerManager.State(), j.at);
            ZONES.add(new Heat((int) j.at.x, (int) j.at.z, time + 72000, j.owner.getUUID()));
            save(server);
            job = null;
        }
    }

    private static void suck(MinecraftServer server, ServerLevel level, Job j) {
        if (j.age % 2 != 0) return;
        // matter spiralling into the hole
        for (int i = 0; i < 24; i++) {
            double r = 55 - (j.age * 2 + i * 7) % 45;
            Vec3 v = Powers.ring(j.hole, i * 3 + j.age, 72, r).add(0, (i % 5 - 2) * r / 12, 0);
            String type = i % 3 == 0 ? "reverse_portal" : i % 3 == 1 ? "squid_ink" : "end_rod";
            command(server, "particle minecraft:" + type + " " + Powers.xyz(v) + " 1 1 1 0 6 force");
        }
        // ground torn up into the sky
        for (int i = 0; i < 3; i++) {
            int x = (int) (j.at.x + Math.random() * 120 - 60), z = (int) (j.at.z + Math.random() * 120 - 60);
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
            var state = level.getBlockState(pos);
            if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) continue;
            var debris = FallingBlockEntity.fall(level, pos, state);
            debris.setNoGravity(true);
            debris.setDeltaMovement(j.hole.subtract(debris.position()).normalize().scale(1.5));
        }
        List<Entity> entities = new ArrayList<>();
        level.getAllEntities().forEach(entities::add);
        for (Entity e : entities) {
            if (e == j.owner || e instanceof Display) continue;
            if (e instanceof ServerPlayer o && (o.isCreative() || o.isSpectator())) continue;
            if (Math.hypot(e.getX() - j.at.x, e.getZ() - j.at.z) > RADIUS) continue;
            Vec3 to = j.hole.subtract(e.position());
            if (to.length() < 18) {
                if (e instanceof LivingEntity living) living.hurtServer(level, level.damageSources().fellOutOfWorld(), 1000);
                else e.discard();
                continue;
            }
            e.setDeltaMovement(to.normalize().scale(e instanceof FallingBlockEntity ? 1.5 : 0.6));
            if (e instanceof ServerPlayer o) o.connection.send(new ClientboundSetEntityMotionPacket(o));
        }
    }

    // Only chunks that are already loaded are destroyed, nearest the centre first.
    // The rest wait until someone travels there, so nothing is force-loaded.
    private static void absorb(MinecraftServer server, ServerLevel level, long time) {
        Runtime jvm = Runtime.getRuntime();
        long free = jvm.maxMemory() - jvm.totalMemory() + jvm.freeMemory();
        if (free < jvm.maxMemory() / 4) return; // let lighting and saving catch up first
        int done = 0;
        for (Crater crater : CRATERS) {
            var pending = crater.pending().iterator();
            while (pending.hasNext() && done < 1) {
                int[] chunk = pending.next();
                if (!level.hasChunk(chunk[0], chunk[1])) continue;
                devour(level, crater.at(), chunk);
                done++;
                pending.remove();
            }
        }
        CRATERS.removeIf(c -> c.pending().isEmpty());
        if (time % 1200 == 0) saveCraters(server);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        // 18 = update clients only, so water and sand do not pour back in
        level.setBlock(pos, block.defaultBlockState(), 18);
    }

    private static void devour(ServerLevel level, Vec3 at, int[] chunk) {
        var random = level.getRandom();
        for (int x = chunk[0] * 16; x < chunk[0] * 16 + 16; x++)
            for (int z = chunk[1] * 16; z < chunk[1] * 16 + 16; z++) {
                double d = Math.hypot(x - at.x, z - at.z) / RADIUS;
                if (d > 1) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                double bowl = at.y - DEPTH * (1 - d * d) + 2 * Math.sin(x * 0.07) + 2 * Math.cos(z * 0.05);
                if (d > 0.85) bowl += Math.max(0, top - bowl) * (d - 0.85) / 0.15; // soft rim
                int floor = Math.max((int) Math.min(top, bowl), level.getMinY() + 3);
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int y = top; y > floor; y--) {
                    var state = level.getBlockState(pos.set(x, y, z));
                    if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) continue;
                    set(level, pos, Blocks.AIR);
                }
                // skip past holes and tree trunks to real ground, then scorch it
                pos.set(x, floor, z);
                for (int n = 0; n < 20; n++) {
                    var state = level.getBlockState(pos);
                    if (!state.isAir() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) break;
                    if (!state.isAir()) set(level, pos, Blocks.AIR);
                    pos.move(0, -1, 0);
                }
                if (level.getBlockState(pos).getDestroySpeed(level, pos) < 0) continue;
                float roll = random.nextFloat();
                set(level, pos, roll < 0.04f ? Blocks.MAGMA_BLOCK : roll < 0.3f ? Blocks.BASALT
                    : roll < 0.6f ? Blocks.OBSIDIAN : Blocks.BLACKSTONE);
                if (random.nextFloat() < 0.05f && level.getBlockState(pos.move(0, 1, 0)).isAir()) set(level, pos, Blocks.FIRE);
            }
    }

    private static void heat(MinecraftServer server, ServerLevel level, long time) {
        if (ZONES.removeIf(h -> time >= h.until())) save(server);
        List<Entity> entities = new ArrayList<>();
        level.getAllEntities().forEach(entities::add);
        for (Heat h : ZONES) {
            // steam rising off the hot ground around each player, Creative included
            for (ServerPlayer o : level.players()) {
                if (Math.hypot(o.getX() - h.x(), o.getZ() - h.z()) > RADIUS) continue;
                for (int i = 0; i < 60; i++) {
                    int x = (int) (o.getX() + Math.random() * 128 - 64), z = (int) (o.getZ() + Math.random() * 128 - 64);
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    String type = i % 3 == 0 ? "campfire_cosy_smoke" : i % 3 == 1 ? "cloud" : "white_smoke";
                    command(server, "particle minecraft:" + type + " " + x + " " + (y + 1) + " " + z + " 1 1 1 0.02 6 force");
                    if (i % 10 == 0) command(server, "particle minecraft:lava " + x + " " + (y + 0.2) + " " + z + " 1 0 1 0 4 force");
                }
            }
            for (Entity e : entities) {
                if (e instanceof Display || e.isRemoved()) continue;
                if (Math.hypot(e.getX() - h.x(), e.getZ() - h.z()) > RADIUS) continue;
                if (e instanceof ItemEntity) { e.discard(); continue; }
                if (!(e instanceof LivingEntity living) || !living.isAlive()) continue;
                if (e instanceof ServerPlayer o && (o.isCreative() || o.isSpectator())) continue;
                if (e.getUUID().equals(h.owner()) || PowerManager.isWemmbu(e.getUUID())) continue;
                living.igniteForSeconds(8);
                living.hurtServer(level, level.damageSources().fellOutOfWorld(), 8);
            }
        }
    }
}
