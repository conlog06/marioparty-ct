package de.crafterteam.marioparty.world;

import de.crafterteam.marioparty.MarioParty;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;

import java.util.Random;

/**
 * Leere Party-Welt, alles vom Plugin gebaut. Jedes Spiel (id 0, 1, …) hat seinen eigenen Streifen (x = id × 2000):
 * Wartebereich (x, -400), Spielbrett (x, 0) und Minigame-Arena (x + 600, 0).
 */
public final class PartyWorld {

    public static final String NAME = "marioparty";
    public static final int Y = 64;
    public static final int SPACING = 2000;

    private final MarioParty plugin;
    private World world;

    public PartyWorld(MarioParty plugin) {
        this.plugin = plugin;
    }

    public void load() {
        world = Bukkit.getWorld(NAME);
        if (world == null) world = new WorldCreator(NAME).generator(new VoidGenerator()).createWorld();
        if (world == null) {
            plugin.getLogger().severe("Party-Welt konnte nicht erstellt werden!");
            return;
        }
        world.setDifficulty(Difficulty.NORMAL);
        world.setTime(6000);
        world.setStorm(false);
        world.setThundering(false);
        world.setAutoSave(false);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            world.setTime(6000);
            world.setStorm(false);
        }, 200L, 200L);
    }

    public World world() {
        return world;
    }

    public Location boardOrigin(int game) {
        return new Location(world, game * SPACING, Y, 0);
    }

    public Location arenaCenter(int game) {
        return new Location(world, game * SPACING + 600.5, Y + 6, 0.5);
    }

    public Location waitingSpawn(int game) {
        String s = plugin.getConfig().getString("waiting-spawn", "");
        Location custom = Locs.parse(s);
        if (custom != null) return custom;
        return new Location(world, game * SPACING + 0.5, Y + 1, -399.5, 0, 0);
    }

    /** Runde Insel mit Bühne, Säulen und Lampen – wird nur gebaut, wenn kein eigener Wartebereich gesetzt ist. */
    public void buildWaitingArea(int game) {
        if (world == null || Locs.parse(plugin.getConfig().getString("waiting-spawn", "")) != null) return;
        Builder b = plugin.builder();
        int cx = game * SPACING, cz = -400, y = Y;
        if (world.getBlockAt(cx, y, cz).getType() == Material.WHITE_CONCRETE) return; // schon gebaut
        Material[] ring = {Material.RED_CONCRETE, Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE,
                Material.LIGHT_BLUE_CONCRETE, Material.BLUE_CONCRETE, Material.PURPLE_CONCRETE, Material.MAGENTA_CONCRETE};
        b.disk(world, cx, y - 2, cz, 17, Material.DIRT);
        b.disk(world, cx, y - 1, cz, 17, Material.DIRT);
        b.disk(world, cx, y, cz, 17, Material.GRASS_BLOCK);
        // bunte Sternplatte in der Mitte
        for (int x = -7; x <= 7; x++)
            for (int z = -7; z <= 7; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 7.4) continue;
                double ang = Math.atan2(z, x) + Math.PI;
                Material m = d < 1.5 ? Material.WHITE_CONCRETE : ring[(int) (ang / (Math.PI * 2) * ring.length) % ring.length];
                b.set(world, cx + x, y, cz + z, m);
            }
        // Rand aus Quarz + Lampen
        for (int i = 0; i < 360; i += 3) {
            double a = Math.toRadians(i);
            int x = cx + (int) Math.round(Math.cos(a) * 16), z = cz + (int) Math.round(Math.sin(a) * 16);
            b.set(world, x, y + 1, z, Material.QUARTZ_SLAB);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(i * 45 + 22.5);
            int x = cx + (int) Math.round(Math.cos(a) * 12), z = cz + (int) Math.round(Math.sin(a) * 12);
            b.fill(world, x, y + 1, z, x, y + 3, z, Material.QUARTZ_PILLAR);
            b.set(world, x, y + 4, z, Material.SEA_LANTERN);
        }
        // ein paar Bäume und Blumen
        Random r = new Random(7);
        for (int i = 0; i < 40; i++) {
            int x = cx + r.nextInt(31) - 15, z = cz + r.nextInt(31) - 15;
            double d = Math.hypot(x - cx, z - cz);
            if (d < 9 || d > 14.5) continue;
            Material f = switch (r.nextInt(5)) {
                case 0 -> Material.POPPY;
                case 1 -> Material.DANDELION;
                case 2 -> Material.CORNFLOWER;
                case 3 -> Material.ALLIUM;
                default -> Material.SHORT_GRASS;
            };
            b.set(world, x, y + 1, z, f);
        }
    }
}
