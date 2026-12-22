package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.game.PlayerColor;
import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Gui;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Villager;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Mini-BedWars mit allem Drum und Dran: Inseln mit Eisen-/Gold-Spawner, Diamanten in der Mitte, Händler (Rechtsklick),
 * Bettschutz aus Wolle & Endstein, nur selbst gesetzte Blöcke sind abbaubar, TNT zündet sofort, Spitzhacke & Schere,
 * Rohstoffe gehen beim Tod an den Gegner, Respawn nach 3 Sekunden – ohne Bett ist man raus.
 */
public final class BedWarsMini extends Minigame {

    private static final Material[] WOOL = {Material.RED_WOOL, Material.BLUE_WOOL, Material.LIME_WOOL, Material.YELLOW_WOOL,
            Material.PURPLE_WOOL, Material.ORANGE_WOOL, Material.PINK_WOOL, Material.CYAN_WOOL};
    private static final Material[] BEDS = {Material.RED_BED, Material.BLUE_BED, Material.LIME_BED, Material.YELLOW_BED,
            Material.PURPLE_BED, Material.ORANGE_BED, Material.PINK_BED, Material.CYAN_BED};

    private final Map<UUID, Integer> slot = new HashMap<>();
    private final Map<Integer, Location> islands = new HashMap<>();
    private final Map<Integer, Location> gens = new HashMap<>();
    private final Map<Integer, List<Block>> beds = new HashMap<>();
    private final Set<Integer> bedAlive = new HashSet<>();
    private final Set<Block> placed = new HashSet<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Integer> respawning = new HashMap<>();
    private final Map<UUID, Integer> swordTier = new HashMap<>(), armorTier = new HashMap<>(), pickTier = new HashMap<>();
    private final List<Entity> entities = new ArrayList<>();
    private int count;

    public BedWarsMini(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return run.duel() ? 180 : 300;
    }

    private double radius() {
        return count <= 2 ? 16 : 20;
    }

