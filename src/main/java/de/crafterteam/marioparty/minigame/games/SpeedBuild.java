package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.GameMode;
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
 * Schnell-Bau (Mini-WorldEvolution): Die Vorlage steht in der Mitte, jeder baut sie auf seinem Feld nach. Rot markiert Norden.
 * 4 Runden, immer schwerer: 3×3 → 4×4 → 5×5 → 4×4 mit zwei Ebenen. Punkte nach Reihenfolge, wer nicht fertig wird,
 * bekommt Teilpunkte nach Genauigkeit.
 */
public final class SpeedBuild extends Minigame {

    private static final int MAX = 5, ROUNDS = 4;
    private static final int[][] SIZES = {{3, 1, 25}, {4, 1, 30}, {5, 1, 40}, {4, 2, 45}}; // Breite, Höhe, Sekunden
    private static final Material[] PALETTE = {Material.WHITE_WOOL, Material.RED_WOOL, Material.BLUE_WOOL, Material.YELLOW_WOOL,
            Material.LIME_WOOL, Material.BLACK_WOOL, Material.ORANGE_WOOL, Material.PURPLE_WOOL, Material.CYAN_WOOL, Material.PINK_WOOL};

    private final Map<UUID, int[]> plots = new HashMap<>();
    private final Set<UUID> done = new HashSet<>();
    private Material[][][] pattern;
    private Material[] colors;
    private int round, roundEnd, place, n, h;

