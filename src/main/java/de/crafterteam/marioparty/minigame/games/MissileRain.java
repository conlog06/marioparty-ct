package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Raketenregen (Mini-MissileWars): TNT-Raketen fliegen von beiden Seiten (wie bei MissileWars) und fallen vom Himmel.
 * Explosionen reißen Löcher in die Plattform, Schaden gibt es keinen – nur Rückstoß.
 */
public final class MissileRain extends Minigame {

    private static final int R = 12;
    private final List<TNTPrimed> tnt = new ArrayList<>();
    private final Random random = new Random();
    private final de.crafterteam.marioparty.minigame.PowerUps powerUps;
    private final List<TNTPrimed> cluster = new ArrayList<>();

    public MissileRain(MinigameRunner run) {
        super(run);
        powerUps = new de.crafterteam.marioparty.minigame.PowerUps(run, R - 2, 7, de.crafterteam.marioparty.minigame.PowerUps.Type.FEATHER, de.crafterteam.marioparty.minigame.PowerUps.Type.JUMP, de.crafterteam.marioparty.minigame.PowerUps.Type.HEAVY, de.crafterteam.marioparty.minigame.PowerUps.Type.SPEED);
    }

    @Override
    public int duration() {
        return 120;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, R + 0.5, Material.WHITE_TERRACOTTA);
        b.disk(w, cx, y - 1, cz, R + 0.5, Material.LIGHT_GRAY_TERRACOTTA);
        // die zwei "Basen" wie bei MissileWars: grün und rot
        b.fill(w, cx - R - 6, y - 2, cz - 3, cx - R - 4, y + 4, cz + 3, Material.LIME_STAINED_GLASS);
        b.fill(w, cx + R + 4, y - 2, cz - 3, cx + R + 6, y + 4, cz + 3, Material.RED_STAINED_GLASS);
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, run.duel() ? 4 : 7);
    }

    @Override
    public void tick(int t) {
        powerUps.tick(t, run.floorY());
        tnt.removeIf(e -> !e.isValid());
        // Warnung: rote Partikel dort, wo eine Rakete von oben einschlägt
        if (t % 4 == 0) for (TNTPrimed e : tnt) {
            if (e.getVelocity().getY() >= -0.1) continue;
            Location ground = e.getLocation().clone();
            ground.setY(run.floorY() + 1.1);
            run.world().spawnParticle(Particle.DUST, ground, 6, 0.6, 0, 0.6, 0, new Particle.DustOptions(org.bukkit.Color.RED, 1.4f));
        }
        // Splitterrakete: platzt in der Luft in drei kleine
        for (TNTPrimed c : new ArrayList<>(cluster)) {
            if (!c.isValid()) {
                cluster.remove(c);
                continue;
            }
            if (c.getLocation().getY() < run.floorY() + 9) {
                cluster.remove(c);
                Location at = c.getLocation();
                c.remove();
                at.getWorld().playSound(at, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 0.8f);
                for (int i = 0; i < 3; i++) {
                    double a = Math.PI * 2 * i / 3 + random.nextDouble();
                    spawn(at, new Vector(Math.cos(a) * 0.35, -0.2, Math.sin(a) * 0.35), 25, Particle.SMOKE);
                }
            }
        }
        int every = Math.max(8, 30 - t / 100);
        if (t < 40 || t % every != 0) return;
        World w = run.world();
        int y = run.floorY();
        if (random.nextInt(3) == 0) {
            // Rakete von der Seite: fliegt quer über die Plattform
            boolean fromWest = random.nextBoolean();
            double z = run.cz() + 0.5 + random.nextInt(2 * R - 4) - R + 2;
            Location at = new Location(w, run.cx() + (fromWest ? -R - 3 : R + 3) + 0.5, y + 1.6, z);
            spawn(at, new Vector(fromWest ? 0.9 : -0.9, 0.05, 0), 30, fromWest ? Particle.HAPPY_VILLAGER : Particle.FLAME);
        } else {
            // von oben: entweder zufällig oder genau über einem Spieler
            List<Player> alive = run.alive();
            Location target;
            if (!alive.isEmpty() && random.nextInt(3) == 0) target = alive.get(random.nextInt(alive.size())).getLocation();
            else {
                double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * (R - 1);
                target = new Location(w, run.cx() + 0.5 + Math.cos(a) * d, y, run.cz() + 0.5 + Math.sin(a) * d);
            }
            TNTPrimed m = spawn(target.clone().add(0, 16, 0), new Vector(0, -0.6, 0), 40, Particle.FLAME);
            if (t > 30 * 20 && random.nextInt(4) == 0) {
                cluster.add(m);
                m.setGlowing(true);
            }
        }
    }

    private TNTPrimed spawn(Location at, Vector v, int fuse, Particle trail) {
        TNTPrimed e = run.world().spawn(at, TNTPrimed.class, x -> {
            x.setFuseTicks(fuse);
            x.setYield(2.6f);
            x.setVelocity(v);
        });
        tnt.add(e);
        run.world().spawnParticle(trail, at, 10, 0.2, 0.2, 0.2, 0.02);
        return e;
    }

    @Override
    public void onExplode(EntityExplodeEvent e) {
        e.setYield(0);
        int y = run.floorY();
        e.blockList().removeIf(b -> !floor(b, y));
        for (Block b : e.blockList()) b.setType(Material.AIR, false);
        e.blockList().clear();
    }

    private boolean floor(Block b, int y) {
        int dx = b.getX() - run.cx(), dz = b.getZ() - run.cz();
        return (b.getY() == y || b.getY() == y - 1) && dx * dx + dz * dz <= (R + 1) * (R + 1);
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (run.running() && (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
                || e.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION)) {
            e.setDamage(0);
            return;
        }
        e.setCancelled(true);
    }

    @Override
    public double voidY() {
        return run.floorY() - 5;
    }

    @Override
    public void cleanup() {
        for (TNTPrimed e : tnt) e.remove();
        tnt.clear();
        cluster.clear();
        powerUps.cleanup();
    }
}
