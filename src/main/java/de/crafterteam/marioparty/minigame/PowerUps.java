package de.crafterteam.marioparty.minigame;

import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Power-ups für Minigames: schweben über der Arena, einsammeln durch Drüberlaufen.
 * Jedes Minigame wählt, welche es gibt.
 */
public final class PowerUps {

    public enum Type {
        SPEED("<#22D3EE>Turbo", Material.SUGAR, "5 Sekunden schneller"),
        JUMP("<#4ADE80>Sprungfeder", Material.RABBIT_FOOT, "5 Sekunden höher springen"),
        SUPER_STICK("<#F97316>Mega-Stock", Material.BLAZE_ROD, "3 Schläge mit Rückstoß V"),
        HEAVY("<#9CA3AF>Schwergewicht", Material.ANVIL, "8 Sekunden kaum Rückstoß"),
        SNOWBALLS("<white>Schneeball-Pack", Material.SNOWBALL, "16 Schneebälle"),
        FEATHER("<#FDE047>Feder", Material.FEATHER, "5 Sekunden Sanftfallen"),
        BLINDNESS("<#7C3AED>Dunkelheit", Material.INK_SAC, "Alle anderen sehen 3 Sekunden nichts");

        public final String display, info;
        public final Material icon;

        Type(String display, Material icon, String info) {
            this.display = display;
            this.icon = icon;
            this.info = info;
        }
    }

    private final MinigameRunner run;
    private final List<Type> types;
    private final List<ItemDisplay> active = new ArrayList<>();
    private final int everyTicks;
    private final double radius;

    public PowerUps(MinigameRunner run, double radius, int everySeconds, Type... types) {
        this.run = run;
        this.radius = radius;
        this.everyTicks = everySeconds * 20;
        this.types = List.of(types);
    }

    /** Aus Minigame.tick() aufrufen */
    public void tick(int t, int y) {
        if (t > 60 && t % everyTicks == 0 && active.size() < 3) spawn(y);
        if (t % 2 != 0) return;
        for (ItemDisplay d : new ArrayList<>(active)) {
            if (!d.isValid()) {
                active.remove(d);
                continue;
            }
            Location l = d.getLocation();
            if (t % 10 == 0) l.getWorld().spawnParticle(Particle.END_ROD, l, 2, 0.2, 0.2, 0.2, 0.01);
            for (Player p : run.alive()) {
                if (p.getWorld() != l.getWorld() || p.getLocation().add(0, 0.8, 0).distanceSquared(l) > 1.6 * 1.6) continue;
                Type type = Type.valueOf(d.getScoreboardTags().stream().filter(s -> s.startsWith("pu_")).findFirst().orElse("pu_SPEED").substring(3));
                apply(p, type);
                d.remove();
                active.remove(d);
                break;
            }
        }
    }

    private void spawn(int y) {
        Type type = types.get(run.game().random().nextInt(types.size()));
        double a = run.game().random().nextDouble() * Math.PI * 2, r = run.game().random().nextDouble() * radius;
        Location at = new Location(run.world(), run.cx() + 0.5 + Math.cos(a) * r, y + 1.6, run.cz() + 0.5 + Math.sin(a) * r);
        if (at.clone().add(0, -1.6, 0).getBlock().getType().isAir()) return;
        ItemDisplay d = run.world().spawn(at, ItemDisplay.class, x -> {
            x.setItemStack(new ItemStack(type.icon));
            x.setBillboard(Display.Billboard.CENTER);
            x.setGlowing(true);
            x.setGlowColorOverride(Color.YELLOW);
            x.setPersistent(false);
            x.addScoreboardTag("marioparty");
            x.addScoreboardTag("pu_" + type.name());
            x.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.9f), new AxisAngle4f()));
        });
        active.add(d);
        for (Player p : run.online()) p.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
    }

    private void apply(Player p, Type t) {
        switch (t) {
            case SPEED -> p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 1, false, false, true));
            case JUMP -> p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 100, 2, false, false, true));
            case FEATHER -> p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 100, 0, false, false, true));
            case SUPER_STICK -> {
                ItemStack s = Items.make(Material.BLAZE_ROD, "mg", "<#F97316><b>Mega-Stock <dim>(3 Schläge)");
                s.editMeta(m -> m.addEnchant(Enchantment.KNOCKBACK, 5, true));
                s.setAmount(3);
                p.getInventory().setItem(1, s);
                p.getInventory().setHeldItemSlot(1);
            }
            case HEAVY -> {
                var attr = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
                if (attr != null) {
                    var key = new org.bukkit.NamespacedKey(run.plugin(), "heavy");
                    attr.removeModifier(key);
                    attr.addModifier(new AttributeModifier(key, 0.8, AttributeModifier.Operation.ADD_NUMBER));
                    org.bukkit.Bukkit.getScheduler().runTaskLater(run.plugin(), () -> attr.removeModifier(key), 160L);
                }
            }
            case SNOWBALLS -> p.getInventory().addItem(new ItemStack(Material.SNOWBALL, 16));
            case BLINDNESS -> {
                for (Player o : run.alive())
                    if (o != p) o.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0, false, false, false));
            }
        }
        Msg.title(p, "", t.display + " <dim>– <mut>" + t.info, 30);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.4f);
    }

    /** Mega-Stock nach einem Schlag verbrauchen (aus onDamage aufrufen) */
    public static void useStick(Player attacker) {
        ItemStack it = attacker.getInventory().getItemInMainHand();
        if (it.getType() != Material.BLAZE_ROD) return;
        it.setAmount(it.getAmount() - 1);
    }

    public void cleanup() {
        for (ItemDisplay d : active) if (d.isValid()) d.remove();
        active.clear();
        for (Player p : run.online()) {
            var attr = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
            if (attr != null) attr.removeModifier(new org.bukkit.NamespacedKey(run.plugin(), "heavy"));
        }
    }
}
