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
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Paintball: Farbkugeln färben Boden und Wände in deiner (Team-)Farbe. Am Ende zählt die eingefärbte Fläche.
 * Wer getroffen wird, ist kurz langsam und hinterlässt einen Farbklecks.
 */
public final class Paintball extends Minigame {

    private static final int HALF = 13, WALL = 4;
    private static final Material[] PAINT = {Material.RED_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.YELLOW_CONCRETE,
            Material.PURPLE_CONCRETE, Material.ORANGE_CONCRETE, Material.PINK_CONCRETE, Material.CYAN_CONCRETE};
    private static final Material BASE = Material.WHITE_CONCRETE;

    private final Map<Block, UUID> owner = new HashMap<>();
    private final Map<UUID, Integer> color = new HashMap<>(), cooldown = new HashMap<>();

    public Paintball(MinigameRunner run) {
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
        b.fill(w, cx - HALF, y, cz - HALF, cx + HALF, y, cz + HALF, BASE);
        for (int h = 1; h <= WALL; h++) {
            b.fill(w, cx - HALF, y + h, cz - HALF, cx + HALF, y + h, cz - HALF, BASE);
            b.fill(w, cx - HALF, y + h, cz + HALF, cx + HALF, y + h, cz + HALF, BASE);
            b.fill(w, cx - HALF, y + h, cz - HALF, cx - HALF, y + h, cz + HALF, BASE);
            b.fill(w, cx + HALF, y + h, cz - HALF, cx + HALF, y + h, cz + HALF, BASE);
        }
        b.fill(w, cx - HALF, y + WALL + 1, cz - HALF, cx + HALF, y + WALL + 3, cz - HALF, Material.BARRIER);
        b.fill(w, cx - HALF, y + WALL + 1, cz + HALF, cx + HALF, y + WALL + 3, cz + HALF, Material.BARRIER);
        b.fill(w, cx - HALF, y + WALL + 1, cz - HALF, cx - HALF, y + WALL + 3, cz + HALF, Material.BARRIER);
        b.fill(w, cx + HALF, y + WALL + 1, cz - HALF, cx + HALF, y + WALL + 3, cz + HALF, Material.BARRIER);
        // Deckung: weiße Blöcke zum Einfärben und Verstecken
        java.util.Random r = new java.util.Random(run.game().random().nextLong());
        for (int i = 0; i < 14; i++) {
            int x = cx - HALF + 3 + r.nextInt(HALF * 2 - 5), z = cz - HALF + 3 + r.nextInt(HALF * 2 - 5);
            int w2 = 1 + r.nextInt(3), hgt = 1 + r.nextInt(2);
            if (r.nextBoolean()) b.fill(w, x, y + 1, z, x + w2, y + hgt, z, BASE);
            else b.fill(w, x, y + 1, z, x, y + hgt, z + w2, BASE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, HALF - 3);
    }

    private int colorOf(Player p) {
        int t = run.team(p);
        return t >= 0 ? t : color.getOrDefault(p.getUniqueId(), 0);
    }

    @Override
    public void prepare(Player p) {
        color.put(p.getUniqueId(), run.indexOf(p) % PAINT.length);
        p.getInventory().setItem(0, Items.make(Material.SNOWBALL, "mg", "<acc><b>Farbkugel-Werfer", "<mut>Rechtsklick: schießen"));
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        e.setCancelled(true);
        if (!run.running() || !e.getAction().isRightClick() || e.getHand() == EquipmentSlot.OFF_HAND || !run.isAlive(p)) return;
        int t = run.elapsedTicks();
        if (cooldown.getOrDefault(p.getUniqueId(), -1) > t) return;
        cooldown.put(p.getUniqueId(), t + 4);
        Snowball s = p.launchProjectile(Snowball.class, p.getLocation().getDirection().multiply(1.8));
        s.addScoreboardTag("marioparty");
        p.playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.6f, 1.4f);
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player p) || !run.contains(p) || !run.running()) return;
        Block hit = e.getHitBlock();
        if (e.getHitEntity() instanceof Player victim && run.isAlive(victim) && victim != p && !run.sameTeam(p, victim)) {
            hit = victim.getLocation().add(0, -0.5, 0).getBlock();
            victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, false, false, false));
            Vector kb = victim.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            if (kb.lengthSquared() > 0.01) victim.setVelocity(kb.normalize().multiply(0.4).setY(0.2));
            run.addScore(p, 3);
            Msg.bar(victim, "<bad>Getroffen von " + run.name(p) + "!");
        }
        if (hit == null) return;
        paint(p, hit, e.getHitEntity() instanceof Player ? 2 : 1);
    }

    private void paint(Player p, Block center, int radius) {
        Material m = PAINT[colorOf(p) % PAINT.length];
        for (int dx = -radius; dx <= radius; dx++)
            for (int dy = -radius; dy <= radius; dy++)
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz > radius * radius + 1) continue;
                    Block b = center.getRelative(dx, dy, dz);
                    if (!paintable(b)) continue;
                    UUID before = owner.put(b, p.getUniqueId());
                    if (p.getUniqueId().equals(before)) continue;
                    if (before != null) {
                        Player o = org.bukkit.Bukkit.getPlayer(before);
                        if (o != null && run.contains(o)) run.addScore(o, -1);
                    }
                    run.addScore(p, 1);
                    b.setType(m, false);
                }
        center.getWorld().spawnParticle(Particle.BLOCK, center.getLocation().add(0.5, 1, 0.5), 10, 0.3, 0.2, 0.3, m.createBlockData());
        center.getWorld().playSound(center.getLocation(), Sound.BLOCK_HONEY_BLOCK_STEP, 0.6f, 1.2f);
    }

    private boolean paintable(Block b) {
        int dx = Math.abs(b.getX() - run.cx()), dz = Math.abs(b.getZ() - run.cz()), dy = b.getY() - run.floorY();
        if (dx > HALF || dz > HALF || dy < 0 || dy > WALL) return false;
        Material t = b.getType();
        if (t == BASE) return true;
        for (Material m : PAINT) if (m == t) return true;
        return false;
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
    }

    @Override
    public String status(UUID id) {
        long mine = owner.values().stream().filter(id::equals).count();
        return "<acc>🎨 <txt><b>" + mine + "</b> <mut>Blöcke <dim>· <mut>Punkte <txt>" + run.score(id);
    }

    @Override
    public void cleanup() {
        owner.clear();
    }
}