    // ── Arena ────────────────────────────────────────────────────

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        count = Math.max(2, run.size());
        // Mittelinsel mit Diamant-Spawner
        b.disk(w, cx, y, cz, 4.5, Material.END_STONE);
        b.disk(w, cx, y - 1, cz, 3.5, Material.END_STONE);
        b.set(w, cx, y, cz, Material.DIAMOND_BLOCK);
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            int ix = cx + (int) Math.round(Math.cos(a) * radius()), iz = cz + (int) Math.round(Math.sin(a) * radius());
            Material floor = Material.valueOf(WOOL[colorIndex(i)].name().replace("_WOOL", "_CONCRETE"));
            b.fill(w, ix - 3, y, iz - 3, ix + 3, y, iz + 3, floor);
            b.fill(w, ix - 2, y - 1, iz - 2, ix + 2, y - 1, iz + 2, Material.END_STONE);
            BlockFace face = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? (Math.cos(a) > 0 ? BlockFace.EAST : BlockFace.WEST)
                    : (Math.sin(a) > 0 ? BlockFace.SOUTH : BlockFace.NORTH);
            // Bett am äußeren Rand, Kopf nach außen
            int fx = ix + face.getModX(), fz = iz + face.getModZ();
            int hx = fx + face.getModX(), hz = fz + face.getModZ();
            Material bedType = BEDS[colorIndex(i)];
            Bed foot = (Bed) bedType.createBlockData();
            foot.setFacing(face);
            foot.setPart(Bed.Part.FOOT);
            Bed head = (Bed) bedType.createBlockData();
            head.setFacing(face);
            head.setPart(Bed.Part.HEAD);
            b.set(w, fx, y + 1, fz, foot);
            b.set(w, hx, y + 1, hz, head);
            // Bettschutz: Wolle direkt drum herum, Endstein außen (alles abbaubar)
            List<int[]> defense = new ArrayList<>();
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int dy = 1; dy <= 2; dy++) {
                        int bx = (fx + hx) / 2 + dx, bz = (fz + hz) / 2 + dz;
                        boolean bedCell = (bx == fx && bz == fz || bx == hx && bz == hz) && dy == 1;
                        if (bedCell) continue;
                        int dist = Math.max(Math.abs(bx - fx) + Math.abs(bz - fz), 0);
                        int distH = Math.abs(bx - hx) + Math.abs(bz - hz);
                        int d = Math.min(dist, distH);
                        if (d == 1 && dy == 1 || d == 0 && dy == 2) defense.add(new int[]{bx, y + dy, bz, 0});
                        else if (d == 2 && dy == 1 || d == 1 && dy == 2) defense.add(new int[]{bx, y + dy, bz, 1});
                    }
            for (int[] c : defense) b.set(w, c[0], c[1], c[2], c[3] == 0 ? WOOL[colorIndex(i)] : Material.END_STONE);
            int idx = i;
            b.then(() -> {
                beds.put(idx, List.of(w.getBlockAt(fx, y + 1, fz), w.getBlockAt(hx, y + 1, hz)));
                bedAlive.add(idx);
                for (int[] c : defense) placed.add(w.getBlockAt(c[0], c[1], c[2]));
            });
            // Spawn auf der Innenseite, Spawner daneben
            Location spawn = new Location(w, ix + 0.5 - face.getModX() * 2.0, y + 1, iz + 0.5 - face.getModZ() * 2.0);
            spawn.setDirection(new Vector(cx - ix, 0, cz - iz));
            islands.put(i, spawn);
            int gx = ix - face.getModZ() * 2, gz = iz + face.getModX() * 2;
            b.set(w, gx, y, gz, Material.IRON_BLOCK);
            gens.put(i, new Location(w, gx + 0.5, y + 1.2, gz + 0.5));
        }
    }

    private int colorIndex(int i) {
        if (i < run.size()) {
            Player p = playerAt(i);
            GamePlayer gp = p == null ? null : run.game().player(p);
            if (gp != null && gp.color != null) return gp.color.ordinal() % WOOL.length;
        }
        return i % WOOL.length;
    }

    private Player playerAt(int i) {
        for (Player p : run.online()) if (run.indexOf(p) == i) return p;
        return null;
    }

    @Override
    public Location spawn(int index, int count) {
        Location l = islands.get(index);
        return l != null ? l.clone() : run.ring(index, count, radius());
    }

    @Override
    public void prepare(Player p) {
        int i = run.indexOf(p);
        slot.put(p.getUniqueId(), i);
        kit(p, i, true);
    }

    @Override
    public void start() {
        for (Map.Entry<Integer, Location> e : islands.entrySet()) {
            Location l = e.getValue().clone().add(e.getValue().getDirection().clone().multiply(-1.5)).add(rightOf(e.getValue()).multiply(2));
            Villager v = run.world().spawn(l, Villager.class, vv -> {
                vv.setAI(false);
                vv.setInvulnerable(true);
                vv.setSilent(true);
                vv.setPersistent(false);
                vv.customName(Msg.mm("<ok><b>Händler"));
                vv.setCustomNameVisible(true);
                vv.addScoreboardTag("marioparty");
            });
            entities.add(v);
        }
        for (Player p : run.online())
            Msg.send(p, "<acc>Tipp: <mut>Rechtsklick auf den <ok>Händler<mut> – Eisen & Gold kommen vom Spawner auf deiner Insel, Diamanten in der Mitte.");
    }

    private static Vector rightOf(Location l) {
        Vector d = l.getDirection().setY(0).normalize();
        return new Vector(-d.getZ(), 0, d.getX());
    }

    private void kit(Player p, int i, boolean fresh) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        UUID id = p.getUniqueId();
        if (fresh) {
            swordTier.put(id, 0);
            armorTier.put(id, 0);
            pickTier.put(id, 0);
        }
        Material sword = switch (swordTier.getOrDefault(id, 0)) {
            case 2 -> Material.DIAMOND_SWORD;
            case 1 -> Material.IRON_SWORD;
            default -> Material.STONE_SWORD;
        };
        inv.setItem(0, unbreakable(new ItemStack(sword)));
        int pick = pickTier.getOrDefault(id, 0);
        if (pick > 0) {
            ItemStack it = unbreakable(new ItemStack(pick >= 2 ? Material.IRON_PICKAXE : Material.STONE_PICKAXE));
            it.editMeta(m -> m.addEnchant(Enchantment.EFFICIENCY, 2, true));
            inv.setItem(1, it);
        }
        inv.setItem(2, unbreakable(new ItemStack(Material.SHEARS)));
        inv.setItem(3, new ItemStack(WOOL[colorIndex(i)], 16));
        int armor = armorTier.getOrDefault(id, 0);
        inv.setHelmet(unbreakable(new ItemStack(Material.LEATHER_HELMET)));
        inv.setChestplate(unbreakable(new ItemStack(Material.LEATHER_CHESTPLATE)));
        inv.setLeggings(unbreakable(new ItemStack(armor >= 2 ? Material.IRON_LEGGINGS : armor == 1 ? Material.CHAINMAIL_LEGGINGS : Material.LEATHER_LEGGINGS)));
        inv.setBoots(unbreakable(new ItemStack(armor >= 2 ? Material.IRON_BOOTS : armor == 1 ? Material.CHAINMAIL_BOOTS : Material.LEATHER_BOOTS)));
        p.setGameMode(GameMode.SURVIVAL);
        var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
    }

    private static ItemStack unbreakable(ItemStack it) {
        it.editMeta(m -> m.setUnbreakable(true));
        return it;
    }

    // ── Spawner & Respawn ────────────────────────────────────────

    @Override
    public void tick(int t) {
        for (Map.Entry<Integer, Location> e : gens.entrySet()) {
            Location g = e.getValue();
            if (t % 30 == 0) drop(g, Material.IRON_INGOT, 48);
            if (t % 140 == 0) drop(g, Material.GOLD_INGOT, 16);
        }
        if (t % 300 == 0) drop(run.center().add(0, 1.2, 0), Material.DIAMOND, 8);
        if (t % 20 == 0) {
            for (Map.Entry<UUID, Integer> e : new ArrayList<>(respawning.entrySet())) {
                Player p = Bukkit.getPlayer(e.getKey());
                if (p == null) {
                    respawning.remove(e.getKey());
                    continue;
                }
                int left = e.getValue() - 1;
                if (left > 0) {
                    respawning.put(e.getKey(), left);
                    Msg.title(p, "<bad>Gestorben", "<mut>Respawn in <txt>" + left, 22);
                    continue;
                }
                respawning.remove(e.getKey());
                int i = slot.getOrDefault(e.getKey(), 0);
                p.teleport(spawn(i, count));
                kit(p, i, false);
                p.setFallDistance(0);
                Msg.title(p, "<ok>Zurück!", "", 15);
            }
        }
    }

    private void drop(Location at, Material m, int cap) {
        int have = 0;
        for (Entity e : at.getWorld().getNearbyEntities(at, 1.5, 1.5, 1.5))
            if (e instanceof Item it && it.getItemStack().getType() == m) have += it.getItemStack().getAmount();
        if (have >= cap) return;
        Item it = at.getWorld().dropItem(at, new ItemStack(m));
        it.setVelocity(new Vector());
        entities.add(it);
    }

    // ── Händler ──────────────────────────────────────────────────

    private record Offer(String name, ItemStack item, Material currency, int price, String kind) {
    }

    private List<Offer> offers(Player p) {
        int i = slot.getOrDefault(p.getUniqueId(), 0);
        List<Offer> o = new ArrayList<>();
        o.add(new Offer("16 Wolle", new ItemStack(WOOL[colorIndex(i)], 16), Material.IRON_INGOT, 4, ""));
        o.add(new Offer("12 Endstein", new ItemStack(Material.END_STONE, 12), Material.IRON_INGOT, 24, ""));
        o.add(new Offer("4 Holz", new ItemStack(Material.OAK_PLANKS, 4), Material.GOLD_INGOT, 2, ""));
        o.add(new Offer("Eisenschwert", null, Material.GOLD_INGOT, 6, "sword1"));
        o.add(new Offer("Diamantschwert", null, Material.DIAMOND, 4, "sword2"));
        o.add(new Offer("Kettenrüstung", null, Material.IRON_INGOT, 30, "armor1"));
        o.add(new Offer("Eisenrüstung", null, Material.GOLD_INGOT, 10, "armor2"));
        o.add(new Offer("Spitzhacke", null, Material.IRON_INGOT, 12, "pick"));
        o.add(new Offer("Goldener Apfel", new ItemStack(Material.GOLDEN_APPLE), Material.GOLD_INGOT, 3, ""));
        o.add(new Offer("TNT", new ItemStack(Material.TNT), Material.GOLD_INGOT, 4, ""));
        o.add(new Offer("Bogen", unbreakable(new ItemStack(Material.BOW)), Material.GOLD_INGOT, 10, ""));
        o.add(new Offer("8 Pfeile", new ItemStack(Material.ARROW, 8), Material.GOLD_INGOT, 2, ""));
        o.add(new Offer("Enderperle", new ItemStack(Material.ENDER_PEARL), Material.DIAMOND, 3, ""));
        o.add(new Offer("Schneebälle ×8", new ItemStack(Material.SNOWBALL, 8), Material.IRON_INGOT, 8, ""));
        return o;
    }

    private static String currencyName(Material m) {
        return m == Material.IRON_INGOT ? "<white>Eisen" : m == Material.GOLD_INGOT ? "<#FDE047>Gold" : "<aqua>Diamanten";
    }

    @Override
    public void onInteractEntity(Player p, Entity e) {
        if (!(e instanceof Villager) || !entities.contains(e) || !run.isAlive(p)) return;
        openShop(p);
    }

    private void openShop(Player p) {
        Gui g = new Gui(p, Gui.Texture.SHOP, "<ok>BedWars-Händler");
        List<Offer> list = offers(p);
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
        for (int i = 0; i < list.size() && i < slots.length; i++) {
            Offer o = list.get(i);
            ItemStack icon = o.item != null ? o.item.clone() : new ItemStack(switch (o.kind) {
                case "sword1" -> Material.IRON_SWORD;
                case "sword2" -> Material.DIAMOND_SWORD;
                case "armor1" -> Material.CHAINMAIL_CHESTPLATE;
                case "armor2" -> Material.IRON_CHESTPLATE;
                default -> Material.STONE_PICKAXE;
            });
            int have = count(p, o.currency);
            ItemStack shown = Items.make(icon.getType(), null, "<acc><b>" + o.name,
                    "<mut>Preis: <txt>" + o.price + " " + currencyName(o.currency), have >= o.price ? "<ok>» Klicken zum Kaufen" : "<bad>Zu wenig " + currencyName(o.currency));
            shown.setAmount(Math.max(1, icon.getAmount()));
            g.set(slots[i], shown, pl -> {
                buy(pl, o);
                openShop(pl);
            });
        }
        g.fill().open(p);
    }

    private static int count(Player p, Material m) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == m) n += it.getAmount();
        return n;
    }

    private void buy(Player p, Offer o) {
        UUID id = p.getUniqueId();
        if (count(p, o.currency) < o.price) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        switch (o.kind) {
            case "sword1", "sword2" -> {
                int tier = o.kind.equals("sword1") ? 1 : 2;
                if (swordTier.getOrDefault(id, 0) >= tier) {
                    Msg.bar(p, "<mut>Hast du schon.");
                    return;
                }
                swordTier.put(id, tier);
                p.getInventory().setItem(0, unbreakable(new ItemStack(tier == 2 ? Material.DIAMOND_SWORD : Material.IRON_SWORD)));
            }
            case "armor1", "armor2" -> {
                int tier = o.kind.equals("armor1") ? 1 : 2;
                if (armorTier.getOrDefault(id, 0) >= tier) {
                    Msg.bar(p, "<mut>Hast du schon.");
                    return;
                }
                armorTier.put(id, tier);
                p.getInventory().setLeggings(unbreakable(new ItemStack(tier == 2 ? Material.IRON_LEGGINGS : Material.CHAINMAIL_LEGGINGS)));
                p.getInventory().setBoots(unbreakable(new ItemStack(tier == 2 ? Material.IRON_BOOTS : Material.CHAINMAIL_BOOTS)));
            }
            case "pick" -> {
                int tier = pickTier.getOrDefault(id, 0);
                if (tier >= 2) {
                    Msg.bar(p, "<mut>Beste Spitzhacke schon gekauft.");
                    return;
                }
                pickTier.put(id, tier + 1);
                ItemStack it = unbreakable(new ItemStack(tier + 1 >= 2 ? Material.IRON_PICKAXE : Material.STONE_PICKAXE));
                it.editMeta(m -> m.addEnchant(Enchantment.EFFICIENCY, 2, true));
                p.getInventory().setItem(1, it);
            }
            default -> p.getInventory().addItem(o.item.clone());
        }
        p.getInventory().removeItem(new ItemStack(o.currency, o.price));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
    }

    // ── Bauen & Abbauen ──────────────────────────────────────────

    private boolean inArena(Block b) {
        int dx = b.getX() - run.cx(), dz = b.getZ() - run.cz(), dy = b.getY() - run.floorY();
        return dx * dx + dz * dz <= 30 * 30 && dy >= -6 && dy <= 14;
    }

    private boolean nearSpawnOrGen(Block b) {
        Location c = b.getLocation().add(0.5, 0, 0.5);
        for (Location l : islands.values()) if (l.getWorld() == c.getWorld() && l.distanceSquared(c) < 1.6 * 1.6) return true;
        for (Location l : gens.values()) if (l.getWorld() == c.getWorld() && l.distanceSquared(c) < 1.2 * 1.2) return true;
        return false;
    }

    @Override
    public boolean onPlace(Player p, Block b) {
        if (!run.running() || !inArena(b) || nearSpawnOrGen(b)) return false;
        if (b.getType() == Material.TNT) {
            // TNT zündet sofort
            Bukkit.getScheduler().runTask(run.plugin(), () -> {
                b.setType(Material.AIR, false);
                TNTPrimed tnt = b.getWorld().spawn(b.getLocation().add(0.5, 0, 0.5), TNTPrimed.class, x -> x.setFuseTicks(50));
                tnt.setSource(p);
                entities.add(tnt);
            });
            return true;
        }
        if (Tag.WOOL.isTagged(b.getType()) || b.getType() == Material.END_STONE || b.getType() == Material.OAK_PLANKS) {
            placed.add(b);
            return true;
        }
        return false;
    }

    @Override
    public boolean onBreak(Player p, Block b) {
        if (!run.running()) return false;
        if (Tag.BEDS.isTagged(b.getType())) {
            breakBed(p, b);
            return false;
        }
        if (!placed.contains(b)) {
            Msg.bar(p, "<bad>Nur gesetzte Blöcke lassen sich abbauen.");
            return false;
        }
        placed.remove(b);
        b.setType(Material.AIR, false);
        return false; // selbst entfernt (zuverlässig, auch mit Bauschutz anderer Plugins)
    }

    private void breakBed(Player p, Block b) {
        int mine = slot.getOrDefault(p.getUniqueId(), -1);
        for (Map.Entry<Integer, List<Block>> e : beds.entrySet()) {
            if (!e.getValue().contains(b)) continue;
            Player owner = playerAt(e.getKey());
            if (e.getKey() == mine || owner != null && run.sameTeam(owner, p)) {
                Msg.bar(p, "<bad>Das ist dein eigenes Bett!");
                return;
            }
            if (!bedAlive.remove(e.getKey())) return;
            for (Block bb : e.getValue()) bb.setType(Material.AIR, false);
            for (Player o : run.online()) {
                Msg.send(o, "<bad><b>Bett zerstört!</b> " + (owner == null ? "" : run.name(owner) + " <mut>kann nicht mehr respawnen") + " <dim>– von " + run.name(p));
                o.playSound(o.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.4f, 1.4f);
            }
            if (owner != null) Msg.title(owner, "<bad><b>Bett zerstört!", "<mut>Kein Respawn mehr", 40);
            run.addScore(p, 0);
            return;
        }
    }

    @Override
    public void onExplode(EntityExplodeEvent e) {
        // TNT zerstört nur gesetzte Wolle/Holz – Endstein und Glas halten
        e.blockList().removeIf(b -> !placed.contains(b) || b.getType() == Material.END_STONE);
        for (Block b : e.blockList()) placed.remove(b);
        e.setYield(0);
    }

    // ── Kampf ────────────────────────────────────────────────────

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (!run.running() || respawning.containsKey(victim.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        Player killer = null;
        if (e instanceof EntityDamageByEntityEvent ev) {
            Entity d = ev.getDamager();
            if (d instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player s) d = s;
            if (d instanceof TNTPrimed t && t.getSource() instanceof Player s) d = s;
            if (d instanceof Player dp) {
                if (dp != victim && run.sameTeam(dp, victim)) {
                    e.setCancelled(true);
                    return;
                }
                killer = dp == victim ? null : dp;
            }
        }
        if (victim.getHealth() - e.getFinalDamage() > 0) return;
        e.setCancelled(true);
        death(victim, killer);
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent e) {
    }

    @Override
    public void onFall(Player p) {
        if (respawning.containsKey(p.getUniqueId())) {
            p.teleport(run.center().add(0, 15, 0));
            return;
        }
        Player last = null;
        if (p.getLastDamageCause() instanceof EntityDamageByEntityEvent ev && ev.getDamager() instanceof Player k && k != p) last = k;
        death(p, last);
    }

    private void death(Player p, Player killer) {
        int i = slot.getOrDefault(p.getUniqueId(), 0);
        // Rohstoffe gehen an den Gegner
        if (killer != null) {
            int iron = count(p, Material.IRON_INGOT), gold = count(p, Material.GOLD_INGOT), dia = count(p, Material.DIAMOND);
            if (iron > 0) killer.getInventory().addItem(new ItemStack(Material.IRON_INGOT, iron));
            if (gold > 0) killer.getInventory().addItem(new ItemStack(Material.GOLD_INGOT, gold));
            if (dia > 0) killer.getInventory().addItem(new ItemStack(Material.DIAMOND, dia));
            kills.merge(killer.getUniqueId(), 1, Integer::sum);
            killer.playSound(killer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
            for (Player o : run.online()) Msg.send(o, run.name(p) + " <mut>wurde von " + run.name(killer) + " <mut>besiegt.");
        }
        if (bedAlive.contains(i)) {
            p.getInventory().clear();
            p.setGameMode(GameMode.SPECTATOR);
            Location at = run.center().add(0, 15, 0);
            at.setPitch(80);
            p.teleport(at);
            respawning.put(p.getUniqueId(), 4);
        } else {
            run.eliminate(p, killer == null ? "ist ins Leere gefallen" : "wurde endgültig besiegt");
        }
    }

    @Override
    public boolean frozen(Player p) {
        return false;
    }

    @Override
    public String status(UUID id) {
        int i = slot.getOrDefault(id, -1);
        return (bedAlive.contains(i) ? "<ok>Bett ✔" : "<bad>Bett ✘") + " <dim>· <mut>Kills <txt>" + kills.getOrDefault(id, 0)
                + " <dim>· <mut>Betten übrig <txt>" + bedAlive.size();
    }

    @Override
    public void onFinish() {
        // Gleichstand der Überlebenden: mehr Kills = besser
        for (Player p : run.alive()) run.addScore(p, kills.getOrDefault(p.getUniqueId(), 0));
    }

    @Override
    public void cleanup() {
        for (Player p : run.online()) p.setGameMode(GameMode.ADVENTURE);
        for (Entity e : entities) if (e.isValid()) e.remove();
        entities.clear();
        for (Block b : placed) b.setType(Material.AIR, false);
        placed.clear();
        new ArrayList<>(beds.values()).forEach(l -> l.forEach(b -> b.setType(Material.AIR, false)));
    }
}
