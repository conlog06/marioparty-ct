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
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Zombie-Ansturm (Mini-Zombies): Wellen aus den Toren, +1 pro Zombie, +3 pro Brute. Tod = -3 und Respawn. */
public final class ZombieRush extends Minigame {

    private static final int HALF = 13;
    private final List<Zombie> zombies = new ArrayList<>();

    public ZombieRush(MinigameRunner run) {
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
        for (int x = -HALF; x <= HALF; x++)
            for (int z = -HALF; z <= HALF; z++) {
                int r = Math.floorMod(x * 31 + z * 17, 7);
                b.set(w, cx + x, y, cz + z, r == 0 ? Material.MOSSY_STONE_BRICKS : r == 1 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
            }
        for (int i = -HALF - 1; i <= HALF + 1; i++)
            for (int h = 1; h <= 4; h++) {
                Material m = h == 4 ? Material.STONE_BRICK_WALL : Material.DEEPSLATE_BRICKS;
                b.set(w, cx + i, y + h, cz - HALF - 1, m);
                b.set(w, cx + i, y + h, cz + HALF + 1, m);
                b.set(w, cx - HALF - 1, y + h, cz + i, m);
                b.set(w, cx + HALF + 1, y + h, cz + i, m);
            }
        // Fackeln/Laternen in den Ecken, Kiste in der Mitte als Deko
        for (int[] c : new int[][]{{-HALF, -HALF}, {HALF, -HALF}, {-HALF, HALF}, {HALF, HALF}})
            b.set(w, cx + c[0], y + 1, cz + c[1], Material.LANTERN);
        b.set(w, cx, y + 1, cz, Material.CHISELED_STONE_BRICKS);
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 3);
    }

    @Override
    public void prepare(Player p) {
        ItemStack sword = Items.make(Material.IRON_SWORD, "mg", "<ok><b>Zombie-Schreck");
        sword.editMeta(m -> m.setUnbreakable(true));
        p.getInventory().setItem(0, sword);
        p.getInventory().setChestplate(new ItemStack(Material.CHAINMAIL_CHESTPLATE));
        p.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET));
    }

    @Override
    public void tick(int t) {
        zombies.removeIf(z -> !z.isValid());
        int every = Math.max(12, 40 - run.elapsedTicks() / 60);
        if (t % every != 0 || zombies.size() >= 12 + run.size() * 3) return;
        int gate = run.game().random().nextInt(4);
        int off = run.game().random().nextInt(2 * HALF - 3) - HALF + 2;
        int x = switch (gate) {
            case 0 -> -HALF + 1;
            case 1 -> HALF - 1;
            default -> off;
        }, z = switch (gate) {
            case 2 -> -HALF + 1;
            case 3 -> HALF - 1;
            default -> off;
        };
        boolean brute = run.game().random().nextInt(8) == 0;
        Location at = new Location(run.world(), run.cx() + x + 0.5, run.floorY() + 1, run.cz() + z + 0.5);
        Zombie zb = run.world().spawn(at, Zombie.class, zz -> {
            zz.setShouldBurnInDay(false);
            zz.setAdult();
            zz.setPersistent(false);
            zz.setRemoveWhenFarAway(false);
            zz.getEquipment().clear();
            if (brute) {
                zz.customName(Msg.mm("<bad><b>Brute"));
                var hp = zz.getAttribute(Attribute.MAX_HEALTH);
                if (hp != null) hp.setBaseValue(40);
                zz.setHealth(40);
                zz.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
            }
            var sp = zz.getAttribute(Attribute.MOVEMENT_SPEED);
            if (sp != null) sp.setBaseValue(0.27);
        });
        zombies.add(zb);
        List<Player> alive = run.alive();
        if (!alive.isEmpty()) zb.setTarget(alive.get(run.game().random().nextInt(alive.size())));
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (!run.running() || !(e instanceof EntityDamageByEntityEvent ev) || !(ev.getDamager() instanceof Zombie)) {
            e.setCancelled(true);
            return;
        }
        if (victim.getHealth() - e.getFinalDamage() > 0) return;
        e.setCancelled(true);
        run.addScore(victim, -Math.min(3, run.score(victim.getUniqueId())));
        victim.setHealth(20);
        victim.teleport(spawn(run.indexOf(victim), run.size()));
        Msg.title(victim, "<bad><b>Erwischt!", "<mut>-3 Punkte", 30);
        victim.playSound(victim.getLocation(), Sound.ENTITY_ZOMBIE_VILLAGER_CURE, 0.6f, 1.4f);
    }

    @Override
    public void onEntityDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Zombie z) || !zombies.contains(z)) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        Player killer = z.getKiller();
        if (killer == null || !run.contains(killer)) return;
        boolean brute = z.customName() != null;
        run.addScore(killer, brute ? 3 : 1);
        killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, brute ? 0.8f : 1.4f);
    }

    @Override
    public String status(UUID id) {
        return "<ok>☠ <txt><b>" + run.score(id) + "</b> <mut>Punkte";
    }

    @Override
    public void cleanup() {
        for (Zombie z : zombies) z.remove();
        zombies.clear();
    }
}
