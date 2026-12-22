package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Versteckspiel (Mini-HideAndSeek): Hider sind unsichtbar und werden als Block angezeigt (rastet im Blockraster ein).
 * 15 s Verstecken, 60 s Suchen. Sucher: +30 pro Fund. Hider: Punkte für jede überlebte Sekunde, +40 wer bis zum Ende bleibt.
 */
public final class HideAndSeekMini extends Minigame {

    private static final int HALF = 14, HIDE = 15;
    private static final Material[] BLOCKS = {Material.BOOKSHELF, Material.HAY_BLOCK, Material.MELON, Material.PUMPKIN,
            Material.BARREL, Material.CRAFTING_TABLE, Material.OAK_LOG, Material.BRICKS};

    private final Map<UUID, BlockDisplay> disguises = new HashMap<>();
    private UUID seeker;
    private int found;

    public HideAndSeekMini(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return HIDE + 60;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        Random r = new Random(run.game().random().nextLong());
        for (int x = -HALF; x <= HALF; x++)
            for (int z = -HALF; z <= HALF; z++) {
                b.set(w, cx + x, y, cz + z, (x + z & 1) == 0 ? Material.SPRUCE_PLANKS : Material.OAK_PLANKS);
                boolean edge = Math.abs(x) == HALF || Math.abs(z) == HALF;
                if (edge) {
                    b.fill(w, cx + x, y + 1, cz + z, cx + x, y + 4, cz + z, Material.STRIPPED_SPRUCE_LOG);
                    continue;
                }
                if (Math.abs(x) <= 2 && Math.abs(z) <= 2) continue;
                if (r.nextInt(100) < 11) {
                    Material m = BLOCKS[r.nextInt(BLOCKS.length)];
                    int h = 1 + r.nextInt(r.nextInt(4) == 0 ? 3 : 1);
                    b.fill(w, cx + x, y + 1, cz + z, cx + x, y + h, cz + z, m);
                }
            }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 1.5);
    }

    @Override
    public void start() {
        List<Player> all = run.alive();
        Player s = run.solo() != null && org.bukkit.Bukkit.getPlayer(run.solo()) != null && all.contains(org.bukkit.Bukkit.getPlayer(run.solo()))
                ? org.bukkit.Bukkit.getPlayer(run.solo()) : all.get(run.game().random().nextInt(all.size()));
        seeker = s.getUniqueId();
        for (Player p : all) {
            if (p == s) {
                Msg.title(p, "<bad><b>Du suchst!", "<mut>Warte " + HIDE + " Sekunden …", 60);
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, HIDE * 20, 0, false, false, false));
                p.getInventory().setItem(0, Items.make(Material.WOODEN_SWORD, "mg", "<bad><b>Sucher-Schwert"));
                p.setGlowing(true);
            } else {
                Material m = BLOCKS[run.game().random().nextInt(BLOCKS.length)];
                Msg.title(p, "<ok><b>Versteck dich!", "<mut>Du bist ein <txt>" + Msg.pretty(m), 60);
                p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20 * 200, 0, false, false, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, HIDE * 20, 1, false, false, false));
                BlockDisplay d = run.world().spawn(blockLoc(p), BlockDisplay.class, bd -> {
                    bd.setBlock(m.createBlockData());
                    bd.setTeleportDuration(2);
                });
                disguises.put(p.getUniqueId(), d);
            }
        }
    }

    private static Location blockLoc(Player p) {
        Location l = p.getLocation();
        return new Location(l.getWorld(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    @Override
    public boolean frozen(Player p) {
        return p.getUniqueId().equals(seeker) && run.elapsedTicks() < HIDE * 20;
    }

    @Override
    public void tick(int t) {
        for (var e : disguises.entrySet()) {
            Player p = org.bukkit.Bukkit.getPlayer(e.getKey());
            if (p == null || !e.getValue().isValid()) continue;
            Location want = blockLoc(p);
            if (!want.equals(e.getValue().getLocation())) e.getValue().teleport(want);
        }
        if (t == HIDE * 20) {
            for (Player p : run.online()) {
                Msg.title(p, "<bad><b>Die Suche beginnt!", "", 30);
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
            }
        }
        if (t > HIDE * 20 && t % 20 == 0) {
            for (Player p : run.alive()) if (!p.getUniqueId().equals(seeker)) run.addScore(p, 1);
        }
        // alle 15 s verraten sich die Hider mit einem Geräusch
        if (t > HIDE * 20 && t % (15 * 20) == 0) {
            for (Player p : run.alive()) {
                if (p.getUniqueId().equals(seeker)) continue;
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PARROT_AMBIENT, 1.2f, 1.3f);
                p.getWorld().spawnParticle(Particle.NOTE, p.getLocation().add(0, 1.2, 0), 3, 0.2, 0.2, 0.2, 1);
            }
        }
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
        if (!run.running() || run.elapsedTicks() < HIDE * 20) return;
        if (!(e instanceof EntityDamageByEntityEvent ev) || !(ev.getDamager() instanceof Player d)) return;
        if (!d.getUniqueId().equals(seeker) || victim.getUniqueId().equals(seeker) || !run.isAlive(victim)) return;
        found++;
        run.addScore(d, 30);
        d.playSound(d.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.6f);
        run.eliminate(victim, "wurde gefunden");
    }

    @Override
    public void onEliminate(Player p) {
        BlockDisplay d = disguises.remove(p.getUniqueId());
        if (d != null) {
            p.getWorld().spawnParticle(Particle.POOF, d.getLocation().add(0.5, 0.5, 0.5), 20, 0.3, 0.3, 0.3, 0.05);
            d.remove();
        }
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
    }

    @Override
    public boolean finished() {
        if (seeker == null) return false;
        for (Player p : run.alive()) if (!p.getUniqueId().equals(seeker)) return false;
        return true;
    }

    @Override
    public String status(UUID id) {
        if (id.equals(seeker)) return "<bad>Sucher <dim>· <txt>" + found + " <mut>gefunden";
        return "<ok>Hider <dim>· <txt>" + run.score(id) + " <mut>Punkte";
    }

    @Override
    public void onFinish() {
        // Wer bis zum Schluss versteckt bleibt: Bonus
        for (Player p : run.alive()) if (!p.getUniqueId().equals(seeker)) run.addScore(p, 40);
    }

    @Override
    public void cleanup() {
        for (BlockDisplay d : disguises.values()) d.remove();
        disguises.clear();
        Player s = seeker == null ? null : org.bukkit.Bukkit.getPlayer(seeker);
        if (s != null) s.setGlowing(false);
    }
}
