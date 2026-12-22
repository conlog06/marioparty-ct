package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

/** Sumo: Rückstoß-Stock, kein Schaden. Die Plattform schrumpft nach 45 Sekunden. */
public final class Sumo extends Minigame {

    private int radius = 7;

    public Sumo(MinigameRunner run) {
        super(run);
    }

    private final de.crafterteam.marioparty.minigame.PowerUps powerUps;

    {
        powerUps = new de.crafterteam.marioparty.minigame.PowerUps(run, 5, 7, de.crafterteam.marioparty.minigame.PowerUps.Type.SUPER_STICK, de.crafterteam.marioparty.minigame.PowerUps.Type.HEAVY, de.crafterteam.marioparty.minigame.PowerUps.Type.SPEED, de.crafterteam.marioparty.minigame.PowerUps.Type.JUMP);
    }

    @Override
    public void cleanup() {
        powerUps.cleanup();
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, 7.5, Material.SMOOTH_QUARTZ);
        b.disk(w, cx, y, cz, 2.5, Material.RED_CONCRETE);
        b.disk(w, cx, y - 1, cz, 7.5, Material.QUARTZ_BRICKS);
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 5);
    }

    @Override
    public void prepare(Player p) {
        ItemStack stick = Items.make(Material.STICK, "mg", "<acc><b>Sumo-Stock");
        stick.editMeta(m -> m.addEnchant(Enchantment.KNOCKBACK, 2, true));
        p.getInventory().setItem(0, stick);
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (run.running() && e instanceof EntityDamageByEntityEvent ev && ev.getDamager() instanceof Player d && run.isAlive(d)) {
            e.setDamage(0);
            de.crafterteam.marioparty.minigame.PowerUps.useStick(d);
            return;
        }
        e.setCancelled(true);
    }

    @Override
    public void tick(int t) {
        powerUps.tick(t, run.floorY());
        // ab 45 s alle 8 s einen Ring abtragen (bis Radius 3)
        if (t >= 45 * 20 && t % (8 * 20) == 0 && radius > 3) {
            int cx = run.cx(), cz = run.cz(), y = run.floorY();
            for (int x = -radius - 1; x <= radius + 1; x++)
                for (int z = -radius - 1; z <= radius + 1; z++) {
                    double d = Math.sqrt(x * x + z * z);
                    if (d > radius - 0.5) {
                        run.world().getBlockAt(cx + x, y, cz + z).setType(Material.AIR, false);
                        run.world().getBlockAt(cx + x, y - 1, cz + z).setType(Material.AIR, false);
                    }
                }
            radius--;
        }
    }
}
