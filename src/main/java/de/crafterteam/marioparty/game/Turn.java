package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.board.Field;
import de.crafterteam.marioparty.board.FieldType;
import de.crafterteam.marioparty.cosmetic.Cosmetics;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Ein Zug: Items benutzen → Würfelblock über dem Kopf anspringen (oder Rechtsklick) → Feld für Feld laufen
 * (Abzweigung wählen, Stern & Shop beim Vorbeilaufen) → Feldeffekt. Bots spielen ihren Zug automatisch.
 */
public final class Turn {

    public enum Phase {ROLL, ROLLING, MOVING, WALKING, PROMPT, LANDED, DONE}

    private final MarioParty plugin;
    private final Game game;
    private final GamePlayer gp;
    private Phase phase = Phase.ROLL;
    private int timeout, remaining, ticks;
    private TextDisplay counter;
    private BlockDisplay diceBlock;
    private BukkitTask task;
    /** Spieler läuft selbst (Cytooxien-Stil) statt automatisch zu ziehen */
    private boolean selfWalk;
    private int idleTicks, tpCooldown;
    private Location tpLock;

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

    /** Ziel der Bewegung: im Wettrennen das Ziel, sonst der Stern */
    private int target() {
        return game.race() ? game.raceInfo().goal() : board().starIndex();
    }

    private Cosmetics.DiceStyle style() {
        return plugin.cosmetics().diceStyle(gp);
    }

