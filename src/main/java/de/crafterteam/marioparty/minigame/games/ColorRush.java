package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

/** Farbenrausch (BlockParty): Farbe ansagen, alles andere verschwindet. Immer schneller. */
public final class ColorRush extends Minigame {

    private record Col(Material block, String name, String tag) {
    }

    private static final Col[] COLORS = {
            new Col(Material.RED_CONCRETE, "Rot", "<#EF4444>"), new Col(Material.ORANGE_CONCRETE, "Orange", "<#F97316>"),
            new Col(Material.YELLOW_CONCRETE, "Gelb", "<#FACC15>"), new Col(Material.LIME_CONCRETE, "Hellgrün", "<#84CC16>"),
            new Col(Material.LIGHT_BLUE_CONCRETE, "Hellblau", "<#38BDF8>"), new Col(Material.BLUE_CONCRETE, "Blau", "<#3B82F6>"),
            new Col(Material.PURPLE_CONCRETE, "Lila", "<#A855F7>"), new Col(Material.PINK_CONCRETE, "Pink", "<#EC4899>")};
    private static final int TILES = 8, TILE = 3, HALF = TILES * TILE / 2;

    private final Random random = new Random();
    private Col target, second, shown;
    private final de.crafterteam.marioparty.minigame.PowerUps powerUps;
    private int phaseEnd, roundNo;
    private boolean removed;

    public ColorRush(MinigameRunner run) {
        super(run);
        powerUps = new de.crafterteam.marioparty.minigame.PowerUps(run, 10, 7, de.crafterteam.marioparty.minigame.PowerUps.Type.SPEED, de.crafterteam.marioparty.minigame.PowerUps.Type.JUMP, de.crafterteam.marioparty.minigame.PowerUps.Type.FEATHER);
    }

    private boolean keep(Material m) {
        return m == target.block || second != null && m == second.block;
    }

    @Override
    public int duration() {
        return 150;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        pattern(b, w);
    }

    private void pattern(Builder b, World w) {
        int y = run.floorY();
        int sx = run.cx() - HALF, sz = run.cz() - HALF;
        boolean hasTarget = false;
        Material[][] grid = new Material[TILES][TILES];
        for (int tx = 0; tx < TILES; tx++)
            for (int tz = 0; tz < TILES; tz++) {
                Col c = COLORS[random.nextInt(COLORS.length)];
                grid[tx][tz] = c.block;
                if (target != null && c == target) hasTarget = true;
            }
        if (target != null && !hasTarget) grid[random.nextInt(TILES)][random.nextInt(TILES)] = target.block;
        if (second != null) grid[random.nextInt(TILES)][random.nextInt(TILES)] = second.block;
        for (int tx = 0; tx < TILES; tx++)
            for (int tz = 0; tz < TILES; tz++)
                for (int dx = 0; dx < TILE; dx++)
                    for (int dz = 0; dz < TILE; dz++) {
                        if (b != null) b.set(w, sx + tx * TILE + dx, y, sz + tz * TILE + dz, grid[tx][tz]);
                        else w.getBlockAt(sx + tx * TILE + dx, y, sz + tz * TILE + dz).setType(grid[tx][tz], false);
                    }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 6);
    }

    @Override
    public void start() {
        nextColor(1);
    }

    private void nextColor(int t) {
        roundNo++;
        removed = false;
        target = COLORS[random.nextInt(COLORS.length)];
        // ab Runde 4: Farbtäuschung (Name zählt, nicht die Schriftfarbe), ab Runde 6 manchmal zwei Farben
        shown = roundNo >= 4 && random.nextInt(100) < 35 ? COLORS[random.nextInt(COLORS.length)] : target;
        second = null;
        if (roundNo >= 6 && random.nextInt(100) < 40) {
            do second = COLORS[random.nextInt(COLORS.length)]; while (second == target);
        }
        pattern(null, run.world());
        int ticks = Math.max(30, 100 - roundNo * 8);
        phaseEnd = t + ticks;
        String label = shown.tag + "<b>" + target.name + (second != null ? " <txt>oder " + second.tag + "<b>" + second.name : "");
        ItemStack it = Items.make(shown == target ? target.block : Material.PAPER, "mg", label);
        for (Player p : run.alive()) {
            for (int i = 0; i < 9; i++) p.getInventory().setItem(i, it);
            Msg.title(p, label, shown != target ? "<bad>Achtung: Der Name zählt!" : "<mut>Stell dich auf diese Farbe!", ticks / 2);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 0.8f + roundNo * 0.05f);
        }
    }

    @Override
    public void tick(int t) {
        if (target != null && !removed) powerUps.tick(t, run.floorY());
        if (target == null) return;
        if (!removed && t >= phaseEnd) {
            removed = true;
            int y = run.floorY();
            for (int x = -HALF; x < HALF; x++)
                for (int z = -HALF; z < HALF; z++) {
                    var b = run.world().getBlockAt(run.cx() + x, y, run.cz() + z);
                    if (!keep(b.getType())) b.setType(Material.AIR, false);
                }
            for (Player p : run.online()) p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.8f, 1f);
            phaseEnd = t + 50;
        } else if (removed && t >= phaseEnd) {
            nextColor(t);
        } else if (!removed && (phaseEnd - t) % 20 == 0) {
            for (Player p : run.alive()) Msg.bar(p, shown.tag + "<b>" + target.name + (second != null ? " <txt>/ " + second.tag + second.name : "")
                    + " <dim>· <txt>" + ((phaseEnd - t) / 20) + "s");
        }
    }

    @Override
    public double voidY() {
        return run.floorY() - 5;
    }

    @Override
    public void cleanup() {
        powerUps.cleanup();
    }
}
