package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** TNT-Run: Blöcke verschwinden kurz nachdem man darauf stand. Drei Ebenen untereinander. */
public final class TntRun extends Minigame {

    private static final Material[] LAYERS = {Material.ORANGE_TERRACOTTA, Material.YELLOW_TERRACOTTA, Material.RED_TERRACOTTA};
    private final Map<Block, Integer> pending = new HashMap<>();

    public TntRun(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 120;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        for (int i = 0; i < LAYERS.length; i++) b.disk(w, cx, y - i * 6, cz, 12, LAYERS[i]);
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 7);
    }

    @Override
    public void prepare(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 200, 0, false, false, false));
    }

    @Override
    public double voidY() {
        return run.floorY() - 2 * 6 - 4;
    }

    @Override
    private final de.crafterteam.marioparty.minigame.PowerUps powerUps = new de.crafterteam.marioparty.minigame.PowerUps(run, 10, 6, de.crafterteam.marioparty.minigame.PowerUps.Type.SPEED, de.crafterteam.marioparty.minigame.PowerUps.Type.JUMP, de.crafterteam.marioparty.minigame.PowerUps.Type.FEATHER, de.crafterteam.marioparty.minigame.PowerUps.Type.BLINDNESS);

    @Override
    public void cleanup() {
        powerUps.cleanup();
    }

    @Override
    public void tick(int t) {
        powerUps.tick(t, run.floorY());
        if (t > 40 && t % 2 == 0) {
            for (Player p : run.alive()) {
                Location l = p.getLocation();
                for (double dx : new double[]{-0.3, 0.3})
                    for (double dz : new double[]{-0.3, 0.3}) {
                        Block b = l.clone().add(dx, -0.2, dz).getBlock();
                        if (isFloor(b)) pending.putIfAbsent(b, t + 8);
                    }
            }
        }
        Iterator<Map.Entry<Block, Integer>> it = pending.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (e.getValue() > t) continue;
            e.getKey().setType(Material.AIR, false);
            it.remove();
        }
    }

    private static boolean isFloor(Block b) {
        for (Material m : LAYERS) if (b.getType() == m) return true;
        return false;
    }
}
