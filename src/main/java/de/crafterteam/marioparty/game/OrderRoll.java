package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.cosmetic.Cosmetics;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Spielbeginn: Alle würfeln gleichzeitig um die Reihenfolge (höchste Zahl beginnt).
 * Danach fliegt jeder mit Animation nach oben und landet auf dem Startfeld.
 */
public class OrderRoll {

    private enum Phase {ROLL, FLY, DONE}

    private final MarioParty plugin;
    private final Game game;
    private final Runnable done;
    private final List<Integer> pool = new ArrayList<>();
    private final Map<UUID, Integer> results = new HashMap<>();
    private final Map<UUID, Integer> spinning = new HashMap<>();
    private final Map<UUID, BlockDisplay> blocks = new HashMap<>();
    private final Map<UUID, TextDisplay> counters = new HashMap<>();
    private final List<UUID> order = new ArrayList<>();
    private Phase phase = Phase.ROLL;
    private int ticks, timeout;
    private int flyIndex, flyTick;
    private Location flyFrom;

    public OrderRoll(MarioParty plugin, Game game, Runnable done) {
        this.plugin = plugin;
        this.game = game;
        this.done = done;
        this.timeout = Math.max(5, plugin.getConfig().getInt("order-roll-timeout", 15));
    }

    public void start() {
        int max = Math.max(game.players().size(), Math.max(2, plugin.getConfig().getInt("dice-max", 10)));
        for (int i = 1; i <= max; i++) pool.add(i);
        Collections.shuffle(pool, game.random());   // jede Zahl nur einmal → kein Gleichstand
        for (GamePlayer gp : game.players().values()) {
            Player p = gp.player();
            if (p == null) continue;
            spawnBlock(gp, p);
            Msg.title(p, "<acc><b>Wer beginnt?", "<mut>Springe gegen deinen Würfel!", 50);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
        }
        game.broadcast("<acc>Alle würfeln! <mut>Die höchste Zahl beginnt.");
    }

    private Cosmetics.DiceStyle style(GamePlayer gp) {
        return plugin.cosmetics().diceStyle(gp);
    }

    private Location spot(Player p) {
        Location l = p.getLocation().clone().add(-0.35, 2.55, -0.35);
        l.setYaw(0);
        l.setPitch(0);
        return l;
    }

