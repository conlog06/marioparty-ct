package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.game.PlayerColor;
import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Mini-BedWars: Jeder Spieler hat eine Insel mit Bett. Wolle bauen, Betten der anderen abbauen.
 * Tod mit Bett = Respawn, ohne Bett = raus.
 */
public final class BedWarsMini extends Minigame {

    private static final Material[] WOOL = {Material.RED_WOOL, Material.BLUE_WOOL, Material.LIME_WOOL, Material.YELLOW_WOOL,
            Material.PURPLE_WOOL, Material.ORANGE_WOOL, Material.PINK_WOOL, Material.CYAN_WOOL};
    private static final Material[] BEDS = {Material.RED_BED, Material.BLUE_BED, Material.LIME_BED, Material.YELLOW_BED,
            Material.PURPLE_BED, Material.ORANGE_BED, Material.PINK_BED, Material.CYAN_BED};

    private final Map<UUID, Integer> slot = new HashMap<>();
    private final Map<Integer, Location> islands = new HashMap<>();
    private final Map<Integer, List<Block>> beds = new HashMap<>();
    private final Set<Integer> bedAlive = new HashSet<>();
    private int count;

    public BedWarsMini(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 180;
    }

    private double radius() {
        return count <= 2 ? 12 : 16;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        count = Math.max(2, run.size());
        // Mittelinsel
        b.disk(w, cx, y, cz, 3.5, Material.END_STONE);
        b.set(w, cx, y + 1, cz, Material.BEACON);
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            int ix = cx + (int) Math.round(Math.cos(a) * radius()), iz = cz + (int) Math.round(Math.sin(a) * radius());
            Material floor = Material.valueOf(color(i).wool.name().replace("_WOOL", "_CONCRETE"));
            b.fill(w, ix - 2, y, iz - 2, ix + 2, y, iz + 2, floor);
            b.fill(w, ix - 2, y - 1, iz - 2, ix + 2, y - 1, iz + 2, Material.END_STONE);
            // Bett auf der Außenseite, Kopf zeigt nach außen
            BlockFace face = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? (Math.cos(a) > 0 ? BlockFace.EAST : BlockFace.WEST)
                    : (Math.sin(a) > 0 ? BlockFace.SOUTH : BlockFace.NORTH);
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
            int idx = i;
            b.then(() -> {
                beds.put(idx, List.of(w.getBlockAt(fx, y + 1, fz), w.getBlockAt(hx, y + 1, hz)));
                bedAlive.add(idx);
            });
            Location spawn = new Location(w, ix + 0.5 - face.getModX() * 1.0, y + 1, iz + 0.5 - face.getModZ() * 1.0);
            spawn.setDirection(new org.bukkit.util.Vector(cx - ix, 0, cz - iz));
            islands.put(i, spawn);
        }
    }

    /** Inselfarbe = Figurfarbe des Spielers, wenn möglich */
    private PlayerColor color(int i) {
        return PlayerColor.values()[colorIndex(i)];
    }

    private int colorIndex(int i) {
        if (i < run.size()) {
            Player p = playerAt(i);
            GamePlayer gp = p == null ? null : run.game().player(p);
            if (gp != null && gp.color != null) return gp.color.ordinal();
        }
        return i % WOOL.length;
    }

    private Player playerAt(int i) {
        List<Player> l = run.online();
        for (Player p : l) if (run.indexOf(p) == i) return p;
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
        kit(p, i);
    }

    private void kit(Player p, int i) {
        p.getInventory().clear();
        ItemStack sword = Items.make(Material.STONE_SWORD, "mg", "<txt><b>Schwert");
        sword.editMeta(m -> m.setUnbreakable(true));
        ItemStack shears = Items.make(Material.SHEARS, "mg", "<txt><b>Schere");
        shears.editMeta(m -> m.setUnbreakable(true));
        p.getInventory().setItem(0, sword);
        p.getInventory().setItem(1, shears);
        p.getInventory().setItem(2, new ItemStack(WOOL[colorIndex(i)], 64));
        p.getInventory().setItem(3, new ItemStack(WOOL[colorIndex(i)], 64));
        p.getInventory().setItem(4, new ItemStack(Material.SNOWBALL, 8));
        p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        p.setHealth(20);
    }

    private boolean inArena(Block b) {
        int dx = b.getX() - run.cx(), dz = b.getZ() - run.cz(), dy = b.getY() - run.floorY();
        return dx * dx + dz * dz <= 26 * 26 && dy >= -6 && dy <= 12;
    }

    @Override
    public boolean onPlace(Player p, Block b) {
        return run.running() && Tag.WOOL.isTagged(b.getType()) && inArena(b);
    }

    @Override
    public boolean onBreak(Player p, Block b) {
        if (!run.running()) return false;
        if (Tag.WOOL.isTagged(b.getType())) return true;
        if (!Tag.BEDS.isTagged(b.getType())) return false;
        int mine = slot.getOrDefault(p.getUniqueId(), -1);
        for (Map.Entry<Integer, List<Block>> e : beds.entrySet()) {
            if (!e.getValue().contains(b)) continue;
            if (e.getKey() == mine) {
                Msg.bar(p, "<bad>Das ist dein eigenes Bett!");
                return false;
            }
            if (!bedAlive.remove(e.getKey())) return false;
            for (Block bb : e.getValue()) bb.setType(Material.AIR, false);
            Player owner = playerAt(e.getKey());
            for (Player o : run.online()) {
                Msg.send(o, "<bad>Bett zerstört! " + (owner == null ? "" : run.name(owner) + " <mut>kann nicht mehr respawnen."));
                o.playSound(o.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.4f, 1.4f);
            }
            if (owner != null) Msg.title(owner, "<bad><b>Bett zerstört!", "<mut>Kein Respawn mehr", 40);
            run.addScore(p, 0);
            return false;
        }
        return false;
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (!run.running()) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent ev && ev.getDamager() instanceof Player d && run.sameTeam(d, victim)) {
            e.setCancelled(true);
            return;
        }
        if (victim.getHealth() - e.getFinalDamage() > 0) return;
        e.setCancelled(true);
        death(victim, e instanceof EntityDamageByEntityEvent ev && ev.getDamager() instanceof Player k ? k : null);
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent e) {
        // Schneebälle schubsen nur (Rückstoß kommt vom Treffer)
    }

    @Override
    public void onFall(Player p) {
        death(p, null);
    }

    private void death(Player p, Player killer) {
        int i = slot.getOrDefault(p.getUniqueId(), 0);
        if (killer != null) for (Player o : run.online()) Msg.send(o, run.name(p) + " <mut>wurde von " + run.name(killer) + " <mut>besiegt.");
        if (bedAlive.contains(i)) {
            p.teleport(spawn(i, count));
            p.setHealth(20);
            p.setFallDistance(0);
            Msg.title(p, "<bad>Gestorben", "<mut>Dein Bett steht noch – weiter!", 30);
            kit(p, i);
        } else {
            run.eliminate(p, killer == null ? "ist ins Leere gefallen" : "wurde endgültig besiegt");
        }
    }

    @Override
    public String status(UUID id) {
        int i = slot.getOrDefault(id, -1);
        int alive = bedAlive.size();
        return (bedAlive.contains(i) ? "<ok>Dein Bett steht ✔" : "<bad>Kein Bett ✘") + " <dim>· <mut>Betten übrig <txt>" + alive;
    }

    @Override
    public void cleanup() {
        for (Player p : run.online()) p.setGameMode(org.bukkit.GameMode.ADVENTURE);
        new ArrayList<>(beds.values()).forEach(l -> l.forEach(b -> b.setType(Material.AIR, false)));
    }
}