    void start() {
        gp.resetTurn();
        if (!gp.present()) {
            finish();
            return;
        }
        timeout = plugin.getConfig().getInt("turn-timeout", 25);
        gp.teleport(game.standLocation(gp));
        game.cameraFollow(gp);
        spawnDiceBlock();
        Player p = p();
        if (p != null) {
            Hud.setDiceGlow(p, true);
            p.getInventory().setHeldItemSlot(0);
            Msg.title(p, "<acc><b>Du bist dran!", "<mut>Spring gegen den Würfelblock <dim>(oder Rechtsklick)", 50);
        }
        for (Player o : game.audience()) {
            plugin.pack().playTo(o, o.getLocation(), "turn.start", Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
            if (o != p) Msg.bar(o, gp.tagName() + " <mut>ist am Zug.");
        }
        game.hud().sidebarAll();
    }

    private Location blockSpot() {
        Location l = gp.location();
        return l == null ? null : l.clone().add(-0.35, gp.bot ? 2.35 : 2.55, -0.35);
    }

    private void spawnDiceBlock() {
        Location at = blockSpot();
        if (at == null) return;
        at.setYaw(0);
        at.setPitch(0);
        Cosmetics.DiceStyle s = style();
        diceBlock = at.getWorld().spawn(at, BlockDisplay.class, d -> {
            d.setBlock(s.block().createBlockData());
            d.setTeleportDuration(2);
            d.setGlowing(true);
            d.setGlowColorOverride(s.glow());
            d.addScoreboardTag(Board.TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.7f), new AxisAngle4f()));
        });
        counter = at.getWorld().spawn(at.clone().add(0.35, 1.0, 0.35), TextDisplay.class, t -> {
            t.text(Msg.mm(s.text() + "<b>?"));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setTeleportDuration(3);
            t.addScoreboardTag(Board.TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.6f), new AxisAngle4f()));
        });
    }

    /** Jeden Tick (Bot-Steuerung, Würfelblock schweben lassen) */
    void tick() {
        ticks++;
        if (phase == Phase.ROLL && diceBlock != null && diceBlock.isValid()) {
            Location at = blockSpot();
            if (at != null && ticks % 2 == 0) {
                at.add(0, Math.sin(ticks / 6.0) * 0.08, 0);
                at.setYaw(0);
                at.setPitch(0);
                diceBlock.teleport(at);
                counter.teleport(at.clone().add(0.35, 1.0, 0.35));
            }
        }
        if (phase == Phase.WALKING) walkTick();
        if (gp.bot && phase == Phase.ROLL && ticks == 35) botBeforeRoll();
        if (gp.bot && phase == Phase.ROLL && ticks == 50) botJump();
    }

    /** Jede Sekunde */
    void second() {
        Player p = p();
        if (p == null || phase != Phase.ROLL) return;
        timeout--;
        Msg.bar(p, "<acc>Würfeln! <mut>Springen oder Rechtsklick · automatisch in <txt>" + timeout + "s");
        if (timeout <= 0) {
            p.closeInventory();
            gp.afkTurns++;
            roll();
            if (gp.afkTurns >= plugin.getConfig().getInt("anti-afk.turns", 3)) game.markAfk(gp);
        }
    }

    /** Spieler springt (PlayerJumpEvent) → gegen den Würfelblock */
    public void jump() {
        if (phase == Phase.ROLL) roll();
    }

    // ── Bots ─────────────────────────────────────────────────────

    private void botBeforeRoll() {
        if (gp.items.isEmpty() || game.random().nextInt(100) >= 60) return;
        int dist = board().distance(gp.field, target());
        PartyItem pick = null;
        if (gp.items.contains(PartyItem.GOLDEN_DICE) && dist <= 10) pick = PartyItem.GOLDEN_DICE;
        else if (gp.items.contains(PartyItem.WARP_PIPE) && dist > 12 && (game.race() || gp.coins >= plugin.getConfig().getInt("star-cost", 20)))
            pick = PartyItem.WARP_PIPE;
        else if (gp.items.contains(PartyItem.THIEF_GLOVE)) pick = PartyItem.THIEF_GLOVE;
        else for (PartyItem i : List.of(PartyItem.TRIPLE_DICE, PartyItem.DOUBLE_DICE, PartyItem.MUSHROOM))
                if (gp.items.contains(i)) {
                    pick = i;
                    break;
                }
        if (pick != null) useItem(pick);
    }

    private void botJump() {
        Location l = gp.location();
        if (l == null) return;
        gp.teleport(l.clone().add(0, 0.5, 0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Location now = gp.location();
            if (now != null) gp.teleport(now.clone().add(0, -0.5, 0));
        }, 4L);
        Bukkit.getScheduler().runTaskLater(plugin, this::roll, 3L);
    }

    // ── Items ────────────────────────────────────────────────────

    public boolean canUseItem() {
        return phase == Phase.ROLL && !gp.itemUsed;
    }

    /** Item aus der Tasche benutzen (Menü bzw. Bot). */
    public void useItem(PartyItem item) {
        if (!canUseItem() || !gp.items.contains(item)) return;
        Player p = p();
        switch (item) {
            case DOUBLE_DICE -> gp.diceCount = 2;
            case TRIPLE_DICE -> gp.diceCount = 3;
            case MUSHROOM -> gp.bonusSteps += 3;
            case GOLDEN_DICE -> {
                if (gp.bot) {
                    int dist = board().distance(gp.field, target());
                    consume(item);
                    gp.fixedRoll = Math.max(1, Math.min(plugin.getConfig().getInt(game.race() ? "race.dice-max" : "dice-max", 10), dist));
                    return;
                }
                game.menus().goldenDice(p, n -> {
                    if (!canUseItem() || !gp.items.contains(item)) return;
                    consume(item);
                    gp.fixedRoll = n;
                    roll();
                });
                return;
            }
            case THIEF_GLOVE -> {
                if (game.race()) {
                    List<GamePlayer> withDice = new ArrayList<>();
                    for (GamePlayer o : game.players().values()) if (o != gp && !o.bonusDice.isEmpty()) withDice.add(o);
                    if (withDice.isEmpty()) {
                        if (p != null) Msg.send(p, "<bad>Niemand hat Zusatzwürfel zum Stehlen.");
                        return;
                    }
                    java.util.function.Consumer<GamePlayer> stealDie = t -> {
                        if (!canUseItem() || !gp.items.contains(item) || t.bonusDice.isEmpty()) return;
                        consume(item);
                        BonusDie d = t.bonusDice.remove(0);
                        gp.bonusDice.add(d);
                        game.broadcast(gp.tagName() + " <mut>klaut " + t.tagName() + " <mut>einen " + d.display + "<mut>!");
                    };
                    if (gp.bot) stealDie.accept(withDice.get(0));
                    else game.menus().pickPlayer(p, "Wem einen Würfel klauen?", withDice, false, stealDie);
                    return;
                }
                List<GamePlayer> targets = new ArrayList<>();
                for (GamePlayer o : game.players().values()) if (o != gp && o.coins > 0) targets.add(o);
                if (targets.isEmpty()) {
                    if (p != null) Msg.send(p, "<bad>Niemand hat Münzen zum Stehlen.");
                    return;
                }
                if (gp.bot) {
                    targets.sort(Comparator.comparingInt((GamePlayer g) -> -g.coins));
                    steal(item, targets.get(0));
                    return;
                }
                game.menus().pickPlayer(p, "Wen bestehlen?", targets, false, target -> {
                    if (canUseItem() && gp.items.contains(item)) steal(item, target);
                });
                return;
            }
            case WARP_PIPE -> {
                if (game.race()) {
                    consume(item);
                    game.raceInfo().moveBy(gp, 5);
                    if (gp.finishPlace > 0) {
                        cleanup();
                        later(40);
                        return;
                    }
                    if (counter != null) counter.remove();
                    if (diceBlock != null) diceBlock.remove();
                    spawnDiceBlock();
                    return;
                }
                game.placeOn(gp, board().prev(board().starIndex()));
                gp.teleport(game.standLocation(gp));
                Location l = gp.location();
                if (l != null) {
                    l.getWorld().spawnParticle(Particle.PORTAL, l, 60, 0.4, 1, 0.4, 0.5);
                    l.getWorld().playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.1f);
                }
                if (counter != null) counter.remove();
                if (diceBlock != null) diceBlock.remove();
                spawnDiceBlock();
            }
        }
        consume(item);
    }

    private void consume(PartyItem item) {
        gp.items.remove(item);
        gp.itemUsed = true;
        game.broadcast(gp.tagName() + " <mut>benutzt <ok>" + item.display + "<mut>.");
        Player p = p();
        if (p != null) {
            game.hud().boardHotbar(p, gp);
            Hud.setDiceGlow(p, true);
        }
    }

    private void steal(PartyItem item, GamePlayer target) {
        consume(item);
        int amount = Math.min(10, target.coins);
        game.addCoins(target, -amount);
        game.addCoins(gp, amount);
        game.broadcast(gp.tagName() + " <mut>stiehlt " + target.tagName() + " <coin>" + amount + " ●<mut>!");
    }

    // ── Würfeln ──────────────────────────────────────────────────

    public void roll() {
        if (phase != Phase.ROLL || !gp.present()) return;
        if (timeout > 0 && !gp.bot) gp.afkTurns = 0;
        phase = Phase.ROLLING;
        Player p = p();
        if (p != null) Hud.setDiceGlow(p, false);
        if (counter == null || !counter.isValid()) spawnDiceBlock();
        List<int[]> ranges = new ArrayList<>();
        if (game.race()) ranges.addAll(game.raceInfo().diceFor(gp));
        else {
            int m = Math.max(2, plugin.getConfig().getInt("dice-max", 10));
            for (int i = 0; i < gp.diceCount; i++) ranges.add(new int[]{1, m});
        }
        int dice = ranges.size();
        int maxFace = 1;
        for (int[] r : ranges) maxFace = Math.max(maxFace, r[1]);
        final int max = maxFace;
        Cosmetics.DiceStyle s = style();
        // Block "anstoßen"
        if (diceBlock != null && diceBlock.isValid()) {
            Location up = diceBlock.getLocation().add(0, 0.4, 0);
            diceBlock.teleport(up);
        }
        task = new BukkitRunnable() {
            int t, die, sum;

            @Override
            public void run() {
                Location base = gp.location();
                if (base == null || counter == null || !counter.isValid()) {
                    cancel();
                    return;
                }
                Location spot = blockSpot();
                int local = t % 34;
                if (local < 22) {
                    if (local % 2 == 0) {
                        counter.text(Msg.mm(s.text() + "<b>" + (1 + game.random().nextInt(max))));
                        for (Player o : game.audience())
                            plugin.pack().playTo(o, base, "dice.roll", Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.6f);
                    }
                    if (local == 4 && diceBlock != null && diceBlock.isValid() && spot != null) {
                        spot.setYaw(0);
                        spot.setPitch(0);
                        diceBlock.teleport(spot);
                    }
                } else if (local == 22) {
                    int[] r = ranges.get(Math.min(die, ranges.size() - 1));
                    int v = gp.fixedRoll > 0 && die == 0 ? gp.fixedRoll : r[0] + game.random().nextInt(r[1] - r[0] + 1);
                    sum += v;
                    counter.text(Msg.mm("<acc><b>" + v));
                    for (Player o : game.audience())
                        plugin.pack().playTo(o, base, "dice.stop", Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
                    base.getWorld().spawnParticle(s.particle(), counter.getLocation(), 18, 0.3, 0.3, 0.3, 0.05);
                } else if (local == 33) {
                    die++;
                    if (die >= dice) {
                        cancel();
                        if (diceBlock != null) diceBlock.remove();
                        int total = sum + gp.bonusSteps;
                        String extra = gp.bonusSteps > 0 ? " <dim>(+" + gp.bonusSteps + ")" : "";
                        game.broadcast(gp.tagName() + " <mut>würfelt <acc><b>" + sum + "</b>" + extra + "<mut>.");
                        move(total);
                        return;
                    }
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ── Laufen ───────────────────────────────────────────────────

    private int pendingNext = -1;

    private void move(int steps) {
        remaining = steps;
        phase = Phase.MOVING;
        updateCounter();
        Player p = p();
        if (p != null && "self".equalsIgnoreCase(plugin.getConfig().getString("walk-mode", "self"))) {
            selfWalk = true;
            idleTicks = 0;
            phase = Phase.WALKING;
            Msg.title(p, "<acc><b>" + steps + " Felder", "<mut>Lauf los! <dim>(rückwärts geht nicht)", 30);
            return;
        }
        continueMoving(8L);
    }

    /** Selbst laufen: Feld unter den Füßen prüfen */
    private void walkTick() {
        Player p = p();
        if (p == null) return;
        Location l = p.getLocation();
        if (counter != null && counter.isValid() && ticks % 2 == 0) counter.teleport(l.clone().add(0, 2.7, 0));
        Field cur = board().field(gp.field);
        if (tpCooldown > 0) tpCooldown--;
        if (tpLock != null && (tpLock.getWorld() != l.getWorld() || tpLock.distanceSquared(l) > 2.5 * 2.5)) tpLock = null;
        if (tpCooldown <= 0 && tpLock == null) {
            Location tp = board().teleportAt(l);
            if (tp != null) {
                p.teleport(tp);
                p.playSound(tp, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
                tpCooldown = 20;
                tpLock = tp;
                idleTicks = 0;
                return;
            }
        }
        Field f = board().fieldAt(l);
        if (f != null && f.index != gp.field) {
            boolean adjacent = false;
            for (int n : cur.next()) if (n == f.index) adjacent = true;
            // nicht benachbart (z. B. über ein Feld gesprungen oder Abkürzung über die Wiese): ignorieren, kein Feld überspringen
            if (!adjacent && f.index != gp.prevField) {
                // weiter wie bisher
            } else {
            boolean forward = adjacent && (!board().free() || f.index != gp.prevField);
            if (forward) {
                idleTicks = 0;
                enterField(f.index, false);
            } else {
                int ahead = board().forward(gp.field, gp.prevField)[0];
                p.teleport(cur.stand().setDirection(board().field(ahead).stand().toVector().subtract(cur.stand().toVector())));
                Msg.bar(p, "<bad>Falsche Richtung! <mut>Lauf vorwärts.");
                p.playSound(l, Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            }
            return;
            }
        }
        // vom Weg abgekommen (eigene Maps ohne Wände)
        int maxAway = board().free() ? 90 : 30;
        if (l.getWorld() != cur.stand().getWorld() || l.distanceSquared(cur.stand()) > maxAway * maxAway || l.getY() < cur.y - (board().free() ? 40 : 8)) {
            p.teleport(cur.stand());
            return;
        }
        idleTicks++;
        int idle = plugin.getConfig().getInt("walk-idle-seconds", 10) * 20;
        if (idleTicks == idle - 60) Msg.bar(p, "<acc>Lauf weiter – sonst geht's automatisch!");
        if (idleTicks >= idle) {
            idleTicks = idle - 20; // danach jede Sekunde ein Feld
            enterField(bestForward(gp.field), true);
        }
    }

    private void continueMoving(long delay) {
        phase = Phase.MOVING;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::step, delay, 6L);
    }

    private void updateCounter() {
        if (counter != null && counter.isValid()) counter.text(Msg.mm("<pri><b>" + remaining));
    }

    private void step() {
        if (!gp.present() || phase != Phase.MOVING) return;
        Field cur = board().field(gp.field);
        int[] options = board().forward(gp.field, gp.prevField);
        // Abzweigung (gerichtetes Brett, Mensch): vor dem Schritt wählen
        if (!board().free() && cur.junction() && pendingNext < 0) {
            pause();
            chooseBranch(cur);
            return;
        }
        int nextIndex = pendingNext >= 0 ? pendingNext : options.length > 1 ? bestForward(gp.field) : options[0];
        pendingNext = -1;
        enterField(nextIndex, true);
    }

    /** Nächstes Feld Richtung Stern (für Bots und automatisches Weiterziehen) */
    private int bestForward(int field) {
        int[] options = board().forward(field, gp.prevField);
        int best = options[0], bd = Integer.MAX_VALUE;
        for (int o : options) {
            int d = board().distance(o, target());
            if (d < bd) {
                bd = d;
                best = o;
            }
        }
        return best;
    }

    /** Ein Feld weiter (teleport = automatisch gezogen, sonst selbst hingelaufen) */
    private void enterField(int nextIndex, boolean teleport) {
        Field cur = board().field(gp.field);
        Field f = board().field(nextIndex);
        if (f.shortcut && !cur.shortcut) gp.shortcuts++;
        gp.prevField = gp.field;
        gp.field = nextIndex;
        gp.steps++;
        remaining--;
        Location to = f.stand();
        to.setDirection(board().field(board().next(gp.field)).stand().toVector().subtract(to.toVector()));
        to.setPitch(gp.bot ? 0 : 15);
        if (teleport) gp.teleport(to);
        if (counter != null && counter.isValid()) counter.teleport((teleport ? to : gp.location()).clone().add(0, teleport ? 3.0 : 2.7, 0));
        updateCounter();
        plugin.cosmetics().trail(gp, to);
        for (Player o : game.audience())
            plugin.pack().playTo(o, to, "board.step", Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.6f, 1.2f + remaining * 0.04f);

        if (game.race() && gp.field == target()) {
            pause();
            if (!teleport) gp.teleport(to);
            remaining = 0;
            phase = Phase.LANDED;
            if (counter != null) counter.remove();
            game.raceInfo().reachGoal(gp);
            later(60);
            return;
        }
        if (!game.race() && gp.field == board().starIndex()) {
            pause();
            if (!teleport) gp.teleport(to);
            starPrompt();
        } else if (f.type == FieldType.SHOP && !game.race()) {
            pause();
            if (!teleport) gp.teleport(to);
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

    /** Nach Stern/Shop/Abzweigung weiterlaufen oder landen */
    private void resume() {
        if (phase != Phase.PROMPT) return;
        if (remaining <= 0) {
            land();
            return;
        }
        if (selfWalk && p() != null) {
            idleTicks = 0;
            phase = Phase.WALKING;
            return;
        }
        continueMoving(6L);
    }

    private void promptTimeout() {
        Phase before = phase;
        int field = gp.field;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player p = p();
            if (phase == before && gp.field == field && p != null) p.closeInventory();
        }, 20L * 15);
    }

    private void chooseBranch(Field cur) {
        int a = cur.next()[0], b = cur.next()[1];
        int star = target();
        int da = board().distance(a, star), db = board().distance(b, star);
        if (gp.bot) {
            pendingNext = db < da ? b : a;
            Bukkit.getScheduler().runTaskLater(plugin, this::resume, 15L);
            return;
        }
        Player p = p();
        game.menus().branch(p, da, db, choice -> {
            pendingNext = choice == 1 ? b : a;
            if (choice == 1) game.broadcast(gp.tagName() + " <mut>nimmt die <acc>Abkürzung<mut>!");
            resume();
        });
        promptTimeout();
    }

    private void starPrompt() {
        int cost = game.starCost(gp);
        Player p = p();
        if (gp.coins < cost) {
            if (p != null) {
                Msg.title(p, "<star>★", "<bad>Du brauchst " + cost + " Münzen für den Stern", 40);
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            }
            Bukkit.getScheduler().runTaskLater(plugin, this::resume, 30L);
            return;
        }
        if (gp.bot) {
            buyStar(cost);
            Bukkit.getScheduler().runTaskLater(plugin, this::resume, 50L);
            return;
        }
        game.menus().star(p, cost, buy -> {
            if (buy && gp.coins >= cost) buyStar(cost);
            Bukkit.getScheduler().runTaskLater(plugin, this::resume, buy ? 40L : 5L);
        });
        promptTimeout();
    }

    private void buyStar(int cost) {
        game.addCoins(gp, -cost);
        gp.starDiscount = false;
        gp.starsBought++;
        game.giveStar(gp, "hat einen Stern gekauft!");
        board().placeStar(Set.of(gp.field));
        game.broadcast("<star>★ <mut>Der Stern ist weitergezogen!");
    }

    private void shopPrompt() {
        Player p = p();
        if (gp.items.size() >= GamePlayer.MAX_ITEMS || gp.coins < PartyItem.cheapest()) {
            if (p != null && remaining <= 0) Msg.send(p, "<mut>Shop: " + (gp.items.size() >= GamePlayer.MAX_ITEMS
                    ? "Deine Tasche ist voll." : "Du hast nicht genug Münzen."));
            resume();
            return;
        }
        if (gp.bot) {
            int keep = plugin.getConfig().getInt("star-cost", 20);
            List<PartyItem> affordable = new ArrayList<>();
            for (PartyItem i : PartyItem.values()) if (gp.coins - game.price(i) >= keep || gp.stars > 2 && gp.coins >= game.price(i)) affordable.add(i);
            if (!affordable.isEmpty() && game.random().nextBoolean()) {
                PartyItem i = affordable.get(game.random().nextInt(affordable.size()));
                game.addCoins(gp, -game.price(i));
                gp.items.add(i);
                game.broadcast(gp.tagName() + " <mut>kauft <ok>" + i.display + "<mut>.");
            }
            Bukkit.getScheduler().runTaskLater(plugin, this::resume, 20L);
            return;
        }
        game.menus().shop(p, gp, this::resume);
        promptTimeout();
    }

    // ── Landen ───────────────────────────────────────────────────

    private void land() {
        phase = Phase.LANDED;
        if (counter != null) counter.remove();
        if (!gp.present()) {
            finish();
            return;
        }
        game.placeOn(gp, gp.field);
        if (!Specials.hiddenBlock(plugin, game, gp, this::landEffect)) landEffect();
    }

    private void landEffect() {
        if (phase == Phase.DONE) return;
        if (!gp.present()) {
            finish();
            return;
        }
        if (game.race()) {
            game.raceInfo().land(gp, this::finish);
            return;
        }
        Field f = board().field(gp.field);
        int mult = game.finalRounds() ? 2 : 1;
        Player p = p();
        switch (f.type) {
            case BLUE -> {
                game.addCoins(gp, 3 * mult * game.roundMods().blue);
                later(30);
            }
            case RED -> {
                gp.reds++;
                gp.coinsLost -= game.addCoins(gp, -3 * mult * game.roundMods().red);
                later(30);
            }
            case LUCKY -> Specials.lucky(plugin, game, gp, () -> later(10));
            case UNLUCKY -> {
                gp.reds++;
                Specials.unlucky(plugin, game, gp, () -> later(10));
            }
            case CHANCE -> Specials.chance(plugin, game, gp, () -> later(10));
            case EVENT -> {
                gp.events++;
                Events.run(plugin, game, gp, () -> later(20));
            }
            case DRAGON -> {
                gp.dragons++;
                Events.dragon(plugin, game, gp, () -> later(20));
            }
            case GHOST -> ghost();
            case DUEL -> {
                List<GamePlayer> others = new ArrayList<>();
                for (GamePlayer o : game.players().values()) if (o != gp && o.present()) others.add(o);
                if (others.isEmpty()) {
                    later(20);
                    return;
                }
                if (gp.bot) {
                    // Bots fordern bevorzugt echte Spieler heraus
                    others.sort(Comparator.comparing((GamePlayer o) -> o.bot));
                    GamePlayer opp = others.get(game.random().nextInt(Math.max(1, (int) others.stream().filter(o -> !o.bot).count())));
                    game.duel(gp, opp, () -> later(10));
                    return;
                }
                Msg.title(p, "<#E879F9><b>⚔ Duell!", "<mut>Wähle deinen Gegner", 40);
                game.menus().pickPlayer(p, "Duell – wähle deinen Gegner", others, true, opp -> game.duel(gp, opp, () -> later(10)));
            }
            default -> later(20);
        }
    }

    /** Geisterfeld: Münzen (gratis) oder einen Stern (40 Münzen) stehlen */
    private void ghost() {
        Location at = gp.location();
        if (at != null) {
            at.getWorld().spawnParticle(Particle.SOUL, at.clone().add(0, 1.5, 0), 40, 0.6, 0.8, 0.6, 0.02);
            at.getWorld().playSound(at, Sound.ENTITY_VEX_CHARGE, 1f, 0.7f);
            ItemDisplay ghost = at.getWorld().spawn(at.clone().add(0, 2.6, 0), ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(Material.GHAST_TEAR));
                d.setBillboard(Display.Billboard.CENTER);
                d.addScoreboardTag(Board.TAG);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.5f), new AxisAngle4f()));
            });
            Bukkit.getScheduler().runTaskLater(plugin, ghost::remove, 80L);
        }
        int starPrice = plugin.getConfig().getInt("ghost-star-cost", 40);
        List<GamePlayer> withCoins = new ArrayList<>(), withStars = new ArrayList<>();
        for (GamePlayer o : game.players().values()) {
            if (o == gp) continue;
            if (o.coins > 0) withCoins.add(o);
            if (o.stars > 0) withStars.add(o);
        }
        boolean canStar = gp.coins >= starPrice && !withStars.isEmpty();
        if (withCoins.isEmpty() && !canStar) {
            game.broadcast("<#C4B5FD>Der Geist <mut>findet nichts zum Stehlen.");
            later(30);
            return;
        }
        if (gp.bot) {
            if (canStar) ghostStar(withStars.stream().max(Comparator.comparingInt(o -> o.stars)).orElseThrow(), starPrice);
            else ghostCoins(withCoins.stream().max(Comparator.comparingInt(o -> o.coins)).orElseThrow());
            later(40);
            return;
        }
        Player p = p();
        Msg.title(p, "<#C4B5FD><b>Geisterfeld", "<mut>Der Geist stiehlt für dich!", 40);
        game.menus().ghost(p, canStar, starPrice, choice -> {
            if (choice == 2 && canStar)
                game.menus().pickPlayer(p, "Wem den Stern stehlen?", withStars, true, t -> {
                    ghostStar(t, starPrice);
                    later(40);
                });
            else if (choice == 1 && !withCoins.isEmpty())
                game.menus().pickPlayer(p, "Wem Münzen stehlen?", withCoins, true, t -> {
                    ghostCoins(t);
                    later(40);
                });
            else later(10);
        });
    }

    private void ghostCoins(GamePlayer target) {
        int amount = Math.min(target.coins, 5 + game.random().nextInt(11));
        game.addCoins(target, -amount);
        game.addCoins(gp, amount);
        game.broadcast("<#C4B5FD>Der Geist <mut>stiehlt für " + gp.tagName() + " <coin>" + amount + " ● <mut>von " + target.tagName() + "<mut>!");
    }

    private void ghostStar(GamePlayer target, int price) {
        if (target.stars <= 0 || gp.coins < price) return;
        game.addCoins(gp, -price);
        target.stars--;
        game.giveStar(gp, "hat " + target.name + " einen Stern geklaut!");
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
        if (diceBlock != null && diceBlock.isValid()) diceBlock.remove();
    }

    /** Spieler weg / Spiel vorbei */
    public void abort() {
        phase = Phase.DONE;
        cleanup();
    }
}
