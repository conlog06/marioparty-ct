package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Schnell-Bau (Mini-WorldEvolution): Ein 4×4-Muster liegt in der Mitte, jeder baut es auf seinem Feld nach.
 * Rot markiert Norden. 3 Runden: Platz 1/2/3 bekommen 3/2/1 Punkte.
 */
public final class SpeedBuild extends Minigame {

    private static final int N = 4, ROUNDS = 3;
    private static final Material[] PALETTE = {Material.WHITE_WOOL, Material.RED_WOOL, Material.BLUE_WOOL, Material.YELLOW_WOOL,
            Material.LIME_WOOL, Material.BLACK_WOOL, Material.ORANGE_WOOL, Material.PURPLE_WOOL};

    private final Map<UUID, int[]> plots = new HashMap<>(); // Ecke x, z
    private final Set<UUID> done = new HashSet<>();
    private Material[][] pattern;
    private Material[] colors;
    private int round, roundEnd, place;

    public SpeedBuild(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 100;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    private double radius() {
        return run.size() <= 2 ? 8 : 11;
    }

    private int[] corner(int i, int count) {
        double a = Math.PI * 2 * i / Math.max(1, count);
        return new int[]{run.cx() + (int) Math.round(Math.cos(a) * radius()) - 2, run.cz() + (int) Math.round(Math.sin(a) * radius()) - 2};
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, radius() + 5.5, Material.SMOOTH_STONE);
        b.fill(w, cx - 3, y, cz - 3, cx + 2, y, cz + 2, Material.BLACK_CONCRETE);
        b.set(w, cx - 1, y, cz - 3, Material.RED_CONCRETE);
        for (int i = 0; i < run.size(); i++) {
            int[] c = corner(i, run.size());
            b.fill(w, c[0] - 1, y, c[1] - 1, c[0] + N, y, c[1] + N, Material.BLACK_CONCRETE);
            b.fill(w, c[0], y, c[1], c[0] + N - 1, y, c[1] + N - 1, Material.QUARTZ_BLOCK);
            b.set(w, c[0] + 1, y, c[1] - 1, Material.RED_CONCRETE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        int[] c = corner(index, count);
        double a = Math.PI * 2 * index / Math.max(1, count);
        Location l = new Location(run.world(), c[0] + 2 + Math.cos(a) * 3.5, run.floorY() + 1, c[1] + 2 + Math.sin(a) * 3.5);
        l.setDirection(new org.bukkit.util.Vector(run.cx() - l.getX(), -0.8, run.cz() - l.getZ()));
        return l;
    }

    @Override
    public void prepare(Player p) {
        plots.put(p.getUniqueId(), corner(run.indexOf(p), run.size()));
        p.setGameMode(org.bukkit.GameMode.SURVIVAL);
    }

    @Override
    public void start() {
        nextRound(0);
    }

    private void nextRound(int t) {
        round++;
        done.clear();
        place = 0;
        var r = run.game().random();
        colors = new Material[3];
        for (int i = 0; i < 3; i++) {
            Material m;
            do m = PALETTE[r.nextInt(PALETTE.length)]; while (contains(colors, m));
            colors[i] = m;
        }
        pattern = new Material[N][N];
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) pattern[x][z] = r.nextInt(4) == 0 ? null : colors[r.nextInt(3)];
        World w = run.world();
        int y = run.floorY() + 1;
        for (int x = 0; x < N; x++)
            for (int z = 0; z < N; z++) {
                w.getBlockAt(run.cx() - 2 + x, y, run.cz() - 2 + z).setType(pattern[x][z] == null ? Material.AIR : pattern[x][z], false);
                for (int[] c : plots.values()) w.getBlockAt(c[0] + x, y, c[1] + z).setType(Material.AIR, false);
            }
        for (Player p : run.alive()) {
            p.getInventory().clear();
            for (int i = 0; i < 3; i++) p.getInventory().setItem(i, new ItemStack(colors[i], 64));
            Msg.title(p, "<acc><b>Runde " + round + "/" + ROUNDS, "<mut>Bau das Muster aus der Mitte nach! <bad>Rot = Norden", 40);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        }
        roundEnd = t + 30 * 20;
    }

    private static boolean contains(Material[] arr, Material m) {
        for (Material x : arr) if (x == m) return true;
        return false;
    }

    private boolean inPlot(Player p, Block b) {
        int[] c = plots.get(p.getUniqueId());
        return c != null && b.getY() == run.floorY() + 1 && b.getX() >= c[0] && b.getX() < c[0] + N && b.getZ() >= c[1] && b.getZ() < c[1] + N;
    }

    @Override
    public boolean onPlace(Player p, Block b) {
        return run.running() && !done.contains(p.getUniqueId()) && inPlot(p, b);
    }

    @Override
    public boolean onBreak(Player p, Block b) {
        if (!run.running() || done.contains(p.getUniqueId()) || !inPlot(p, b)) return false;
        b.setType(Material.AIR, false);
        return false;
    }

    @Override
    public void tick(int t) {
        if (round > ROUNDS || pattern == null) return;
        if (t % 5 == 0) {
            World w = run.world();
            int y = run.floorY() + 1;
            for (Player p : run.alive()) {
                if (done.contains(p.getUniqueId())) continue;
                int[] c = plots.get(p.getUniqueId());
                if (c == null) continue;
                boolean ok = true;
                for (int x = 0; x < N && ok; x++)
                    for (int z = 0; z < N && ok; z++) {
                        Material want = pattern[x][z] == null ? Material.AIR : pattern[x][z];
                        if (w.getBlockAt(c[0] + x, y, c[1] + z).getType() != want) ok = false;
                    }
                if (!ok) continue;
                done.add(p.getUniqueId());
                int pts = Math.max(0, 3 - place);
                place++;
                run.addScore(p, pts);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
                w.spawnParticle(Particle.HAPPY_VILLAGER, new Location(w, c[0] + 2, y + 1, c[1] + 2), 30, 1, 0.5, 1, 0);
                for (Player o : run.online()) Msg.send(o, run.name(p) + " <ok>ist fertig! <dim>(" + place + ". · +" + pts + ")");
            }
        }
        if (t >= roundEnd || done.size() >= run.alive().size()) {
            if (round >= ROUNDS) {
                round++;
                return;
            }
            nextRound(t);
        }
    }

    @Override
    public boolean finished() {
        return round > ROUNDS;
    }

    @Override
    public String status(UUID id) {
        return "<acc>Runde <txt>" + Math.min(round, ROUNDS) + "/" + ROUNDS + " <dim>· <mut>Punkte <txt>" + run.score(id)
                + (done.contains(id) ? " <ok>✔" : "");
    }

    @Override
    public void cleanup() {
        for (Player p : run.online()) p.setGameMode(org.bukkit.GameMode.ADVENTURE);
    }
}
