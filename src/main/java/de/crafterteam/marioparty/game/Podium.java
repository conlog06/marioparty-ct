package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Siegerehrung: Podest über dem Startfeld (nur Barrieren + Block-Displays – die Map bleibt unverändert),
 * Top 3 auf den Treppchen, Konfetti, danach der Rückblick mit Auszeichnungen.
 */
final class Podium {

    private static final Material[] PILLAR = {Material.GOLD_BLOCK, Material.IRON_BLOCK, Material.COPPER_BLOCK};
    private static final int[] HEIGHT = {3, 2, 1};
    private static final int[] OFFSET = {0, -3, 3};

    private final MarioParty plugin;
    private final Game game;
    private final List<Block> barriers = new ArrayList<>();
    private final List<Entity> entities = new ArrayList<>();
    private Location base;

    Podium(MarioParty plugin, Game game) {
        this.plugin = plugin;
        this.game = game;
    }

    void show(List<GamePlayer> rank) {
        if (rank.isEmpty() || game.board() == null) return;
        Location start = game.board().field(game.board().start()).stand();
        base = start.clone().add(0, plugin.getConfig().getInt("podium.height", 24), 0);
        base.setX(base.getBlockX() + 0.5);
        base.setZ(base.getBlockZ() + 0.5);
        base.setYaw(0);
        base.setPitch(0);
        // Boden (9×7) und drei Säulen
        for (int x = -4; x <= 4; x++)
            for (int z = -2; z <= 4; z++) barrier(base.clone().add(x, -1, z));
        display(base.clone().add(-4.5, -1, -2.5), Material.SMOOTH_QUARTZ, new Vector3f(9, 1, 7));
        for (int i = 0; i < 3; i++) {
            for (int h = 0; h < HEIGHT[i]; h++) barrier(base.clone().add(OFFSET[i], h, 0));
            display(base.clone().add(OFFSET[i] - 0.5, 0, -0.5), PILLAR[i], new Vector3f(1, HEIGHT[i], 1));
            label(base.clone().add(OFFSET[i], HEIGHT[i] + 2.6, 0), "<b>" + (i == 0 ? "<#FDE047>1." : i == 1 ? "<#E5E7EB>2." : "<#F59E0B>3."));
        }
        // Spieler auf ihre Plätze
        List<GamePlayer> rest = new ArrayList<>();
        for (int i = 0; i < rank.size(); i++) {
            GamePlayer g = rank.get(i);
            if (i < 3) {
                Location at = base.clone().add(OFFSET[i], HEIGHT[i], 0);
                at.setYaw(180);
                g.teleport(at);
            } else rest.add(g);
        }
        for (int i = 0; i < rest.size(); i++) {
            Location at = base.clone().add(-3 + i * 1.5, 0, 2.5);
            at.setYaw(180);
            rest.get(i).teleport(at);
        }
        Location cam = base.clone().add(0, 2, 8);
        cam.setYaw(180);
        cam.setPitch(10);
        for (Player p : game.audience()) {
            if (game.player(p) == null || p.getGameMode() == GameMode.SPECTATOR) p.teleport(cam);
            p.setFallDistance(0);
        }
        GamePlayer winner = rank.get(0);
        for (Player p : game.audience()) {
            Msg.title(p, winner.tagName() + " <acc><b>gewinnt!", game.race() ? "<mut>Als Erster im Ziel!" : "<star>★ " + winner.stars + " <dim>· <coin>● " + winner.coins, 100);
            plugin.pack().playTo(p, p.getLocation(), "game.win", Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        // Konfetti & Feuerwerk
        for (int i = 0; i < 10; i++) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location top = base.clone().add(0, HEIGHT[0] + 1, 0);
                top.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, top, 40, 2.5, 1.5, 1.5, 0.3);
                if (n % 3 == 0) firework(base.clone().add(game.random().nextInt(9) - 4, 1, -3));
                Location w = winner.location();
                if (w != null && n % 2 == 0) plugin.cosmetics().celebrate(winner, w);
            }, i * 12L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> recap(rank), 100L);
    }

    /** Rückblick mit Auszeichnungen */
    private void recap(List<GamePlayer> rank) {
        if (rank.isEmpty()) return;
        StringBuilder sb = new StringBuilder("<acc><b>Rückblick</b>");
        award(sb, rank, "<coin>Meiste Münzen", g -> g.maxCoins, "●");
        award(sb, rank, "<ok>Minigame-König", g -> g.minigameWins, "Siege");
        award(sb, rank, "<#A78BFA>Pechvogel", g -> g.reds, "Pechfelder");
        award(sb, rank, "<#FDE047>Schatzsucher", g -> g.hiddenBlocks, "versteckte Blöcke");
        award(sb, rank, "<info>Wandersmann", g -> g.steps, "Felder");
        award(sb, rank, "<#E879F9>Duellant", g -> g.duelsWon, "Duelle");
        award(sb, rank, "<coin>Wett-Profi", g -> g.betsWon, "Wetten");
        game.broadcast(sb.toString());
        for (Player p : game.audience()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.4f);
    }

    private static void award(StringBuilder sb, List<GamePlayer> rank, String title, ToIntFunction<GamePlayer> metric, String unit) {
        GamePlayer best = null;
        int bv = 0;
        for (GamePlayer g : rank) {
            int v = metric.applyAsInt(g);
            if (v > bv) {
                bv = v;
                best = g;
            }
        }
        if (best != null) sb.append("\n ").append(title).append(" <dim>· ").append(best.tagName()).append(" <dim>(").append(bv).append(' ').append(unit).append(")");
    }

    private void barrier(Location l) {
        Block b = l.getBlock();
        if (!b.getType().isAir()) return;
        b.setType(Material.BARRIER, false);
        barriers.add(b);
    }

    private void display(Location at, Material m, Vector3f scale) {
        entities.add(at.getWorld().spawn(at, BlockDisplay.class, d -> {
            d.setBlock(m.createBlockData());
            d.addScoreboardTag(Board.TAG);
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), scale, new AxisAngle4f()));
        }));
    }

    private void label(Location at, String text) {
        entities.add(at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.text(Msg.mm(text));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.addScoreboardTag(Board.TAG);
            t.setPersistent(false);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2f), new AxisAngle4f()));
        }));
    }

    private void firework(Location at) {
        entities.add(at.getWorld().spawn(at, Firework.class, f -> {
            FireworkMeta m = f.getFireworkMeta();
            m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(Color.fromRGB(0xFDE047), Color.fromRGB(0xF472B6), Color.fromRGB(0x60A5FA)).withFade(Color.WHITE).withFlicker().build());
            m.setPower(1);
            f.setFireworkMeta(m);
            f.addScoreboardTag(Board.TAG);
        }));
    }

    void clear() {
        for (Block b : barriers) if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
        barriers.clear();
        for (Entity e : entities) if (e.isValid()) e.remove();
        entities.clear();
    }
}
