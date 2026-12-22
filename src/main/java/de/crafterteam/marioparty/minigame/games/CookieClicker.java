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
 * Keksklicker wie das Original: Klicken backt Kekse, mit den Keksen kauft man Upgrades
 * (Cursor: mehr pro Klick, Oma & Fabrik: Kekse pro Sekunde). Goldkekse lösen einen 7×-Rausch aus.
 * Gewertet werden alle gebackenen Kekse – ausgeben lohnt sich also.
 */
public final class CookieClicker extends Minigame {

    private enum Upgrade {
        CURSOR("Cursor", Material.ARROW, 15, 1.35, "+1 Keks pro Klick"),
        GRANDMA("Oma", Material.CAKE, 40, 1.4, "+2 Kekse pro Sekunde"),
        FACTORY("Fabrik", Material.FURNACE, 150, 1.45, "+8 Kekse pro Sekunde");

        final String name, info;
        final Material icon;
        final int base;
        final double growth;

        Upgrade(String name, Material icon, int base, double growth, String info) {
            this.name = name;
            this.icon = icon;
            this.base = base;
            this.growth = growth;
            this.info = info;
        }

        int price(int owned) {
            return (int) Math.round(base * Math.pow(growth, owned));
        }
    }

    private final Map<UUID, Integer> lastClick = new HashMap<>(), bank = new HashMap<>(), frenzyUntil = new HashMap<>(), goldUntil = new HashMap<>();
    private final Map<UUID, int[]> owned = new HashMap<>();
    private ItemDisplay cookie;
    private int now;

    public CookieClicker(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 40;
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
        owned.put(p.getUniqueId(), new int[Upgrade.values().length]);
        bank.put(p.getUniqueId(), 0);
        hotbar(p);
        run.plugin().pack().apply(p);
    }

    private void hotbar(Player p) {
        p.getInventory().setItem(0, Items.model(Items.make(Material.COOKIE, "mg", "<coin><b>Keks", "<dim>» Klicken, klicken, klicken!"), "cookie"));
        int[] o = owned.get(p.getUniqueId());
        int have = bank.getOrDefault(p.getUniqueId(), 0);
        for (Upgrade u : Upgrade.values()) {
            int price = u.price(o[u.ordinal()]);
            ItemStack it = Items.make(u.icon, "mg", (have >= price ? "<ok><b>" : "<bad><b>") + u.name + " <dim>(" + o[u.ordinal()] + ")",
                    "<mut>" + u.info, "<mut>Preis: <coin>" + price + " Kekse", "", "<dim>» Auswählen & klicken zum Kaufen");
            it.setAmount(Math.max(1, Math.min(64, o[u.ordinal()])));
            p.getInventory().setItem(2 + u.ordinal() * 2, it);
        }
    }

    @Override
    public boolean frozen(Player p) {
        return true;
    }

    private int perClick(UUID id) {
        return 1 + owned.get(id)[Upgrade.CURSOR.ordinal()];
    }

    private int perSecond(UUID id) {
        int[] o = owned.get(id);
        return o[Upgrade.GRANDMA.ordinal()] * 2 + o[Upgrade.FACTORY.ordinal()] * 8;
    }

    private void bake(Player p, int n) {
        UUID id = p.getUniqueId();
        if (frenzyUntil.getOrDefault(id, -1) >= now) n *= 7;
        bank.merge(id, n, Integer::sum);
        run.addScore(p, n);
    }

    @Override
    public void tick(int t) {
        now = t;
        if (cookie != null && cookie.isValid() && t % 2 == 0) {
            Location l = cookie.getLocation();
            l.setYaw((l.getYaw() + 6) % 360);
            cookie.teleport(l);
        }
        if (t % 20 == 0) {
            for (Player p : run.online()) {
                if (!owned.containsKey(p.getUniqueId())) continue;
                int ps = perSecond(p.getUniqueId());
                if (ps > 0) bake(p, ps);
                hotbar(p);
            }
        }
        if (t % 100 == 50) {
            for (Player p : run.online()) {
                if (run.game().random().nextInt(3) != 0) continue;
                goldUntil.put(p.getUniqueId(), t + 30);
                Msg.title(p, "", "<coin><b>★ GOLDKEKS! ★ <txt>Jetzt klicken: 7× Kekse!", 25);
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.6f);
            }
        }
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        e.setCancelled(true);
        if (!run.running() || e.getHand() == EquipmentSlot.OFF_HAND) return;
        UUID id = p.getUniqueId();
        if (!owned.containsKey(id) || lastClick.getOrDefault(id, -1) == now) return;
        lastClick.put(id, now);
        int slot = p.getInventory().getHeldItemSlot();
        for (Upgrade u : Upgrade.values()) {
            if (slot != 2 + u.ordinal() * 2) continue;
            int price = u.price(owned.get(id)[u.ordinal()]);
            if (bank.getOrDefault(id, 0) < price) {
                Msg.bar(p, "<bad>Zu wenig Kekse für " + u.name + " (" + price + ")");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1.2f);
                return;
            }
            bank.merge(id, -price, Integer::sum);
            owned.get(id)[u.ordinal()]++;
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
            Msg.bar(p, "<ok>" + u.name + " gekauft!");
            hotbar(p);
            return;
        }
        Integer gold = goldUntil.get(id);
        if (gold != null && gold >= now) {
            goldUntil.remove(id);
            frenzyUntil.put(id, now + 60);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.8f);
            p.getWorld().spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1.5, 0), 25, 0.4, 0.4, 0.4, 0);
            Msg.title(p, "", "<coin><b>KEKSRAUSCH! <txt>3 Sekunden 7×", 30);
        }
        bake(p, perClick(id));
        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.4f, 1.6f + (run.score(id) % 5) * 0.05f);
    }

    @Override
    public String status(UUID id) {
        if (!owned.containsKey(id)) return null;
        return "<coin>● <txt><b>" + bank.getOrDefault(id, 0) + "</b> <mut>Kekse <dim>· <mut>gebacken <txt>" + run.score(id)
                + " <dim>· <mut>" + perSecond(id) + "/s" + (frenzyUntil.getOrDefault(id, -1) >= now ? " <coin><b>RAUSCH!" : "");
    }

    @Override
    public void cleanup() {
        if (cookie != null) cookie.remove();
    }
}
