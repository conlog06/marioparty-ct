package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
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

    public Archery(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 60;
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
        if (b == null || !run.running() || !run.contains(shooter)) {
            arrow.remove();
            return;
        }
        Boolean golden = targets.remove(b);
        arrow.remove();
        if (golden == null) return;
        b.setType(Material.HAY_BLOCK, false);
        run.addScore(shooter, golden ? 3 : 1);
        b.getWorld().spawnParticle(golden ? Particle.WAX_ON : Particle.CRIT, b.getLocation().add(0.5, 0.5, 1.2), 20, 0.3, 0.3, 0.1, 0.1);
        shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, golden ? 1.8f : 1.2f);
        newTarget(run.game().random().nextInt(5) == 0);
    }

    @Override
    public String status(UUID id) {
        return "<acc>◎ <txt><b>" + run.score(id) + "</b> <mut>Punkte";
    }

    @Override
    public void cleanup() {
        List<Block> l = new ArrayList<>(targets.keySet());
        targets.clear();
        for (Block b : l) b.setType(Material.AIR, false);
    }
}
