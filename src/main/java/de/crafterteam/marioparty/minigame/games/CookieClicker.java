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
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keksklicker (Mini-Cookies): Jeder steht auf seinem Podest vor einem Riesenkeks und klickt.
 * Max. ein Klick pro Tick (gegen Makros), ab und zu ein Goldkeks (+10).
 */
public final class CookieClicker extends Minigame {

    private final Map<UUID, Integer> lastClick = new HashMap<>();
    private final Map<UUID, Integer> goldUntil = new HashMap<>();
    private ItemDisplay cookie;
    private int now;

    public CookieClicker(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 15;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, 9.5, Material.BROWN_TERRACOTTA);
        b.disk(w, cx, y, cz, 2.5, Material.BROWN_CONCRETE);
        b.then(() -> cookie = w.spawn(new Location(w, cx + 0.5, y + 3.2, cz + 0.5), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.COOKIE));
            d.setBillboard(Display.Billboard.CENTER);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(4f), new AxisAngle4f()));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(0xF59E0B));
        }));
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 6);
    }

    @Override
    public void prepare(Player p) {
        p.getInventory().setItem(0, Items.model(Items.make(Material.COOKIE, "mg", "<coin><b>Keks", "<dim>» Klicken, klicken, klicken!"), "cookie"));
        run.plugin().pack().apply(p);
    }

    @Override
    public boolean frozen(Player p) {
        return true;
    }

    @Override
    public void tick(int t) {
        now = t;
        if (cookie != null && cookie.isValid() && t % 2 == 0) {
            Location l = cookie.getLocation();
            l.setYaw((l.getYaw() + 6) % 360);
            cookie.teleport(l);
        }
        if (t % 60 == 30) {
            for (Player p : run.online()) {
                if (run.game().random().nextInt(3) != 0) continue;
                goldUntil.put(p.getUniqueId(), t + 25);
                Msg.title(p, "", "<coin><b>★ GOLDKEKS! ★ <txt>Jetzt klicken: +10", 20);
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.6f);
            }
        }
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        e.setCancelled(true);
        if (!run.running() || e.getHand() == EquipmentSlot.OFF_HAND) return;
        UUID id = p.getUniqueId();
        if (lastClick.getOrDefault(id, -1) == now) return;
        lastClick.put(id, now);
        Integer gold = goldUntil.get(id);
        if (gold != null && gold >= now) {
            goldUntil.remove(id);
            run.addScore(p, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.8f);
            p.getWorld().spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1.5, 0), 15, 0.4, 0.4, 0.4, 0);
        } else {
            run.addScore(p, 1);
            p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.4f, 1.6f + (run.score(id) % 5) * 0.05f);
        }
    }

    @Override
    public String status(UUID id) {
        return "<coin>● <txt><b>" + run.score(id) + "</b> <mut>Kekse";
    }

    @Override
    public void cleanup() {
        if (cookie != null) cookie.remove();
    }
}
