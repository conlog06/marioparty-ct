package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.board.Field;
import de.crafterteam.marioparty.board.FieldType;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Ein Zug: Items benutzen → würfeln (Animation über dem Kopf) → Feld für Feld laufen
 * (Stern & Shop beim Vorbeilaufen) → Feldeffekt.
 */
public final class Turn {

    public enum Phase {ROLL, ROLLING, MOVING, PROMPT, LANDED, DONE}

    private final MarioParty plugin;
    private final Game game;
    private final GamePlayer gp;
    private Phase phase = Phase.ROLL;
    private int timeout, remaining;
    private TextDisplay counter;
    private BukkitTask task;

    Turn(MarioParty plugin, Game game, GamePlayer gp) {
        this.plugin = plugin;
        this.game = game;
        this.gp = gp;
    }

    public GamePlayer player() {
        return gp;
    }

    public Phase phase() {
        return phase;
    }

    private Player p() {
        return gp.player();
    }

    private Board board() {
        return game.board();
    }

    void start() {
        gp.resetTurn();
        Player p = p();
        if (p == null) {
            finish();
            return;
        }
        timeout = plugin.getConfig().getInt("turn-timeout", 25);
        p.teleport(game.standLocation(gp));
        Hud.setDiceGlow(p, true);
        p.getInventory().setHeldItemSlot(0);
        Msg.title(p, "<acc><b>Du bist dran!", "<mut>Rechtsklick mit dem <txt>Würfel<mut> · Items in der Tasche", 50);
        plugin.pack().playTo(p, p.getLocation(), "turn.start", Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
        for (Player o : game.online()) if (o != p) Msg.send(o, gp.tagName() + " <mut>ist am Zug.");
        game.hud().sidebarAll();
    }

    /** Jede Sekunde */
    void second() {
        Player p = p();
        if (p == null) return;
        if (phase == Phase.ROLL) {
            timeout--;
            Msg.bar(p, "<acc>Würfeln! <mut>Automatisch in <txt>" + timeout + "s");
            if (timeout <= 0) {
                p.closeInventory();
                roll();
            }
        }
    }

    // ── Items ────────────────────────────────────────────────────

    public boolean canUseItem() {
        return phase == Phase.ROLL && !gp.itemUsed;
    }

    /** Item aus der Tasche benutzen (vom Menü aufgerufen). */
    public void useItem(PartyItem item) {
        Player p = p();
        if (p == null || !canUseItem() || !gp.items.contains(item)) return;
        switch (item) {
            case DOUBLE_DICE -> gp.diceCount = 2;
            case TRIPLE_DICE -> gp.diceCount = 3;
            case MUSHROOM -> gp.bonusSteps += 3;
            case GOLDEN_DICE -> {
                game.menus().goldenDice(p, n -> {
                    if (!canUseItem() || !gp.items.remove(item)) return;
                    gp.itemUsed = true;
                    gp.fixedRoll = n;
                    announceItem(item);
                    roll();
                });
                return;
            }
            case THIEF_GLOVE -> {
                List<GamePlayer> targets = new ArrayList<>();
                for (GamePlayer o : game.players().values()) if (o != gp && o.coins > 0) targets.add(o);
                if (targets.isEmpty()) {
                    Msg.send(p, "<bad>Niemand hat Münzen zum Stehlen.");
                    return;
                }
                game.menus().pickPlayer(p, "Wen bestehlen?", targets, false, target -> {
                    if (!canUseItem() || !gp.items.remove(item)) return;
                    gp.itemUsed = true;
                    int amount = Math.min(10, target.coins);
                    game.addCoins(target, -amount);
                    game.addCoins(gp, amount);
                    announceItem(item);
                    Msg.broadcast(game.online(), gp.tagName() + " <mut>stiehlt " + target.tagName() + " <coin>" + amount + " ●<mut>!");
                });
                return;
            }
            case WARP_PIPE -> {
                int target = board().starIndex() - 1;
                game.placeOn(gp, target);
                p.teleport(game.standLocation(gp));
                p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation(), 60, 0.4, 1, 0.4, 0.5);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.1f);
            }
        }
        gp.items.remove(item);
        gp.itemUsed = true;
        announceItem(item);
        game.hud().boardHotbar(p, gp);
        Hud.setDiceGlow(p, true);
    }

    private void announceItem(PartyItem item) {
        Msg.broadcast(game.online(), gp.tagName() + " <mut>benutzt <ok>" + item.display + "<mut>.");
    }

    // ── Würfeln ──────────────────────────────────────────────────

    /** Rechtsklick mit dem Würfel */
    public void roll() {
        Player p = p();
        if (p == null || phase != Phase.ROLL) return;
        phase = Phase.ROLLING;
        Hud.setDiceGlow(p, false);
        int dice = gp.diceCount;
        int max = Math.max(2, plugin.getConfig().getInt("dice-max", 10));
        counter = p.getWorld().spawn(p.getLocation().add(0, 2.9, 0), TextDisplay.class, t -> {
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(150, 20, 20, 30));
            t.setShadowed(true);
            t.setTeleportDuration(5);
            t.addScoreboardTag(Board.TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(3f), new AxisAngle4f()));
        });
        task = new BukkitRunnable() {
            int t, die, sum;

            @Override
            public void run() {
                Player pl = p();
                if (pl == null || !counter.isValid()) {
                    cancel();
                    return;
                }
                counter.teleport(pl.getLocation().add(0, 2.9, 0));
                int local = t % 34;
                if (local < 22) {
                    if (local % 2 == 0) {
                        counter.text(Msg.mm("<txt><b>" + (1 + game.random().nextInt(max))));
                        plugin.pack().playTo(pl, pl.getLocation(), "dice.roll", Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.6f);
                    }
                } else if (local == 22) {
                    int v = gp.fixedRoll > 0 ? gp.fixedRoll : 1 + game.random().nextInt(max);
                    sum += v;
                    counter.text(Msg.mm("<acc><b>" + v));
                    for (Player o : game.online())
                        plugin.pack().playTo(o, pl.getLocation(), "dice.stop", Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
                    pl.getWorld().spawnParticle(Particle.FIREWORK, counter.getLocation(), 15, 0.3, 0.3, 0.3, 0.05);
                } else if (local == 33) {
                    die++;
                    if (die >= dice) {
                        cancel();
                        int total = sum + gp.bonusSteps;
                        String extra = gp.bonusSteps > 0 ? " <dim>(+" + gp.bonusSteps + ")" : "";
                        Msg.broadcast(game.online(), gp.tagName() + " <mut>würfelt <acc><b>" + sum + "</b>" + extra + "<mut>.");
                        move(total);
                        return;
                    }
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ── Laufen ───────────────────────────────────────────────────

    private void move(int steps) {
        remaining = steps;
        phase = Phase.MOVING;
        updateCounter();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::step, 8L, 6L);
    }

    private void updateCounter() {
        if (counter != null && counter.isValid()) counter.text(Msg.mm("<pri><b>" + remaining));
    }

    private void step() {
        Player p = p();
        if (p == null || phase != Phase.MOVING) return;
        gp.field = (gp.field + 1) % board().size();
        gp.steps++;
        remaining--;
        Field f = board().field(gp.field);
        Location to = f.stand();
        to.setDirection(board().field(gp.field + 1).stand().toVector().subtract(to.toVector()));
        to.setPitch(15);
        p.teleport(to);
        if (counter != null && counter.isValid()) counter.teleport(to.clone().add(0, 2.9, 0));
        updateCounter();
        for (Player o : game.online())
            plugin.pack().playTo(o, to, "board.step", Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.6f, 1.2f + remaining * 0.04f);

        if (gp.field == board().starIndex()) {
            pause();
            starPrompt();
        } else if (f.type == FieldType.SHOP) {
            pause();
            shopPrompt();
        } else if (remaining <= 0) {
            pause();
            land();
        }
    }

    private void pause() {
        if (task != null) task.cancel();
        task = null;
        phase = Phase.PROMPT;
    }

    /** Nach Stern/Shop weiterlaufen oder landen */
    private void resume() {
        if (phase != Phase.PROMPT) return;
        if (remaining <= 0) {
            land();
            return;
        }
        phase = Phase.MOVING;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::step, 6L, 6L);
    }

    private void promptTimeout() {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player p = p();
            if (phase == Phase.PROMPT && p != null) p.closeInventory();
        }, 20L * 15);
    }

    private void starPrompt() {
        Player p = p();
        int cost = plugin.getConfig().getInt("star-cost", 20);
        if (p == null) {
            resume();
            return;
        }
        if (gp.coins < cost) {
            Msg.title(p, "<star>★", "<bad>Du brauchst " + cost + " Münzen für den Stern", 40);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            Bukkit.getScheduler().runTaskLater(plugin, this::resume, 30L);
            return;
        }
        game.menus().star(p, cost, buy -> {
            if (buy && gp.coins >= cost) {
                game.addCoins(gp, -cost);
                game.giveStar(gp, "hat einen Stern gekauft!");
                board().placeStar(java.util.Set.of(gp.field));
                Msg.broadcast(game.online(), "<star>★ <mut>Der Stern ist weitergezogen!");
            }
            Bukkit.getScheduler().runTaskLater(plugin, this::resume, buy ? 40L : 5L);
        });
        promptTimeout();
    }

    private void shopPrompt() {
        Player p = p();
        if (p == null || gp.items.size() >= GamePlayer.MAX_ITEMS || gp.coins < PartyItem.cheapest()) {
            if (p != null && remaining <= 0) Msg.send(p, "<mut>Shop: " + (gp.items.size() >= GamePlayer.MAX_ITEMS
                    ? "Deine Tasche ist voll." : "Du hast nicht genug Münzen."));
            resume();
            return;
        }
        game.menus().shop(p, gp, this::resume);
        promptTimeout();
    }

    // ── Landen ───────────────────────────────────────────────────

    private void land() {
        Player p = p();
        phase = Phase.LANDED;
        if (counter != null) counter.remove();
        if (p == null) {
            finish();
            return;
        }
        Field f = board().field(gp.field);
        game.placeOn(gp, gp.field);
        int mult = game.finalRounds() ? 2 : 1;
        switch (f.type) {
            case BLUE -> {
                game.addCoins(gp, 3 * mult);
                later(30);
            }
            case RED -> {
                game.addCoins(gp, -3 * mult);
                later(30);
            }
            case EVENT -> {
                gp.events++;
                Events.run(plugin, game, gp, () -> later(20));
            }
            case DUEL -> {
                List<GamePlayer> others = new ArrayList<>();
                for (GamePlayer o : game.players().values()) if (o != gp && o.player() != null) others.add(o);
                if (others.isEmpty()) {
                    later(20);
                    return;
                }
                Msg.title(p, "<#E879F9><b>⚔ Duell!", "<mut>Wähle deinen Gegner", 40);
                game.menus().pickPlayer(p, "Duell – wähle deinen Gegner", others, true, opp ->
                        game.duel(gp, opp, () -> later(10)));
            }
            default -> later(20);
        }
    }

    private void later(long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, this::finish, ticks);
    }

    private void finish() {
        if (phase == Phase.DONE) return;
        phase = Phase.DONE;
        cleanup();
        Player p = p();
        if (p != null) Hud.setDiceGlow(p, false);
        if (game.turn() == this) game.turnFinished();
    }

    private void cleanup() {
        if (task != null) task.cancel();
        task = null;
        if (counter != null && counter.isValid()) counter.remove();
    }

    /** Spieler weg / Spiel vorbei */
    public void abort() {
        phase = Phase.DONE;
        cleanup();
    }
}
