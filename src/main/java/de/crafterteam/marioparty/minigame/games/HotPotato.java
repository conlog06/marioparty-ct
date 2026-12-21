package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;

/** Heiße Kartoffel: TNT auf dem Kopf, per Schlag weitergeben. Explodiert nach 12–20 s. */
public final class HotPotato extends Minigame {

    private Player holder;
    private int fuse, passCooldown;

    public HotPotato(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 180;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, 10.5, Material.STRIPPED_OAK_WOOD);
        b.disk(w, cx, y, cz, 6.5, Material.OAK_PLANKS);
        for (int i = 0; i < 360; i += 5) {
            double a = Math.toRadians(i);
            b.set(w, cx + (int) Math.round(Math.cos(a) * 11), y + 1, cz + (int) Math.round(Math.sin(a) * 11), Material.OAK_FENCE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 6);
    }

    @Override
    public void start() {
        newHolder();
    }

    private void newHolder() {
        List<Player> alive = run.alive();
        if (alive.size() < 2) return;
        give(alive.get(run.game().random().nextInt(alive.size())));
        fuse = 20 * (12 + run.game().random().nextInt(9));
    }

    private void give(Player p) {
        if (holder != null && holder.isOnline()) {
            holder.getInventory().setHelmet(null);
            holder.setGlowing(false);
            holder.removePotionEffect(PotionEffectType.SPEED);
        }
        holder = p;
        p.getInventory().setHelmet(new ItemStack(Material.TNT));
        p.setGlowing(true);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 60, 1, false, false, false));
        Msg.title(p, "<bad><b>Du hast die Kartoffel!", "<mut>Schlag jemanden, um sie loszuwerden", 30);
        p.playSound(p.getLocation(), Sound.ENTITY_TNT_PRIMED, 1f, 1.2f);
        passCooldown = 10;
    }

    @Override
    public void tick(int t) {
        if (holder == null) return;
        if (passCooldown > 0) passCooldown--;
        fuse--;
        if (t % 10 == 0) {
            String s = "<bad>✹ " + run.name(holder) + " <mut>hat die Kartoffel <dim>· <bad>" + (fuse / 20 + 1) + "s";
            for (Player p : run.online()) Msg.bar(p, s);
            holder.getWorld().spawnParticle(Particle.SMOKE, holder.getLocation().add(0, 2.3, 0), 4, 0.1, 0.1, 0.1, 0.01);
        }
        if (fuse <= 60 && fuse % 10 == 0 && holder.isOnline())
            holder.getWorld().playSound(holder.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 2f);
        if (fuse <= 0) {
            Player boom = holder;
            holder = null;
            boom.getInventory().setHelmet(null);
            boom.setGlowing(false);
            boom.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, boom.getLocation(), 1);
            boom.getWorld().playSound(boom.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
            run.eliminate(boom, "ist explodiert");
            newHolder();
        }
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
        if (!run.running() || !(e instanceof EntityDamageByEntityEvent ev) || !(ev.getDamager() instanceof Player d)) return;
        if (d != holder || passCooldown > 0 || !run.isAlive(victim)) return;
        give(victim);
        for (Player p : run.online()) Msg.send(p, run.name(d) + " <mut>gibt die Kartoffel an " + run.name(victim) + "<mut>.");
    }

    @Override
    public void onEliminate(Player p) {
        if (p == holder) {
            holder = null;
            p.setGlowing(false);
            newHolder();
        }
    }

    @Override
    public void cleanup() {
        if (holder != null && holder.isOnline()) holder.setGlowing(false);
    }
}
