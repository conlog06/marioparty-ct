package de.crafterteam.marioparty.world;

import de.crafterteam.marioparty.MarioParty;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.util.ArrayDeque;

/**
 * Setzt Blöcke verteilt über mehrere Ticks (ohne Physik), damit Bretter und Arenen ohne Lag entstehen.
 * Callbacks ({@link #then}) laufen, sobald alle vorher eingereihten Blöcke gesetzt sind.
 */
public final class Builder {

    private static final int PER_TICK = 30_000;

    private record Change(World w, int x, int y, int z, BlockData data, Runnable then) {
    }

    private final ArrayDeque<Change> queue = new ArrayDeque<>();

    public Builder(MarioParty plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, this::work, 1L, 1L);
    }

    public void set(World w, int x, int y, int z, Material m) {
        queue.add(new Change(w, x, y, z, m.createBlockData(), null));
    }

    public void set(World w, int x, int y, int z, BlockData data) {
        queue.add(new Change(w, x, y, z, data, null));
    }

    /** Quader füllen (inklusive Grenzen). */
    public void fill(World w, int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        BlockData d = m.createBlockData();
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    queue.add(new Change(w, x, y, z, d, null));
    }

    /** Kreisscheibe auf Höhe y. */
    public void disk(World w, int cx, int y, int cz, double r, Material m) {
        BlockData d = m.createBlockData();
        int ri = (int) Math.ceil(r);
        for (int x = -ri; x <= ri; x++)
            for (int z = -ri; z <= ri; z++)
                if (x * x + z * z <= r * r) queue.add(new Change(w, cx + x, y, cz + z, d, null));
    }

    public void then(Runnable r) {
        queue.add(new Change(null, 0, 0, 0, null, r));
    }

    public boolean busy() {
        return !queue.isEmpty();
    }

    /** Sofort alles setzen (beim Herunterfahren). */
    public void flush() {
        while (!queue.isEmpty()) apply(queue.poll());
    }

    private void work() {
        int n = 0;
        while (!queue.isEmpty() && n < PER_TICK) {
            Change c = queue.poll();
            apply(c);
            n++;
            if (c.then != null) break; // Callback darf neue Arbeit einreihen – nächster Tick
        }
    }

    private static void apply(Change c) {
        if (c.then != null) {
            c.then.run();
            return;
        }
        var b = c.w.getBlockAt(c.x, c.y, c.z);
        if (!b.getBlockData().equals(c.data)) b.setBlockData(c.data, false);
    }
}