    private void spawnBlock(GamePlayer gp, Player p) {
        Location at = spot(p);
        Cosmetics.DiceStyle s = style(gp);
        blocks.put(gp.id, at.getWorld().spawn(at, BlockDisplay.class, d -> {
            d.setBlock(s.block().createBlockData());
            d.setTeleportDuration(2);
            d.setGlowing(true);
            d.setGlowColorOverride(s.glow());
            d.addScoreboardTag(Board.TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.7f), new AxisAngle4f()));
        }));
        counters.put(gp.id, at.getWorld().spawn(at.clone().add(0.35, 1.0, 0.35), TextDisplay.class, t -> {
            t.text(Msg.mm(s.text() + "<b>?"));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setTeleportDuration(3);
            t.addScoreboardTag(Board.TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.6f), new AxisAngle4f()));
        }));
    }

    /** Fliegt dieser Spieler gerade (Animation)? */
    public boolean flying(GamePlayer gp) {
        return phase == Phase.FLY && gp != null && flyIndex < order.size() && order.get(flyIndex).equals(gp.id);
    }

    public boolean rolling() {
        return phase == Phase.ROLL;
    }

    /** Spieler springt gegen seinen Würfel */
    public void jump(GamePlayer gp) {
        if (phase != Phase.ROLL || results.containsKey(gp.id) || spinning.containsKey(gp.id)) return;
        spinning.put(gp.id, 0);
        BlockDisplay b = blocks.get(gp.id);
        if (b != null && b.isValid()) b.teleport(b.getLocation().add(0, 0.4, 0));
    }

    private int take() {
        return pool.isEmpty() ? 1 : pool.remove(0);
    }

    void tick() {
        ticks++;
        if (phase == Phase.ROLL) rollTick();
        else if (phase == Phase.FLY) flyTick();
    }

    void second() {
        if (phase != Phase.ROLL) return;
        timeout--;
        for (GamePlayer gp : game.players().values()) {
            Player p = gp.player();
            if (p == null || results.containsKey(gp.id) || spinning.containsKey(gp.id)) continue;
            Msg.bar(p, "<acc>Würfeln! <mut>Springen · automatisch in <txt>" + Math.max(0, timeout) + "s");
            if (timeout <= 0) jump(gp);
        }
    }

    private void rollTick() {
        int max = Math.max(2, plugin.getConfig().getInt("dice-max", 10));
        for (GamePlayer gp : game.players().values()) {
            if (results.containsKey(gp.id)) continue;
            if (gp.bot) {
                // Bots würfeln leicht versetzt
                if (ticks >= 30 + 7 * (Math.abs(gp.id.hashCode()) % 6)) {
                    int v = take();
                    results.put(gp.id, v);
                    game.broadcast(gp.tagName() + " <mut>würfelt <acc><b>" + v + "</b><mut>.");
                }
                continue;
            }
            Player p = gp.player();
            BlockDisplay b = blocks.get(gp.id);
            TextDisplay c = counters.get(gp.id);
            if (p == null || b == null || !b.isValid() || c == null || !c.isValid()) {
                if (!results.containsKey(gp.id)) results.put(gp.id, take());
                continue;
            }
            Location at = spot(p);
            Integer t = spinning.get(gp.id);
            if (t == null) {
                // schweben über dem Kopf
                if (ticks % 2 == 0) {
                    at.add(0, Math.sin(ticks / 6.0) * 0.08, 0);
                    b.teleport(at);
                    c.teleport(at.clone().add(0.35, 1.0, 0.35));
                }
                continue;
            }
            Cosmetics.DiceStyle s = style(gp);
            if (t < 22) {
                if (t % 2 == 0) {
                    c.text(Msg.mm(s.text() + "<b>" + (1 + game.random().nextInt(max))));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.6f);
                }
                if (t == 4) b.teleport(at);
                c.teleport(at.clone().add(0.35, 1.0, 0.35));
            } else if (t == 22) {
                int v = take();
                results.put(gp.id, v);
                spinning.remove(gp.id);
                c.text(Msg.mm("<acc><b>" + v));
                for (Player o : game.audience())
                    plugin.pack().playTo(o, p.getLocation(), "dice.stop", Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
                p.getWorld().spawnParticle(s.particle(), c.getLocation(), 18, 0.3, 0.3, 0.3, 0.05);
                game.broadcast(gp.tagName() + " <mut>würfelt <acc><b>" + v + "</b><mut>.");
                continue;
            }
            spinning.put(gp.id, t + 1);
        }
        if (results.size() >= game.players().size() && spinning.isEmpty()) finishRolls();
    }

    private void finishRolls() {
        phase = Phase.FLY;
        order.addAll(results.keySet());
        order.removeIf(id -> game.players().get(id) == null);
        order.sort((a, b) -> Integer.compare(results.get(b), results.get(a)));
        StringBuilder sb = new StringBuilder("<mut>Reihenfolge: ");
        for (int i = 0; i < order.size(); i++)
            sb.append(i == 0 ? "" : "<dim> → ").append("<txt>").append(i + 1).append(". ")
                    .append(game.players().get(order.get(i)).tagName())
                    .append(" <dim>(").append(results.get(order.get(i))).append(")");
        game.broadcast(sb.toString());
        GamePlayer first = game.players().get(order.get(0));
        for (Player o : game.audience()) {
            Msg.title(o, first.tagName() + " <acc><b>beginnt!", "<mut>Ab aufs Brett …", 50);
            o.playSound(o.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.3f);
        }
        flyIndex = 0;
        flyTick = -40;   // kurz die Zahlen zeigen
    }

    private static final int UP = 22, DOWN = 22;

    private void flyTick() {
        flyTick++;
        if (flyTick == -1) clearDisplays();
        if (flyTick < 0) return;
        if (flyIndex >= order.size()) {
            if (flyTick > 10) finish();
            return;
        }
        GamePlayer gp = game.players().get(order.get(flyIndex));
        if (gp == null || !gp.present()) {
            nextFlyer();
            return;
        }
        if (gp.bot) {
            if (flyTick == 1) {
                game.spawnBodyOnBoard(gp);
                Location l = gp.location();
                if (l != null) landFx(l);
            }
            if (flyTick >= 12) nextFlyer();
            return;
        }
        Player p = gp.player();
        if (p == null) {
            nextFlyer();
            return;
        }
        if (flyTick == 1) {
            flyFrom = p.getLocation().clone();
            p.setAllowFlight(true);
            p.setFlying(true);
            for (Player o : game.audience())
                o.playSound(o.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.8f, 1f);
            Msg.title(p, "", "<acc>Auf geht's!", 30);
        }
        if (flyTick <= UP) {
            // Raketenflug nach oben
            double t = flyTick / (double) UP;
            Location l = flyFrom.clone().add(0, 14 * t * t, 0);
            l.setPitch(-60);
            p.teleport(l);
            p.getWorld().spawnParticle(Particle.FIREWORK, l, 6, 0.2, 0.1, 0.2, 0.02);
            p.getWorld().spawnParticle(Particle.CLOUD, l, 2, 0.15, 0, 0.15, 0.01);
        } else if (flyTick <= UP + DOWN) {
            // vom Himmel aufs Startfeld schweben
            Location target = game.standLocation(gp);
            double t = (flyTick - UP) / (double) DOWN;
            double h = 16 * (1 - t) * (1 - t);
            Location l = target.clone().add(0, h, 0);
            l.setPitch((float) (40 * (1 - t) + target.getPitch() * t));
            p.teleport(l);
            p.getWorld().spawnParticle(Particle.END_ROD, l.clone().add(0, 1, 0), 3, 0.2, 0.2, 0.2, 0.01);
            if (flyTick == UP + 1) p.playSound(l, Sound.ENTITY_PHANTOM_FLAP, 0.8f, 1.4f);
        } else {
            p.setFlying(false);
            p.setAllowFlight(false);
            p.setFallDistance(0);
            Location l = game.standLocation(gp);
            p.teleport(l);
            landFx(l);
            game.hud().boardHotbar(p, gp);
            nextFlyer();
        }
    }

    private void landFx(Location l) {
        l.getWorld().spawnParticle(Particle.FIREWORK, l.clone().add(0, 0.2, 0), 30, 0.4, 0.1, 0.4, 0.08);
        for (Player o : game.audience())
            plugin.pack().playTo(o, l, "coin.gain", Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
    }

    private void nextFlyer() {
        flyIndex++;
        // die nächsten starten leicht überlappend, damit es bei 8 Spielern nicht zu lange dauert
        flyTick = flyIndex >= order.size() ? 0 : 8;
    }

    private void finish() {
        phase = Phase.DONE;
        done.run();
    }

    public List<UUID> order() {
        return order;
    }

    /** Spieler verlässt das Spiel während des Würfelns */
    void remove(UUID id) {
        results.remove(id);
        spinning.remove(id);
        BlockDisplay b = blocks.remove(id);
        if (b != null) b.remove();
        TextDisplay c = counters.remove(id);
        if (c != null) c.remove();
        int i = order.indexOf(id);
        if (i >= 0) {
            order.remove(i);
            if (i < flyIndex) flyIndex--;
        }
    }

    void clearDisplays() {
        blocks.values().forEach(b -> {
            if (b.isValid()) b.remove();
        });
        counters.values().forEach(c -> {
            if (c.isValid()) c.remove();
        });
        blocks.clear();
        counters.clear();
    }

    /** Abbruch (Spiel gestoppt) */
    void cancel() {
        phase = Phase.DONE;
        clearDisplays();
        for (GamePlayer gp : game.players().values()) {
            Player p = gp.player();
            if (p != null && p.getAllowFlight()) {
                p.setFlying(false);
                p.setAllowFlight(false);
            }
        }
    }
}
