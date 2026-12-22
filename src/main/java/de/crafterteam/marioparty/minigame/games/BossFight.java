package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Ravager;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.UUID;

/**
 * Finale: Alle gegen den Boss. Punkte = verursachter Schaden. Wer stirbt, verliert Punkte und kommt zurück.
 * Fällt der Boss, bekommen alle einen Bonus und der letzte Treffer extra.
 */
public final class BossFight extends Minigame {

    private static final int R = 15;
    private Ravager boss;
    private double maxHp;
    private final BossBar hpBar = BossBar.bossBar(Msg.mm("<bad><b>Riesen-Ravager"), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);

    public BossFight(MinigameRunner run) {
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

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        for (int x = -R - 1; x <= R + 1; x++)
            for (int z = -R - 1; z <= R + 1; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > R + 1.2) continue;
                if (d > R) {
                    for (int h = 1; h <= 3; h++) b.set(w, cx + x, y + h, cz + z, h == 3 ? Material.RED_NETHER_BRICK_WALL : Material.RED_NETHER_BRICKS);
                    b.set(w, cx + x, y, cz + z, Material.RED_NETHER_BRICKS);
                    continue;
                }
                int r = Math.floorMod(x * 13 + z * 7, 9);
                Material m = d > R - 2 ? Material.CRIMSON_NYLIUM : r == 0 ? Material.MAGMA_BLOCK : r < 3 ? Material.POLISHED_BLACKSTONE_BRICKS
                        : Material.POLISHED_BLACKSTONE;
                b.set(w, cx + x, y, cz + z, m);
            }
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6;
            int px = (int) Math.round(Math.cos(a) * (R - 4)), pz = (int) Math.round(Math.sin(a) * (R - 4));
            for (int h = 1; h <= 4; h++) b.set(w, cx + px, y + h, cz + pz, h == 4 ? Material.SHROOMLIGHT : Material.BLACKSTONE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, R - 2);
    }

    @Override
    public void prepare(Player p) {
        ItemStack sword = Items.make(Material.DIAMOND_SWORD, "mg", "<acc><b>Heldenschwert");
        sword.editMeta(m -> m.setUnbreakable(true));
        ItemStack bow = Items.make(Material.BOW, "mg", "<acc><b>Heldenbogen");
        bow.editMeta(m -> {
            m.setUnbreakable(true);
            m.addEnchant(Enchantment.INFINITY, 1, true);
        });
        p.getInventory().setItem(0, sword);
        p.getInventory().setItem(1, bow);
        p.getInventory().setItem(9, new ItemStack(Material.ARROW));
        p.getInventory().setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
        p.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET));
    }

    @Override
    public void start() {
        Location at = run.center().add(0, 0, 0);
        maxHp = Math.max(1, run.plugin().getConfig().getInt("boss-finale.health-per-player", 120)) * Math.max(1, run.size());
        boss = run.world().spawn(at, Ravager.class, r -> {
            r.customName(Msg.mm("<bad><b>Riesen-Ravager"));
            r.setCustomNameVisible(true);
            r.setPersistent(false);
            r.setRemoveWhenFarAway(false);
            r.setGlowing(true);
            var hp = r.getAttribute(Attribute.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(Math.min(1024, maxHp));
            r.setHealth(Math.min(1024, maxHp));
            var dmg = r.getAttribute(Attribute.ATTACK_DAMAGE);
            if (dmg != null) dmg.setBaseValue(6);
            var scale = r.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(1.6);
        });
        maxHp = Math.min(1024, maxHp);
        for (Player p : run.online()) {
            p.showBossBar(hpBar);
            Msg.title(p, "<bad><b>BOSS-FINALE!", "<mut>Alle gegen den Riesen-Ravager", 50);
            p.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f, 0.7f);
        }
    }

    @Override
    public void tick(int t) {
        if (boss == null || !boss.isValid()) return;
        hpBar.progress((float) Math.max(0, Math.min(1, boss.getHealth() / maxHp)));
        if (t % 40 == 0 || boss.getTarget() == null) {
            Player near = null;
            double best = Double.MAX_VALUE;
            for (Player p : run.alive()) {
                double d = p.getLocation().distanceSquared(boss.getLocation());
                if (d < best) {
                    best = d;
                    near = p;
                }
            }
            if (near != null) boss.setTarget(near);
        }
        // Stampfer: Schockwelle alle 8 Sekunden
        if (t % 160 == 0) {
            Location c = boss.getLocation();
            c.getWorld().spawnParticle(Particle.EXPLOSION, c, 6, 2, 0.2, 2, 0);
            c.getWorld().playSound(c, Sound.ENTITY_RAVAGER_STUNNED, 1f, 0.6f);
            for (Player p : run.alive()) {
                Vector v = p.getLocation().toVector().subtract(c.toVector());
                if (v.lengthSquared() > 36) continue;
                v.setY(0);
                if (v.lengthSquared() < 0.01) v = new Vector(1, 0, 0);
                p.setVelocity(v.normalize().multiply(1.3).setY(0.6));
            }
        }
        // Sicherheitsnetz: Boss bleibt in der Arena
        if (boss.getLocation().getY() < run.floorY() - 3) boss.teleport(run.center());
    }

    @Override
    public void onEntityDamage(EntityDamageByEntityEvent e) {
        if (boss == null || e.getEntity() != boss) return;
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player s) d = s;
        if (!(d instanceof Player p) || !run.isAlive(p) || !run.running()) {
            e.setCancelled(true);
            return;
        }
        double dealt = Math.min(boss.getHealth(), e.getFinalDamage());
        run.addScore(p, (int) Math.round(dealt));
        p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.5f, 1.4f);
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (!run.running() || !(e instanceof EntityDamageByEntityEvent ev) || ev.getDamager() != boss) {
            e.setCancelled(true);
            return;
        }
        if (victim.getHealth() - e.getFinalDamage() > 0) return;
        e.setCancelled(true);
        run.addScore(victim, -Math.min(10, run.score(victim.getUniqueId())));
        var max = victim.getAttribute(Attribute.MAX_HEALTH);
        victim.setHealth(max == null ? 20 : max.getValue());
        victim.teleport(spawn(run.indexOf(victim), run.size()));
        Msg.title(victim, "<bad><b>Umgerannt!", "<mut>-10 Punkte", 30);
    }

    @Override
    public void onEntityDeath(EntityDeathEvent e) {
        if (e.getEntity() != boss) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        Player killer = boss.getKiller();
        int bonus = run.plugin().getConfig().getInt("boss-finale.kill-bonus", 30);
        for (Player p : run.alive()) run.addScore(p, bonus / 2);
        if (killer != null && run.contains(killer)) {
            run.addScore(killer, bonus);
            for (Player p : run.online()) Msg.send(p, run.name(killer) + " <mut>landet den letzten Treffer! <ok>+" + bonus);
        }
        for (Player p : run.online()) {
            Msg.title(p, "<ok><b>Boss besiegt!", "<mut>Alle bekommen einen Bonus", 50);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        boss = null;
    }

    @Override
    public boolean finished() {
        return boss == null && run.elapsedTicks() > 20;
    }

    @Override
    public String status(UUID id) {
        return "<bad>⚔ <txt><b>" + run.score(id) + "</b> <mut>Schaden";
    }

    @Override
    public void cleanup() {
        for (Player p : run.online()) p.hideBossBar(hpBar);
        if (boss != null) boss.remove();
        boss = null;
    }
}
