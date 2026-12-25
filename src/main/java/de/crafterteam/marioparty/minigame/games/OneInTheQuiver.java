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
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Einer im Köcher: Bogen mit genau einem Pfeil, ein Pfeiltreffer ist tödlich. Jeder Kill gibt einen Punkt und einen neuen Pfeil.
 * Im Nahkampf mit dem Schwert. Wer stirbt, kommt nach 2 Sekunden wieder – die meisten Punkte gewinnen.
 */
public final class OneInTheQuiver extends Minigame {

    private static final int HALF = 14;
    private final Map<UUID, Integer> deaths = new HashMap<>(), respawn = new HashMap<>();

    public OneInTheQuiver(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 90;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.fill(w, cx - HALF, y, cz - HALF, cx + HALF, y, cz + HALF, Material.GRASS_BLOCK);
        for (int h = 1; h <= 4; h++) {
            b.fill(w, cx - HALF, y + h, cz - HALF, cx + HALF, y + h, cz - HALF, Material.STONE_BRICKS);
            b.fill(w, cx - HALF, y + h, cz + HALF, cx + HALF, y + h, cz + HALF, Material.STONE_BRICKS);
            b.fill(w, cx - HALF, y + h, cz - HALF, cx - HALF, y + h, cz + HALF, Material.STONE_BRICKS);
            b.fill(w, cx + HALF, y + h, cz - HALF, cx + HALF, y + h, cz + HALF, Material.STONE_BRICKS);
        }
        java.util.Random r = new java.util.Random(run.game().random().nextLong());
        // Ruinen, Bäume und eine erhöhte Mitte zum Zielen
        b.fill(w, cx - 2, y + 1, cz - 2, cx + 2, y + 1, cz + 2, Material.COBBLESTONE);
        b.fill(w, cx - 1, y + 2, cz - 1, cx + 1, y + 2, cz + 1, Material.MOSSY_COBBLESTONE);
        for (int i = 0; i < 10; i++) {
            int x = cx + r.nextInt(HALF * 2 - 5) - HALF + 3, z = cz + r.nextInt(HALF * 2 - 5) - HALF + 3;
            if (Math.abs(x - cx) < 4 && Math.abs(z - cz) < 4) continue;
            if (r.nextBoolean()) {
                b.fill(w, x, y + 1, z, x, y + 3, z, Material.OAK_LOG);
                b.fill(w, x - 1, y + 4, z - 1, x + 1, y + 4, z + 1, Material.OAK_LEAVES);
            } else b.fill(w, x, y + 1, z, x + r.nextInt(3), y + 1 + r.nextInt(2), z, Material.MOSSY_STONE_BRICKS);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, HALF - 2);
    }

    private void kit(Player p) {
        p.getInventory().clear();
        ItemStack sword = new ItemStack(Material.WOODEN_SWORD);
        ItemStack bow = Items.make(Material.BOW, "mg", "<acc><b>Bogen", "<mut>Ein Treffer ist tödlich");
        sword.editMeta(m -> m.setUnbreakable(true));
        bow.editMeta(m -> m.setUnbreakable(true));
        p.getInventory().setItem(0, sword);
        p.getInventory().setItem(1, bow);
        p.getInventory().setItem(9, new ItemStack(Material.ARROW, 1));
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
    }

    @Override
    public void prepare(Player p) {
        kit(p);
    }

    @Override
    public void tick(int t) {
        if (t % 20 != 0) return;
        for (var e : new HashMap<>(respawn).entrySet()) {
            Player p = org.bukkit.Bukkit.getPlayer(e.getKey());
            if (p == null) {
                respawn.remove(e.getKey());
                continue;
            }
            if (e.getValue() > 1) {
                respawn.put(e.getKey(), e.getValue() - 1);
                continue;
            }
            respawn.remove(e.getKey());
            p.setGameMode(org.bukkit.GameMode.ADVENTURE);
            p.teleport(spawn(run.game().random().nextInt(8), 8));
            kit(p);
        }
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (!run.running() || respawn.containsKey(victim.getUniqueId()) || !(e instanceof EntityDamageByEntityEvent ev)) {
            e.setCancelled(true);
            return;
        }
        Player killer = null;
        boolean arrow = false;
        if (ev.getDamager() instanceof Arrow a && a.getShooter() instanceof Player s) {
            killer = s;
            arrow = true;
            a.remove();
        } else if (ev.getDamager() instanceof Player d) killer = d;
        if (killer == null || killer == victim || !run.isAlive(killer)) {
            e.setCancelled(true);
            return;
        }
        if (!arrow && victim.getHealth() - e.getFinalDamage() > 0) return;
        e.setCancelled(true);
        kill(victim, killer, arrow);
    }

    private void kill(Player victim, Player killer, boolean arrow) {
        run.addScore(killer, 1);
        killer.getInventory().addItem(new ItemStack(Material.ARROW, 1));
        killer.playSound(killer.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1.2f);
        deaths.merge(victim.getUniqueId(), 1, Integer::sum);
        for (Player o : run.online())
            Msg.send(o, run.name(killer) + " <mut>" + (arrow ? "trifft" : "besiegt") + " " + run.name(victim) + (arrow ? " <dim>(Pfeil)" : ""));
        victim.getInventory().clear();
        victim.setGameMode(org.bukkit.GameMode.SPECTATOR);
        respawn.put(victim.getUniqueId(), 2);
        Msg.title(victim, "<bad>Erwischt!", "<mut>Gleich geht's weiter", 30);
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent e) {
        // Fehlschuss: Pfeil kommt nach 5 Sekunden zurück, damit niemand ohne dasteht
        if (!(e.getEntity() instanceof Arrow a) || !(a.getShooter() instanceof Player s) || e.getHitEntity() != null) return;
        a.remove();
        org.bukkit.Bukkit.getScheduler().runTaskLater(run.plugin(), () -> {
            if (run.running() && run.isAlive(s) && !respawn.containsKey(s.getUniqueId()) && !s.getInventory().contains(Material.ARROW))
                s.getInventory().addItem(new ItemStack(Material.ARROW, 1));
        }, 100L);
    }

    @Override
    public void onFall(Player p) {
        p.teleport(spawn(run.game().random().nextInt(8), 8));
    }

    @Override
    public String status(UUID id) {
        return "<acc>➶ <txt><b>" + run.score(id) + "</b> <mut>Kills <dim>· <mut>Tode <txt>" + deaths.getOrDefault(id, 0);
    }

    @Override
    public void cleanup() {
        for (Player p : run.online()) if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR && run.contains(p)) p.setGameMode(org.bukkit.GameMode.ADVENTURE);
    }
}