    public SpeedBuild(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 170;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    private double radius() {
        return run.size() <= 2 ? 9 : 12;
    }

    private int[] corner(int i, int count) {
        double a = Math.PI * 2 * i / Math.max(1, count);
        return new int[]{run.cx() + (int) Math.round(Math.cos(a) * radius()) - 2, run.cz() + (int) Math.round(Math.sin(a) * radius()) - 2};
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, radius() + 6.5, Material.SMOOTH_STONE);
        b.fill(w, cx - 3, y, cz - 3, cx + 3, y, cz + 3, Material.BLACK_CONCRETE);
        b.set(w, cx, y, cz - 3, Material.RED_CONCRETE);
        for (int i = 0; i < run.size(); i++) {
            int[] c = corner(i, run.size());
            b.fill(w, c[0] - 1, y, c[1] - 1, c[0] + MAX, y, c[1] + MAX, Material.BLACK_CONCRETE);
            b.fill(w, c[0], y, c[1], c[0] + MAX - 1, y, c[1] + MAX - 1, Material.QUARTZ_BLOCK);
            b.set(w, c[0] + 2, y, c[1] - 1, Material.RED_CONCRETE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        int[] c = corner(index, count);
        double a = Math.PI * 2 * index / Math.max(1, count);
        Location l = new Location(run.world(), c[0] + 2.5 + Math.cos(a) * 4, run.floorY() + 1, c[1] + 2.5 + Math.sin(a) * 4);
        l.setDirection(new org.bukkit.util.Vector(run.cx() - l.getX(), -0.8, run.cz() - l.getZ()));
        return l;
    }

    @Override
    public void prepare(Player p) {
        plots.put(p.getUniqueId(), corner(run.indexOf(p), run.size()));
        p.setGameMode(GameMode.SURVIVAL);
    }

    @Override
    public void start() {
        nextRound(0);
    }

    /** Muster in der Mitte zentriert: Ursprung */
    private int ox() {
        return run.cx() - n / 2;
    }

    private int oz() {
        return run.cz() - n / 2;
    }

    private void clearAll() {
        World w = run.world();
        int y = run.floorY() + 1;
        for (int dy = 0; dy < 2; dy++)
            for (int x = 0; x < MAX; x++)
                for (int z = 0; z < MAX; z++) {
                    w.getBlockAt(run.cx() - 2 + x, y + dy, run.cz() - 2 + z).setType(Material.AIR, false);
                    for (int[] c : plots.values()) w.getBlockAt(c[0] + x, y + dy, c[1] + z).setType(Material.AIR, false);
                }
    }

    private void nextRound(int t) {
        round++;
        done.clear();
        place = 0;
        var r = run.game().random();
        int[] s = SIZES[round - 1];
        n = s[0];
        h = s[1];
        int colorCount = Math.min(5, 2 + round);
        colors = new Material[colorCount];
        for (int i = 0; i < colorCount; i++) {
            Material m;
            do m = PALETTE[r.nextInt(PALETTE.length)]; while (contains(colors, m));
            colors[i] = m;
        }
        pattern = new Material[h][n][n];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < n; x++)
                for (int z = 0; z < n; z++) {
                    boolean support = y == 0 || pattern[y - 1][x][z] != null;
                    pattern[y][x][z] = !support || r.nextInt(y == 0 ? 4 : 2) == 0 ? null : colors[r.nextInt(colorCount)];
                }
        clearAll();
        World w = run.world();
        int y0 = run.floorY() + 1;
        // nur die n×n Felder dieser Runde hell, der Rest grau – so sieht man, wo gebaut wird
        for (int[] c : plots.values())
            for (int x = 0; x < MAX; x++)
                for (int z = 0; z < MAX; z++)
                    w.getBlockAt(c[0] + x, run.floorY(), c[1] + z).setType(x < n && z < n ? Material.QUARTZ_BLOCK : Material.GRAY_CONCRETE, false);
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++) {
                int px = run.cx() + x, pz = run.cz() + z;
                boolean in = px >= ox() && px < ox() + n && pz >= oz() && pz < oz() + n;
                w.getBlockAt(px, run.floorY(), pz).setType(in ? Material.WHITE_CONCRETE : Material.BLACK_CONCRETE, false);
            }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < n; x++)
                for (int z = 0; z < n; z++)
                    if (pattern[y][x][z] != null) w.getBlockAt(ox() + x, y0 + y, oz() + z).setType(pattern[y][x][z], false);
        for (Player p : run.alive()) {
            p.getInventory().clear();
            for (int i = 0; i < colorCount; i++) p.getInventory().setItem(i, new ItemStack(colors[i], 64));
            Msg.title(p, "<acc><b>Runde " + round + "/" + ROUNDS, "<mut>" + n + "×" + n + (h > 1 ? " mit 2 Ebenen" : "") + " · <bad>Rot = Norden", 40);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        }
        roundEnd = t + s[2] * 20;
    }

    private static boolean contains(Material[] arr, Material m) {
        for (Material x : arr) if (x == m) return true;
        return false;
    }

    private boolean inPlot(Player p, Block b) {
        int[] c = plots.get(p.getUniqueId());
        int dy = b.getY() - (run.floorY() + 1);
        return c != null && dy >= 0 && dy < h && b.getX() >= c[0] && b.getX() < c[0] + n && b.getZ() >= c[1] && b.getZ() < c[1] + n;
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

    /** Anteil richtiger Blöcke (0–100) */
    private int accuracy(int[] c) {
        World w = run.world();
        int y0 = run.floorY() + 1, ok = 0, total = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < n; x++)
                for (int z = 0; z < n; z++) {
                    Material want = pattern[y][x][z] == null ? Material.AIR : pattern[y][x][z];
                    total++;
                    if (w.getBlockAt(c[0] + x, y0 + y, c[1] + z).getType() == want) ok++;
                }
        return total == 0 ? 0 : ok * 100 / total;
    }

    @Override
    public void tick(int t) {
        if (round > ROUNDS || pattern == null) return;
        if (t % 5 == 0) {
            for (Player p : run.alive()) {
                if (done.contains(p.getUniqueId())) continue;
                int[] c = plots.get(p.getUniqueId());
                if (c == null || accuracy(c) < 100) continue;
                done.add(p.getUniqueId());
                int pts = Math.max(2, 6 - place * 2);
                place++;
                run.addScore(p, pts);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
                run.world().spawnParticle(Particle.HAPPY_VILLAGER, new Location(run.world(), c[0] + 2, run.floorY() + 2, c[1] + 2), 30, 1, 0.5, 1, 0);
                for (Player o : run.online()) Msg.send(o, run.name(p) + " <ok>ist fertig! <dim>(" + place + ". · +" + pts + ")");
            }
        }
        if (t >= roundEnd || done.size() >= run.alive().size()) {
            // Teilpunkte für die Nicht-Fertigen
            for (Player p : run.alive()) {
                if (done.contains(p.getUniqueId())) continue;
                int[] c = plots.get(p.getUniqueId());
                if (c == null) continue;
                int acc = accuracy(c);
                int pts = acc >= 90 ? 1 : 0;
                if (pts > 0) run.addScore(p, pts);
                Msg.bar(p, "<mut>Zeit um – Genauigkeit <txt>" + acc + "%" + (pts > 0 ? " <ok>+1" : ""));
            }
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
        int[] c = plots.get(id);
        String acc = c != null && pattern != null && round <= ROUNDS ? " <dim>· <mut>Genauigkeit <txt>" + accuracy(c) + "%" : "";
        return "<acc>Runde " + Math.min(round, ROUNDS) + "/" + ROUNDS + " <dim>· <mut>Punkte <txt>" + run.score(id)
                + (done.contains(id) ? " <ok>✔" : acc);
    }

    @Override
    public void cleanup() {
        for (Player p : run.online()) p.setGameMode(GameMode.ADVENTURE);
    }
}
