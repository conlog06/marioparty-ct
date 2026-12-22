package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;

/** Spleef: Schnee abbauen, Schneebälle zerstören Schnee. Unten wartet Lava-Optik (Magma), aber nur der Fall zählt. */
public final class Spleef extends Minigame {

    private static final int LAYER = 5;
    private final de.crafterteam.marioparty.minigame.PowerUps powerUps;

    public Spleef(MinigameRunner run) {
        super(run);
        powerUps = new de.crafterteam.marioparty.minigame.PowerUps(run, 11, 8, de.crafterteam.marioparty.minigame.PowerUps.Type.SNOWBALLS,
                de.crafterteam.marioparty.minigame.PowerUps.Type.SPEED, de.crafterteam.marioparty.minigame.PowerUps.Type.JUMP,
                de.crafterteam.marioparty.minigame.PowerUps.Type.BLINDNESS);
    }

    private boolean isLayer(int y) {
        int d = run.floorY() - y;
        return d == 0 || d == LAYER || d == 2 * LAYER;
    }

    @Override
    public void tick(int t) {
        powerUps.tick(t, run.floorY());
        // ab 60 s bröckelt die oberste Ebene zufällig weg
        if (t > 60 * 20 && t % 4 == 0) {
            for (int i = 0; i < 3; i++) {
                int x = run.cx() + run.game().random().nextInt(27) - 13, z = run.cz() + run.game().random().nextInt(27) - 13;
                Block b = run.world().getBlockAt(x, run.floorY(), z);
                if (b.getType() == Material.SNOW_BLOCK) b.setType(Material.AIR, false);
            }
        }
    }

    @Override
    public void cleanup() {
        powerUps.cleanup();
    }

    @Override
    public int duration() {
        return 120;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        // drei Ebenen Schnee – wer durch alle fällt, ist raus
        b.disk(w, cx, y, cz, 13, Material.SNOW_BLOCK);
        b.disk(w, cx, y - LAYER, cz, 11, Material.SNOW_BLOCK);
        b.disk(w, cx, y - 2 * LAYER, cz, 9, Material.SNOW_BLOCK);
        for (int i = 0; i < 360; i += 4) {
            double a = Math.toRadians(i);
            int x = cx + (int) Math.round(Math.cos(a) * 14.5), z = cz + (int) Math.round(Math.sin(a) * 14.5);
            b.fill(w, x, y - 2 * LAYER - 2, z, x, y + 3, z, Material.PACKED_ICE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, run.duel() ? 4 : 8);
    }

    @Override
    public void prepare(Player p) {
        p.setGameMode(GameMode.SURVIVAL);
        ItemStack shovel = Items.make(Material.DIAMOND_SHOVEL, "mg", "<pri><b>Spleef-Schaufel");
        shovel.editMeta(m -> {
            m.addEnchant(Enchantment.EFFICIENCY, 5, true);
            m.setUnbreakable(true);
        });
        p.getInventory().setItem(0, shovel);
    }

    @Override
    public boolean onBreak(Player p, Block b) {
        if (!run.running() || b.getType() != Material.SNOW_BLOCK || !isLayer(b.getY())) return false;
        b.setType(Material.AIR, false);
        p.getInventory().addItem(new ItemStack(Material.SNOWBALL));
        return false; // selbst entfernt (ohne Drops)
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball) || e.getHitBlock() == null) return;
        Block b = e.getHitBlock();
        if (b.getType() == Material.SNOW_BLOCK && isLayer(b.getY())) {
            b.setType(Material.AIR, false);
            b.getWorld().playSound(b.getLocation(), Sound.BLOCK_SNOW_BREAK, 1f, 1f);
        }
    }

    @Override
    public double voidY() {
        return run.floorY() - 2 * LAYER - 4;
    }
}
