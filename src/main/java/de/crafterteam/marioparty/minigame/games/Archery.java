package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bogenschießen: Zielscheiben an der Wand gegenüber. Normal +1, Gold +3. Jede Scheibe wandert nach einem Treffer. */
public final class Archery extends Minigame {

    private static final int WALL = 18, WIDTH = 14, HEIGHT = 10, TARGETS = 6;
    private final Map<Block, Boolean> targets = new HashMap<>(); // Block → golden
    private final Map<org.bukkit.entity.ArmorStand, Boolean> balloons = new HashMap<>(); // Ballon → golden
    private final Map<UUID, Integer> combo = new HashMap<>();

    public Archery(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 75;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        // Schützenplattform
        b.fill(w, cx - 6, y, cz - 3, cx + 6, y, cz + 3, Material.SPRUCE_PLANKS);
        b.fill(w, cx - 6, y + 1, cz - 3, cx + 6, y + 1, cz - 3, Material.SPRUCE_FENCE);
        b.fill(w, cx - 6, y + 1, cz + 3, cx + 6, y + 1, cz + 3, Material.SPRUCE_FENCE);
        // Wand im Norden (z - WALL)
        b.fill(w, cx - WIDTH, y - 2, cz - WALL, cx + WIDTH, y + HEIGHT, cz - WALL, Material.HAY_BLOCK);
        b.fill(w, cx - WIDTH, y - 2, cz - WALL + 1, cx + WIDTH, y - 2, cz - 4, Material.GRASS_BLOCK);
    }

    @Override
    public Location spawn(int index, int count) {
        Location l = new Location(run.world(), run.cx() - 5 + (index % 6) * 2 + 0.5, run.floorY() + 1,
                run.cz() + (index / 6) * 2 - 0.5);
        l.setYaw(180);
        return l;
    }

    @Override
    public void prepare(Player p) {
        ItemStack bow = Items.make(Material.BOW, "mg", "<acc><b>Partybogen");
        bow.editMeta(m -> {
            m.addEnchant(Enchantment.INFINITY, 1, true);
            m.setUnbreakable(true);
        });
        p.getInventory().setItem(0, bow);
        p.getInventory().setItem(9, new ItemStack(Material.ARROW));
    }

    @Override
    public void start() {
        for (int i = 0; i < TARGETS; i++) newTarget(i == 0);
    }

    private void newTarget(boolean golden) {
        for (int tries = 0; tries < 30; tries++) {
            int x = run.cx() - WIDTH + 2 + run.game().random().nextInt(WIDTH * 2 - 3);
            int y = run.floorY() + run.game().random().nextInt(HEIGHT - 1);
            Block b = run.world().getBlockAt(x, y, run.cz() - WALL);
            if (b.getType() != Material.HAY_BLOCK) continue;
            b.setType(golden ? Material.GOLD_BLOCK : Material.TARGET, false);
            targets.put(b, golden);
            return;
        }
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Arrow arrow) || !(arrow.getShooter() instanceof Player shooter)) return;
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        Block b = e.getHitBlock();
        if (e.getHitEntity() instanceof org.bukkit.entity.ArmorStand a && balloons.containsKey(a) && run.running() && run.contains(shooter)) {
            boolean gold = balloons.remove(a);
            a.getWorld().spawnParticle(Particle.CLOUD, a.getLocation().add(0, 1, 0), 15, 0.2, 0.2, 0.2, 0.05);
            a.getWorld().playSound(a.getLocation(), Sound.ENTITY_CHICKEN_EGG, 1f, 1.8f);
            a.remove();
            arrow.remove();
            hit(shooter, gold ? 10 : 5);
            return;
        }
        if (b == null || !run.running() || !run.contains(shooter)) {
            arrow.remove();
            return;
        }
        Boolean golden = targets.remove(b);
        arrow.remove();
        if (golden == null) {
            miss(shooter);
            return;
        }
        b.setType(Material.HAY_BLOCK, false);
        hit(shooter, golden ? 3 : 1);
        b.getWorld().spawnParticle(golden ? Particle.WAX_ON : Particle.CRIT, b.getLocation().add(0.5, 0.5, 1.2), 20, 0.3, 0.3, 0.1, 0.1);
        shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, golden ? 1.8f : 1.2f);
        newTarget(run.game().random().nextInt(5) == 0);
    }

    /** Treffer: ab 3 in Folge doppelte Punkte */
    private void hit(Player shooter, int pts) {
        int c = combo.merge(shooter.getUniqueId(), 1, Integer::sum);
        int total = c >= 3 ? pts * 2 : pts;
        run.addScore(shooter, total);
        if (c >= 3) Msg.bar(shooter, "<acc>Kombo ×" + c + " <ok>+" + total);
    }

    private void miss(Player shooter) {
        if (combo.getOrDefault(shooter.getUniqueId(), 0) >= 3) Msg.bar(shooter, "<bad>Kombo verloren");
        combo.put(shooter.getUniqueId(), 0);
    }

    @Override
    public void tick(int t) {
        // Scheiben wandern alle 3 Sekunden
        if (t % 60 == 0) {
            for (Block b : new java.util.ArrayList<>(targets.keySet())) {
                Boolean g = targets.remove(b);
                b.setType(Material.HAY_BLOCK, false);
                newTarget(g);
            }
        }
        // Ballons steigen auf (+5, goldene +10)
        if (t % 50 == 0 && balloons.size() < 4) {
            boolean gold = run.game().random().nextInt(5) == 0;
            Location at = new Location(run.world(), run.cx() - WIDTH + 3 + run.game().random().nextInt(WIDTH * 2 - 6) + 0.5,
                    run.floorY() - 2, run.cz() - WALL + 4 + run.game().random().nextInt(6) + 0.5);
            var stand = run.world().spawn(at, org.bukkit.entity.ArmorStand.class, a -> {
                a.setInvisible(true);
                a.setGravity(false);
                a.setSmall(true);
                a.setPersistent(false);
                a.getEquipment().setHelmet(new ItemStack(gold ? Material.GOLD_BLOCK
                        : new Material[]{Material.RED_WOOL, Material.LIME_WOOL, Material.LIGHT_BLUE_WOOL, Material.PINK_WOOL}[run.game().random().nextInt(4)]));
            });
            balloons.put(stand, gold);
        }
        if (t % 2 == 0) {
            for (var it = balloons.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                var a = e.getKey();
                if (!a.isValid() || a.getLocation().getY() > run.floorY() + HEIGHT + 4) {
                    a.remove();
                    it.remove();
                    continue;
                }
                a.teleport(a.getLocation().add(Math.sin((t + a.getEntityId()) / 10.0) * 0.08, 0.09, 0));
            }
        }
    }

    @Override
    public String status(UUID id) {
        int c = combo.getOrDefault(id, 0);
        return "<acc>◎ <txt><b>" + run.score(id) + "</b> <mut>Punkte" + (c >= 3 ? " <acc>Kombo ×" + c : "") + " <dim>· Ballons +5";
    }

    @Override
    public void cleanup() {
        for (var a : balloons.keySet()) a.remove();
        balloons.clear();
        List<Block> l = new ArrayList<>(targets.keySet());
        targets.clear();
        for (Block b : l) b.setType(Material.AIR, false);
    }
}
