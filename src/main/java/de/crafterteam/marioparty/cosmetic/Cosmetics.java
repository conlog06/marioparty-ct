package de.crafterteam.marioparty.cosmetic;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.profile.Profile;
import de.crafterteam.marioparty.util.Gui;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.List;
import java.util.UUID;

/** Hüte, Laufspuren, Würfel-Skins und Siegestänze + Shop-Menü. */
public final class Cosmetics {

    public record DiceStyle(Material block, String text, Color glow, Particle particle) {
    }

    private static final DiceStyle DEFAULT_DICE = new DiceStyle(Material.QUARTZ_BLOCK, "<white>", Color.WHITE, Particle.FIREWORK);
    private static final Color[] RAINBOW = {Color.RED, Color.ORANGE, Color.YELLOW, Color.LIME, Color.AQUA, Color.BLUE, Color.PURPLE};

    private final MarioParty plugin;
    private int rainbow;

    public Cosmetics(MarioParty plugin) {
        this.plugin = plugin;
    }

    private Cosmetic selected(UUID id, Cosmetic.Type type) {
        String s = plugin.profiles().get(id).selected.get(type.name());
        Cosmetic c = s == null ? null : Cosmetic.byId(s);
        return c != null && c.type == type ? c : null;
    }

    // ── Anwendung ────────────────────────────────────────────────

    /** Hut-Item für den Kopf (null = keiner) */
    public ItemStack hat(UUID id) {
        Cosmetic c = selected(id, Cosmetic.Type.HAT);
        return c == null ? null : hatItem(c);
    }

