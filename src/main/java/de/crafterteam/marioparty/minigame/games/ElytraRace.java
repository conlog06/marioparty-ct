package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Elytra-Rennen: vom Turm springen, durch Ringe gleiten, auf dem Goldfeld landen. */
public final class ElytraRace extends Minigame {

    private static final int TOWER = 22;
    private final List<double[]> rings = new ArrayList<>(); // x, y, z
    private final Map<UUID, Integer> nextRing = new HashMap<>();
    private int finished;

    public ElytraRace(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 70;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        Random r = new Random(run.game().random().nextLong());
        // Boden (Wiese) + Turm im Westen
        b.fill(w, cx - 31, y - 1, cz - 10, cx + 31, y - 1, cz + 10, Material.GRASS_BLOCK);
        b.fill(w, cx - 30, y, cz - 1, cx - 28, y + TOWER, cz + 1, Material.QUARTZ_PILLAR);
        b.fill(w, cx - 31, y + TOWER + 1, cz - 2, cx - 27, y + TOWER + 1, cz + 2, Material.SMOOTH_QUARTZ);
        // Ziel im Osten
        b.fill(w, cx + 25, y - 1, cz - 3, cx + 30, y - 1, cz + 3, Material.GOLD_BLOCK);
        // Ringe: absteigend nach Osten
        Material[] glass = {Material.LIME_STAINED_GLASS, Material.YELLOW_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS,
                Material.MAGENTA_STAINED_GLASS};
        int n = 9;
        double phase = r.nextDouble() * Math.PI;
        for (int i = 0; i < n; i++) {
            int x = cx - 22 + i * 5 + (i > 4 ? i - 4 : 0);
            int h = y + TOWER - 3 - (int) Math.round(i * 1.6) - r.nextInt(2);
            int z = cz + (int) Math.round(Math.sin(phase + i * 0.9) * 6);
            boolean boost = i % 3 == 2;
            rings.add(new double[]{x + 0.5, h + 0.5, z + 0.5, boost ? 1 : 0});
            Material m = boost ? Material.GOLD_BLOCK : glass[i % glass.length];
            for (int a = 0; a < 360; a += 12) {
                double rad = Math.toRadians(a);
                b.set(w, x, h + (int) Math.round(Math.sin(rad) * 3), z + (int) Math.round(Math.cos(rad) * 3), m);
            }
        }
    }

    @Override
    public Location spawn(int index, int count) {
        Location l = new Location(run.world(), run.cx() - 29 + 0.5 + (index % 3 - 1), run.floorY() + TOWER + 2,
                run.cz() + 0.5 + (index / 3 - 1));
        l.setYaw(-90);
        return l;
    }

    @Override
    public void prepare(Player p) {
        ItemStack elytra = new ItemStack(Material.ELYTRA);
        elytra.editMeta(m -> m.setUnbreakable(true));
        p.getInventory().setChestplate(elytra);
        rockets(p);
        nextRing.put(p.getUniqueId(), 0);
    }

    private static void rockets(Player p) {
        ItemStack r = Items.make(Material.FIREWORK_ROCKET, "mg", "<acc><b>Boost-Rakete");
        r.setAmount(3);
        p.getInventory().setItem(0, r);
    }

    @Override
    public double voidY() {
        return run.floorY() - 4;
    }

    @Override
    public void onFall(Player p) {
        respawn(p);
    }

    private void respawn(Player p) {
        p.teleport(spawn(run.indexOf(p), run.size()));
        rockets(p);
        p.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_EGG, 1f, 0.8f);
    }

    @Override
    public void tick(int t) {
        if (t % 2 != 0) return;
        for (Player p : run.alive()) {
            Location l = p.getLocation();
            int next = nextRing.getOrDefault(p.getUniqueId(), 0);
            if (next < rings.size()) {
                double[] r = rings.get(next);
                if (Math.abs(l.getX() - r[0]) < 1.5 && Math.hypot(l.getY() + 0.9 - r[1], l.getZ() - r[2]) < 3.2) {
                    nextRing.put(p.getUniqueId(), next + 1);
                    run.addScore(p, r.length > 3 && r[3] > 0 ? 20 : 10);
                    if (r.length > 3 && r[3] > 0) {
                        p.setVelocity(p.getLocation().getDirection().multiply(1.8));
                        p.getInventory().addItem(new ItemStack(Material.FIREWORK_ROCKET));
                        Msg.title(p, "", "<#FDE047><b>BOOST! <txt>+1 Rakete", 15);
                        p.playSound(l, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 1.2f);
                    }
                    p.playSound(l, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f + next * 0.1f);
                    p.getWorld().spawnParticle(Particle.END_ROD, l, 15, 0.5, 0.5, 0.5, 0.05);
                    Msg.bar(p, "<ok>Ring " + (next + 1) + "/" + rings.size());
                }
            }
            // gelandet?
            if (p.isOnGround() && l.getY() < run.floorY() + 1.5) {
                var below = l.clone().add(0, -0.3, 0).getBlock().getType();
                if (below == Material.GOLD_BLOCK) finish(p);
                else if (t > 60) respawn(p);
            }
        }
    }

    private void finish(Player p) {
        finished++;
        run.addScore(p, 500 - finished * 20);
        for (Player o : run.online()) Msg.send(o, run.name(p) + " <ok>ist gelandet! <dim>(Platz " + finished + ")");
        run.eliminate(p, "ist im Ziel");
    }

    @Override
    public boolean finished() {
        return run.alive().isEmpty();
    }

    @Override
    public String status(UUID id) {
        return "<acc>Ringe <txt>" + nextRing.getOrDefault(id, 0) + "<dim>/<txt>" + rings.size() + " <dim>· <mut>Punkte <txt>" + run.score(id);
    }
}
