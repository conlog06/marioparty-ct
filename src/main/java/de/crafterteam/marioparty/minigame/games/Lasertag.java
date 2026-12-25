package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lasertag: Treffe so viele Spieler wie möglich mit deinem Laserblaster (Rechtsklick, Strahl durch die Luft).
 * Getroffene werden umgesetzt und sind 2 Sekunden geschützt. Jeder gegen jeden.
 */
public final class Lasertag extends Minigame {

    private static final int HALF = 15;
    private static final Color[] BEAM = {Color.RED, Color.BLUE, Color.LIME, Color.YELLOW, Color.PURPLE, Color.ORANGE, Color.FUCHSIA, Color.AQUA};

    private final Map<UUID, Integer> cooldown = new HashMap<>(), shield = new HashMap<>(), streak = new HashMap<>();

    public Lasertag(MinigameRunner run) {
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
        b.fill(w, cx - HALF, y, cz - HALF, cx + HALF, y, cz + HALF, Material.BLACK_CONCRETE);
        for (int h = 1; h <= 5; h++) {
            Material m = h == 5 ? Material.SEA_LANTERN : Material.GRAY_CONCRETE;
            b.fill(w, cx - HALF, y + h, cz - HALF, cx + HALF, y + h, cz - HALF, m);
            b.fill(w, cx - HALF, y + h, cz + HALF, cx + HALF, y + h, cz + HALF, m);
            b.fill(w, cx - HALF, y + h, cz - HALF, cx - HALF, y + h, cz + HALF, m);
            b.fill(w, cx + HALF, y + h, cz - HALF, cx + HALF, y + h, cz + HALF, m);
        }
        // Labyrinth aus Säulen und Mauern mit Leuchtstreifen
        java.util.Random r = new java.util.Random(run.game().random().nextLong());
        for (int x = -HALF + 4; x <= HALF - 4; x += 4)
            for (int z = -HALF + 4; z <= HALF - 4; z += 4) {
                if (r.nextInt(3) == 0) continue;
                int len = 1 + r.nextInt(3);
                boolean alongX = r.nextBoolean();
                for (int i = 0; i < len; i++) {
                    int bx = cx + x + (alongX ? i : 0), bz = cz + z + (alongX ? 0 : i);
                    for (int h = 1; h <= 3; h++) b.set(w, bx, y + h, bz, h == 2 ? Material.CYAN_STAINED_GLASS : Material.GRAY_CONCRETE);
                }
            }
        for (int x = -HALF + 2; x <= HALF - 2; x += 6)
            for (int z = -HALF + 2; z <= HALF - 2; z += 6) b.set(w, cx + x, y, cz + z, Material.SEA_LANTERN);
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, HALF - 2);
    }

    @Override
    public void prepare(Player p) {
        p.getInventory().setItem(0, Items.make(Material.IRON_HORSE_ARMOR, "mg", "<#22D3EE><b>Laserblaster", "<mut>Rechtsklick: schießen"));
    }

    private Location randomSpot() {
        var r = run.game().random();
        for (int i = 0; i < 20; i++) {
            Location l = new Location(run.world(), run.cx() + r.nextInt(HALF * 2 - 3) - HALF + 2 + 0.5, run.floorY() + 1, run.cz() + r.nextInt(HALF * 2 - 3) - HALF + 2 + 0.5);
            if (l.getBlock().getType().isAir() && l.clone().add(0, 1, 0).getBlock().getType().isAir()) return l;
        }
        return run.center().add(0, 1, 0);
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        e.setCancelled(true);
        if (!run.running() || !e.getAction().isRightClick() || e.getHand() == EquipmentSlot.OFF_HAND || !run.isAlive(p)) return;
        int t = run.elapsedTicks();
        if (cooldown.getOrDefault(p.getUniqueId(), -1) > t) return;
        cooldown.put(p.getUniqueId(), t + 12);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult hit = run.world().rayTrace(eye, dir, 40, org.bukkit.FluidCollisionMode.NEVER, true, 0.3,
                en -> en instanceof Player o && o != p && run.isAlive(o));
        double dist = hit == null ? 40 : hit.getHitPosition().distance(eye.toVector());
        Color c = BEAM[run.indexOf(p) % BEAM.length];
        Particle.DustOptions dust = new Particle.DustOptions(c, 0.8f);
        for (double d = 1; d < dist; d += 0.5) run.world().spawnParticle(Particle.DUST, eye.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0, dust);
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.5f, 2f);
        if (hit == null || !(hit.getHitEntity() instanceof Player victim)) {
            streak.put(p.getUniqueId(), 0);
            return;
        }
        if (shield.getOrDefault(victim.getUniqueId(), -1) > t) return;
        int s = streak.merge(p.getUniqueId(), 1, Integer::sum);
        int pts = s >= 3 ? 2 : 1;
        run.addScore(p, pts);
        Msg.bar(p, "<ok>Treffer! +" + pts + (s >= 3 ? " <acc>(Serie ×" + s + ")" : ""));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.6f);
        victim.getWorld().spawnParticle(Particle.END_ROD, victim.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.05);
        victim.teleport(randomSpot());
        victim.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, false, false, false));
        shield.put(victim.getUniqueId(), t + 40);
        streak.put(victim.getUniqueId(), 0);
        Msg.title(victim, "<bad>Getroffen!", "<mut>von " + run.name(p), 20);
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
    }

    @Override
    public String status(UUID id) {
        int s = streak.getOrDefault(id, 0);
        return "<#22D3EE>⚡ <txt><b>" + run.score(id) + "</b> <mut>Treffer-Punkte" + (s >= 3 ? " <acc>Serie ×" + s : "");
    }
}
