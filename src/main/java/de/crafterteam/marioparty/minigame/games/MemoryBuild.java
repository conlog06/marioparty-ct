package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Blitzmerker: Ein Bauwerk erscheint ein paar Sekunden auf deinem Feld – merk es dir! Dann verschwindet es und du baust
 * es aus dem Kopf nach. Mit dem roten Knopf stoppst du die Zeit. Punkte: Genauigkeit + Tempo. 3 Runden.
 */
public final class MemoryBuild extends Minigame {

    private static final int MAX = 4, ROUNDS = 3;
    private static final int[][] SIZES = {{3, 6, 25}, {4, 7, 35}, {4, 8, 40}}; // Breite, Merkzeit, Bauzeit
    private static final Material[] PALETTE = {Material.RED_WOOL, Material.BLUE_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL,
            Material.WHITE_WOOL, Material.BLACK_WOOL, Material.ORANGE_WOOL, Material.PURPLE_WOOL};

    private final Map<UUID, int[]> plots = new HashMap<>();
    private final Map<UUID, Integer> stopped = new HashMap<>();
    private Material[][] pattern;
    private Material[] colors;
    private int round, phaseEnd, buildStart, n;
    private boolean showing;

    public MemoryBuild(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 150;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    private double radius() {
        return run.size() <= 2 ? 6 : 9;
    }

    private int[] corner(int i, int count) {
        double a = Math.PI * 2 * i / Math.max(1, count);
        return new int[]{run.cx() + (int) Math.round(Math.cos(a) * radius()) - 2, run.cz() + (int) Math.round(Math.sin(a) * radius()) - 2};
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, radius() + 5.5, Material.SMOOTH_QUARTZ);
        for (int i = 0; i < run.size(); i++) {
            int[] c = corner(i, run.size());
            b.fill(w, c[0] - 1, y, c[1] - 1, c[0] + MAX, y, c[1] + MAX, Material.GRAY_CONCRETE);
            b.fill(w, c[0], y, c[1], c[0] + MAX - 1, y, c[1] + MAX - 1, Material.WHITE_CONCRETE);
            b.set(w, c[0] + 1, y, c[1] - 1, Material.RED_CONCRETE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        int[] c = corner(index, count);
        double a = Math.PI * 2 * index / Math.max(1, count);
        Location l = new Location(run.world(), c[0] + 2 + Math.cos(a) * 3.5, run.floorY() + 1, c[1] + 2 + Math.sin(a) * 3.5);
        l.setDirection(new org.bukkit.util.Vector(c[0] + 2 - l.getX(), -1.2, c[1] + 2 - l.getZ()));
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

    private void clearPlot(int[] c) {
        for (int x = 0; x < MAX; x++)
            for (int z = 0; z < MAX; z++) {
                run.world().getBlockAt(c[0] + x, run.floorY() + 1, c[1] + z).setType(Material.AIR, false);
                // aktive Felder dieser Runde hell, Rest grau
                run.world().getBlockAt(c[0] + x, run.floorY(), c[1] + z).setType(x < n && z < n ? Material.WHITE_CONCRETE : Material.GRAY_CONCRETE, false);
            }
    }

    private void nextRound(int t) {
        round++;
        stopped.clear();
        int[] s = SIZES[round - 1];
        n = s[0];
        var r = run.game().random();
        colors = new Material[Math.min(4, 2 + round)];
        for (int i = 0; i < colors.length; i++) {
            Material m;
            do m = PALETTE[r.nextInt(PALETTE.length)]; while (java.util.Arrays.asList(colors).contains(m));
            colors[i] = m;
        }
        pattern = new Material[n][n];
        for (int x = 0; x < n; x++)
            for (int z = 0; z < n; z++) pattern[x][z] = r.nextInt(4) == 0 ? null : colors[r.nextInt(colors.length)];
        showing = true;
        for (Player p : run.alive()) {
            int[] c = plots.get(p.getUniqueId());
            if (c == null) continue;
            clearPlot(c);
            for (int x = 0; x < n; x++)
                for (int z = 0; z < n; z++)
                    if (pattern[x][z] != null) run.world().getBlockAt(c[0] + x, run.floorY() + 1, c[1] + z).setType(pattern[x][z], false);
            p.getInventory().clear();
            Msg.title(p, "<acc><b>Merk es dir!", "<mut>Runde " + round + "/" + ROUNDS + " · " + s[1] + " Sekunden", 40);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
        }
        phaseEnd = t + s[1] * 20;
    }

    private void startBuilding(int t) {
        showing = false;
        buildStart = t;
        for (Player p : run.alive()) {
            int[] c = plots.get(p.getUniqueId());
            if (c != null) clearPlot(c);
            for (int i = 0; i < colors.length; i++) p.getInventory().setItem(i, new ItemStack(colors[i], 64));
            p.getInventory().setItem(8, Items.make(Material.RED_DYE, "mg", "<bad><b>Fertig!", "<mut>Rechtsklick: Zeit stoppen"));
            Msg.title(p, "<ok><b>Nachbauen!", "<mut>Roter Knopf (Slot 9) = fertig", 30);
        }
        phaseEnd = t + SIZES[round - 1][2] * 20;
    }

    private int accuracy(int[] c) {
        int ok = 0;
        for (int x = 0; x < n; x++)
            for (int z = 0; z < n; z++) {
                Material want = pattern[x][z] == null ? Material.AIR : pattern[x][z];
                if (run.world().getBlockAt(c[0] + x, run.floorY() + 1, c[1] + z).getType() == want) ok++;
            }
        return ok * 100 / (n * n);
    }

    private void score(Player p, int t) {
        int[] c = plots.get(p.getUniqueId());
        if (c == null) return;
        int acc = accuracy(c);
        int left = Math.max(0, phaseEnd - t) / 20;
        int pts = acc / 10 + (acc == 100 ? 3 + left / 5 : 0);
        run.addScore(p, pts);
        Msg.send(p, "<acc>Genauigkeit <txt>" + acc + "% <dim>· <mut>Zeit <txt>" + (t - buildStart) / 20 + "s <dim>· <ok>+" + pts);
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        if (showing || !run.running() || e.getHand() == EquipmentSlot.OFF_HAND || !e.getAction().isRightClick()) return;
        if (p.getInventory().getItemInMainHand().getType() != Material.RED_DYE) return;
        e.setCancelled(true);
        if (stopped.containsKey(p.getUniqueId())) return;
        int t = run.elapsedTicks();
        stopped.put(p.getUniqueId(), t);
        p.getInventory().clear();
        p.playSound(p.getLocation(), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 1f, 1f);
        score(p, t);
    }

    @Override
    public void tick(int t) {
        if (round > ROUNDS || pattern == null) return;
        if (showing) {
            if (t >= phaseEnd) startBuilding(t);
            else if ((phaseEnd - t) % 20 == 0) for (Player p : run.alive()) Msg.bar(p, "<acc>Merken … <txt>" + (phaseEnd - t) / 20 + "s");
            return;
        }
        if (t >= phaseEnd || stopped.size() >= run.alive().size()) {
            for (Player p : run.alive()) if (!stopped.containsKey(p.getUniqueId())) score(p, t);
            if (round >= ROUNDS) {
                round++;
                return;
            }
            nextRound(t);
        }
    }

    private boolean inPlot(Player p, Block b) {
        int[] c = plots.get(p.getUniqueId());
        return c != null && !showing && !stopped.containsKey(p.getUniqueId()) && b.getY() == run.floorY() + 1
                && b.getX() >= c[0] && b.getX() < c[0] + n && b.getZ() >= c[1] && b.getZ() < c[1] + n;
    }

    @Override
    public boolean onPlace(Player p, Block b) {
        return run.running() && inPlot(p, b);
    }

    @Override
    public boolean onBreak(Player p, Block b) {
        if (!run.running() || !inPlot(p, b)) return false;
        b.setType(Material.AIR, false);
        return false;
    }

    @Override
    public boolean finished() {
        return round > ROUNDS;
    }

    @Override
    public String status(UUID id) {
        return "<acc>🧠 Runde " + Math.min(round, ROUNDS) + "/" + ROUNDS + " <dim>· <mut>Punkte <txt>" + run.score(id)
                + (showing ? " <acc>Merken!" : stopped.containsKey(id) ? " <ok>✔" : "");
    }

    @Override
    public void cleanup() {
        for (Player p : run.online()) p.setGameMode(GameMode.ADVENTURE);
    }
}