    public static ItemStack hatItem(Cosmetic c) {
        ItemStack it = Items.make(c.material, null, "<acc><b>" + c.display);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
            cmd.setStrings(List.of(c.model()));
            meta.setCustomModelDataComponent(cmd);
            it.setItemMeta(meta);
        }
        return it;
    }

    public void trail(GamePlayer gp, Location at) {
        if (gp.bot) return;
        Cosmetic c = selected(gp.id, Cosmetic.Type.TRAIL);
        if (c == null) return;
        World w = at.getWorld();
        Location l = at.clone().add(0, 0.2, 0);
        switch (c) {
            case TRAIL_HEARTS -> w.spawnParticle(Particle.HEART, l.add(0, 0.6, 0), 3, 0.3, 0.2, 0.3, 0);
            case TRAIL_NOTES -> w.spawnParticle(Particle.NOTE, l.add(0, 0.8, 0), 4, 0.4, 0.2, 0.4, 1);
            case TRAIL_FLAMES -> w.spawnParticle(Particle.FLAME, l, 12, 0.3, 0.05, 0.3, 0.02);
            case TRAIL_SPARKS -> w.spawnParticle(Particle.ELECTRIC_SPARK, l, 15, 0.4, 0.1, 0.4, 0.05);
            case TRAIL_CLOUDS -> w.spawnParticle(Particle.CLOUD, l, 8, 0.3, 0.05, 0.3, 0.01);
            case TRAIL_RAINBOW -> {
                for (int i = 0; i < 6; i++)
                    w.spawnParticle(Particle.DUST, l, 3, 0.35, 0.05, 0.35, 0, new Particle.DustOptions(RAINBOW[(rainbow++) % RAINBOW.length], 1.4f));
            }
            default -> {
            }
        }
    }

    public DiceStyle diceStyle(GamePlayer gp) {
        if (gp.bot) return DEFAULT_DICE;
        Cosmetic c = selected(gp.id, Cosmetic.Type.DICE);
        if (c == null) return DEFAULT_DICE;
        return switch (c) {
            case DICE_GOLD -> new DiceStyle(Material.GOLD_BLOCK, "<gradient:#FDE047:#F59E0B>", Color.fromRGB(0xFDE047), Particle.WAX_ON);
            case DICE_FIRE -> new DiceStyle(Material.MAGMA_BLOCK, "<gradient:#F97316:#DC2626>", Color.fromRGB(0xF97316), Particle.FLAME);
            case DICE_ICE -> new DiceStyle(Material.PACKED_ICE, "<gradient:#BAE6FD:#38BDF8>", Color.fromRGB(0x7DD3FC), Particle.SNOWFLAKE);
            case DICE_RAINBOW -> new DiceStyle(Material.WHITE_STAINED_GLASS, "<rainbow>", Color.fromRGB(0xE879F9), Particle.HAPPY_VILLAGER);
            default -> DEFAULT_DICE;
        };
    }

    /** Stern gekauft / Sieg: Siegestanz (Standard: Feuerwerk in Figurfarbe) */
    public void celebrate(GamePlayer gp, Location at) {
        Cosmetic c = gp.bot ? null : selected(gp.id, Cosmetic.Type.DANCE);
        World w = at.getWorld();
        Location l = at.clone().add(0, 1, 0);
        if (c == null) {
            var game = plugin.games().all().stream().filter(g -> g.players().containsValue(gp)).findFirst().orElse(null);
            if (game != null) game.firework(at, gp.color == null ? Color.YELLOW : gp.color.color());
            return;
        }
        switch (c) {
            case DANCE_TOTEM -> {
                w.spawnParticle(Particle.TOTEM_OF_UNDYING, l, 60, 0.4, 1, 0.4, 0.4);
                w.playSound(l, Sound.ITEM_TOTEM_USE, 0.6f, 1.3f);
            }
            case DANCE_CONFETTI -> {
                for (int i = 0; i < 25; i++)
                    w.spawnParticle(Particle.DUST, l.clone().add(0, 1, 0), 4, 0.8, 0.8, 0.8, 0,
                            new Particle.DustOptions(RAINBOW[i % RAINBOW.length], 1.2f));
                w.spawnParticle(Particle.NOTE, l.clone().add(0, 1.4, 0), 8, 0.6, 0.3, 0.6, 1);
                w.playSound(l, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.7f, 1.4f);
            }
            case DANCE_LIGHTNING -> w.strikeLightningEffect(at);
            case DANCE_HEARTS -> {
                w.spawnParticle(Particle.HEART, l.clone().add(0, 1, 0), 20, 0.8, 0.6, 0.8, 0);
                w.playSound(l, Sound.ENTITY_CAT_PURREOW, 0.6f, 1.4f);
            }
            default -> {
            }
        }
    }

    // ── Shop ─────────────────────────────────────────────────────

    public void openShop(Player p) {
        openShop(p, Cosmetic.Type.HAT);
    }

    public void openShop(Player p, Cosmetic.Type tab) {
        Profile pr = plugin.profiles().get(p.getUniqueId());
        Gui g = new Gui(p, Gui.Texture.COSMETICS, "<ok>Kosmetik – " + tab.display);
        Material[] tabIcons = {Material.LEATHER_HELMET, Material.BLAZE_POWDER, Material.QUARTZ_BLOCK, Material.TOTEM_OF_UNDYING};
        Cosmetic.Type[] types = Cosmetic.Type.values();
        for (int i = 0; i < types.length; i++) {
            Cosmetic.Type t = types[i];
            ItemStack it = Items.make(tabIcons[i], null, (t == tab ? "<acc><b>» " : "<txt><b>") + t.display, "<dim>» Klicken");
            if (t == tab) Items.glow(it, true);
            g.set(10 + i * 2, it, pl -> openShop(pl, t));
        }
        long balance = balance(p);
        g.set(4, Items.model(Items.make(Material.GOLD_NUGGET, null, "<coin><b>" + (balance < 0 ? "?" : balance) + " Coins",
                "<mut>Lobby-Guthaben"), "coin"), null);
        int slot = 28;
        String chosen = pr.selected.get(tab.name());
        for (Cosmetic c : Cosmetic.values()) {
            if (c.type != tab) continue;
            boolean owned = pr.cosmetics.contains(c.name()) || p.hasPermission("marioparty.cosmetic." + c.model());
            boolean active = c.name().equals(chosen);
            ItemStack it = tab == Cosmetic.Type.HAT ? hatItem(c) : Items.make(c.material, null, "");
            Items.rename(it, (active ? "<ok><b>✔ " : owned ? "<txt><b>" : "<mut><b>") + c.display,
                    "<mut>" + c.description, "",
                    active ? "<ok>Ausgewählt <dim>· Klick = ablegen" : owned ? "<acc>» Klicken zum Auswählen" : "<coin>Preis: " + c.price + " Coins <dim>· Klick = kaufen");
            if (active) Items.glow(it, true);
            g.set(slot, it, pl -> click(pl, c, tab));
            slot++;
            if (slot % 9 == 8) slot += 2;
        }
        g.fill().open(p);
    }

    private void click(Player p, Cosmetic c, Cosmetic.Type tab) {
        Profile pr = plugin.profiles().get(p.getUniqueId());
        boolean owned = pr.cosmetics.contains(c.name()) || p.hasPermission("marioparty.cosmetic." + c.model());
        if (owned) {
            if (c.name().equals(pr.selected.get(c.type.name()))) pr.selected.remove(c.type.name());
            else pr.selected.put(c.type.name(), c.name());
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
            plugin.profiles().save(p.getUniqueId());
            refreshLook(p);
            openShop(p, tab);
            return;
        }
        spend(p, c.price, ok -> {
            if (!ok) {
                Msg.send(p, "<bad>Nicht genug Coins für " + c.display + ".");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            pr.cosmetics.add(c.name());
            pr.selected.put(c.type.name(), c.name());
            plugin.profiles().save(p.getUniqueId());
            Msg.send(p, "<ok>Gekauft: <txt>" + c.display + "<ok>!");
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
            refreshLook(p);
            if (p.isOnline()) openShop(p, tab);
        });
    }

    /** Hut sofort aufsetzen */
    private void refreshLook(Player p) {
        var g = plugin.games().of(p);
        if (g == null || g.player(p) == null || g.runnerOf(p) != null) return;
        p.getInventory().setHelmet(hat(p.getUniqueId()));
        plugin.pack().apply(p);
    }

    /** Für Lobby-Kisten / Season-Pass: /mp cosmetic give &lt;spieler&gt; &lt;id&gt; */
    public boolean give(UUID id, Cosmetic c) {
        return plugin.profiles().get(id).cosmetics.add(c.name());
    }

    private long balance(Player p) {
        if (plugin.lobby().coinsActive()) return plugin.lobby().getCoins(p);
        return plugin.profiles().get(p.getUniqueId()).wallet;
    }

    private void spend(Player p, long amount, java.util.function.Consumer<Boolean> done) {
        if (plugin.lobby().coinsActive()) {
            plugin.lobby().removeCoins(p.getUniqueId(), amount, "Party-Kosmetik", done);
            return;
        }
        Profile pr = plugin.profiles().get(p.getUniqueId());
        if (pr.wallet < amount) {
            done.accept(false);
            return;
        }
        pr.wallet -= amount;
        done.accept(true);
    }
}
