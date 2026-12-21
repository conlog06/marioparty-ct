package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Parkour-Rennen: zufälliger Parcours von West nach Ost, Smaragde = Checkpoints, Gold = Ziel. */
public final class Parkour extends Minigame {

    private static final Material[] WOOL = {Material.RED_WOOL, Material.ORANGE_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL,
            Material.LIGHT_BLUE_WOOL, Material.MAGENTA_WOOL};

    private final List<int[]> jumps = new ArrayList<>();
    private final Map<UUID, Integer> progress = new HashMap<>(), checkpoint = new HashMap<>();
    private int finished, lowest;

    public Parkour(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 120;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        Random r = new Random(run.game().random().nextLong());
        b.fill(w, cx - 31, y, cz - 2, cx - 27, y, cz + 2, Material.QUARTZ_BLOCK);
        int x = cx - 27, h = y, z = cz;
        lowest = y;
        int i = 0;
        while (x < cx + 24) {
            x += 2 + r.nextInt(2);
            int dy = r.nextInt(3) - 1;
            if (dy > 0 && x - (cx - 27) < 4) dy = 0;
            h = Math.max(y - 2, Math.min(y + 8, h + dy));
            z = Math.max(cz - 6, Math.min(cz + 6, z + r.nextInt(3) - 1));
            i++;
            boolean cp = i % 6 == 0;
            b.set(w, x, h, z, cp ? Material.EMERALD_BLOCK : WOOL[r.nextInt(WOOL.length)]);
            jumps.add(new int[]{x, h, z});
            lowest = Math.min(lowest, h);
        }
        x += 2;
        b.fill(w, x, h, z - 1, x + 2, h, z + 1, Material.GOLD_BLOCK);
        jumps.add(new int[]{x + 1, h, z});
    }

    @Override
    public Location spawn(int index, int count) {
        Location l = new Location(run.world(), run.cx() - 29 + 0.5, run.floorY() + 1, run.cz() + (index % 5) - 2 + 0.5);
        l.setYaw(-90);
        return l;
    }

    private Location checkpointLoc(Player p) {
        int cp = checkpoint.getOrDefault(p.getUniqueId(), -1);
        if (cp < 0) return spawn(run.indexOf(p), run.size());
        int[] j = jumps.get(cp);
        Location l = new Location(run.world(), j[0] + 0.5, j[1] + 1, j[2] + 0.5);
        l.setYaw(-90);
        return l;
    }

    @Override
    public double voidY() {
        return lowest - 4;
    }

    @Override
    public void onFall(Player p) {
        p.teleport(checkpointLoc(p));
        p.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_EGG, 1f, 0.8f);
    }

    @Override
    public void tick(int t) {
        if (t % 4 != 0) return;
        for (Player p : run.alive()) {
            Block below = p.getLocation().add(0, -0.2, 0).getBlock();
            for (int i = 0; i < jumps.size(); i++) {
                int[] j = jumps.get(i);
                boolean last = i == jumps.size() - 1;
                boolean on = last ? Math.abs(below.getX() - j[0]) <= 1 && Math.abs(below.getZ() - j[2]) <= 1 && below.getY() == j[1]
                        : below.getX() == j[0] && below.getY() == j[1] && below.getZ() == j[2];
                if (!on) continue;
                UUID id = p.getUniqueId();
                if (i > progress.getOrDefault(id, -1)) {
                    progress.put(id, i);
                    run.setScore(p, i);
                }
                if (below.getType() == Material.EMERALD_BLOCK && checkpoint.getOrDefault(id, -1) < i) {
                    checkpoint.put(id, i);
                    Msg.bar(p, "<ok>✔ Checkpoint!");
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
                }
                if (last) finish(p);
                break;
            }
        }
    }

    private void finish(Player p) {
        if (!run.isAlive(p)) return;
        finished++;
        run.setScore(p, 1000 - finished);
        for (Player o : run.online()) Msg.send(o, run.name(p) + " <ok>ist im Ziel! <dim>(Platz " + finished + ")");
        run.eliminate(p, "ist im Ziel");
    }

    @Override
    public boolean finished() {
        return run.alive().isEmpty();
    }

    @Override
    public String status(UUID id) {
        int pr = progress.getOrDefault(id, -1) + 1;
        return "<acc>Fortschritt <txt>" + Math.min(pr, jumps.size()) + "<dim>/<txt>" + jumps.size();
    }
}
