package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.board.CustomBoard;
import de.crafterteam.marioparty.board.Field;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Wettrennen-Modus (wie MC Party auf Cytooxien): Wer zuerst im Ziel ist, gewinnt. Normaler Würfel 1–6,
 * Platz 1–3 im Minigame gibt einen Gold-, Silber- bzw. Bronzewürfel für den nächsten Wurf. Ereignisfelder werfen dich vor oder zurück.
 * Aktiv auf Brettern mit {@code race: true} (z. B. den Voxel-Party-Brettern) oder für alle mit {@code race.all-boards: true}.
 */
final class Race {

    private final MarioParty plugin;
    private final Game game;
    private int goal = -1, finished;
    private boolean over;

    Race(MarioParty plugin, Game game) {
        this.plugin = plugin;
        this.game = game;
    }

    /** Ist das Brett ein Wettrennen-Brett? */
    static boolean enabledFor(MarioParty plugin, de.crafterteam.marioparty.board.BoardDef def) {
        // Standard: überall Wettrennen ins Ziel (Felder statt Runden). "mode: stars" = klassisch mit Sternen & Runden.
        if (!"stars".equalsIgnoreCase(plugin.getConfig().getString("mode", "race"))) return true;
        if (plugin.getConfig().getBoolean("race.all-boards", false)) return true;
        CustomBoard cb = def.custom() ? plugin.boards().custom(def.id()) : null;
        return cb != null && cb.race;
    }

    Board board() {
        return game.board();
    }

    int goal() {
        return goal;
    }

    boolean over() {
        return over;
    }

    /** Ziel bestimmen (aus der Brett-Datei oder das am weitesten entfernte Feld) und markieren */
    void setup() {
        Board b = board();
        CustomBoard cb = b.def().custom() ? plugin.boards().custom(b.def().id()) : null;
        int start = b.start();
        if (cb != null && cb.goal >= 0 && cb.goal < b.size() && cb.goal != start) goal = cb.goal;
        else if (!b.free() && b.prev(start) >= 0 && b.prev(start) != start) {
            // Rundbrett: einmal ganz herum, das Feld vor dem Start ist das Ziel
            goal = b.prev(start);
        } else {
            int best = start, bd = -1;
            for (int i = 0; i < b.size(); i++) {
                int d = b.distance(start, i);
                if (d != Integer.MAX_VALUE && d > bd) {
                    bd = d;
                    best = i;
                }
            }
            goal = best;
        }
        Location at = b.field(goal).stand();
        b.track(at.getWorld().spawn(at.clone().add(0, 3.2, 0), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.WHITE_BANNER));
            d.setBillboard(Display.Billboard.VERTICAL);
            d.addScoreboardTag(Board.TAG);
            d.setPersistent(false);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.YELLOW);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.2f), new AxisAngle4f()));
        }));
        b.track(at.getWorld().spawn(at.clone().add(0, 5.6, 0), TextDisplay.class, t -> {
            t.text(Msg.mm("<gradient:#FDE047:#F97316><b>ZIEL"));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.addScoreboardTag(Board.TAG);
            t.setPersistent(false);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(3.5f), new AxisAngle4f()));
        }));
    }

    int length() {
        int d = board().distance(board().start(), goal);
        return d == Integer.MAX_VALUE ? board().size() : d;
    }

    int remaining(GamePlayer gp) {
        if (gp.finishPlace > 0 || goal < 0) return 0;
        int d = board().distance(gp.field, goal);
        return d == Integer.MAX_VALUE ? 999 : d;
    }

    /** Ein Feld Richtung Ziel (bzw. weg vom Ziel) */
    private int stepFrom(int field, int prev, boolean forward) {
        Board b = board();
        if (!forward && !b.free()) return b.back(field);
        int[] options = forward ? b.forward(field, prev) : b.field(field).next();
        int best = options[0], bd = forward ? Integer.MAX_VALUE : -1;
        for (int o : options) {
            int d = b.distance(o, goal);
            if (forward ? d < bd : d != Integer.MAX_VALUE && d > bd) {
                bd = d;
                best = o;
            }
        }
        return best;
    }

    /** n Felder vor (n > 0) oder zurück (n < 0). Landet man dabei im Ziel, ist man fertig. */
    void moveBy(GamePlayer gp, int n) {
        if (gp.finishPlace > 0 || n == 0) return;
        int field = gp.field, prev = gp.prevField;
        Location from = gp.location();
        for (int i = 0; i < Math.abs(n); i++) {
            int next = stepFrom(field, prev, n > 0);
            prev = field;
            field = next;
            if (n > 0 && field == goal) break;
        }
        game.placeOn(gp, field);
        gp.prevField = prev;
        gp.teleport(game.standLocation(gp));
        Location to = gp.location();
        if (from != null) from.getWorld().spawnParticle(Particle.CLOUD, from.clone().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.02);
        if (to != null) {
            to.getWorld().spawnParticle(n > 0 ? Particle.HAPPY_VILLAGER : Particle.SMOKE, to.clone().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.02);
            for (Player o : game.audience())
                plugin.pack().playTo(o, to, n > 0 ? "coin.gain" : "coin.lose",
                        n > 0 ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_VILLAGER_NO, 0.6f, 1.2f);
            game.hud().floating(to.clone().add(0, 2.3, 0), (n > 0 ? "<ok><b>+" : "<bad><b>") + n + " Felder", 30);
        }
        if (field == goal) reachGoal(gp);
        game.hud().sidebarAll();
    }

    /** Im Ziel angekommen */
    void reachGoal(GamePlayer gp) {
        if (gp.finishPlace > 0) return;
        gp.finishPlace = ++finished;
        GamePlayer mate = game.partnerOf(gp);
        if (mate != null && mate.finishPlace == 0) {
            mate.finishPlace = gp.finishPlace;
            game.broadcast("<#E879F9>Teamwork! " + mate.tagName() + " <mut>kommt mit ins Ziel.");
        }
        Location at = gp.location();
        if (at != null) {
            for (int i = 0; i < 3; i++) {
                int n = i;
                Bukkit.getScheduler().runTaskLater(plugin, () -> firework(at.clone().add(n - 1, 1, 0)), i * 8L);
            }
            plugin.cosmetics().celebrate(gp, at);
        }
        for (Player o : game.audience()) {
            Msg.title(o, gp.tagName() + " <acc><b>ist im Ziel!", "<mut>Platz " + gp.finishPlace, 70);
            plugin.pack().playTo(o, o.getLocation(), "game.win", Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        game.broadcast("<acc><b>🏁 " + gp.tagName() + " <acc>erreicht das Ziel als " + gp.finishPlace + ".!");
        int present = 0;
        for (GamePlayer o : game.players().values()) if (o.present() && o.finishPlace == 0) present++;
        if (plugin.getConfig().getBoolean("race.end-on-first-finish", true) || present <= 1) over = true;
    }

    /** Wurf-Bereiche: normale Würfel + Zusatzwürfel (werden verbraucht) */
    List<int[]> diceFor(GamePlayer gp) {
        List<int[]> l = new ArrayList<>();
        int max = Math.max(2, plugin.getConfig().getInt("race.dice-max", 6));
        for (int i = 0; i < Math.max(1, gp.diceCount); i++) l.add(new int[]{1, max});
        for (BonusDie d : gp.bonusDice) l.add(new int[]{d.min, d.max});
        if (!gp.bonusDice.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (BonusDie d : gp.bonusDice) sb.append(sb.isEmpty() ? "" : "<mut>, ").append(d.display);
            game.broadcast(gp.tagName() + " <mut>würfelt zusätzlich mit " + sb + "<mut>.");
            gp.bonusDice.clear();
            Player p = gp.player();
            if (p != null) game.hud().boardHotbar(p, gp);
        }
        return l;
    }

    /** Minigame-Ergebnis: Platz 1–3 bekommen einen Zusatzwürfel */
    void minigameRewards(List<List<java.util.UUID>> placements) {
        StringBuilder sb = new StringBuilder("<acc><b>Zusatzwürfel</b>");
        int place = 0;
        for (List<java.util.UUID> group : placements) {
            BonusDie die = BonusDie.forPlace(place);
            if (die == null) break;
            for (java.util.UUID u : group) {
                GamePlayer gp = game.players().get(u);
                if (gp == null || gp.finishPlace > 0) continue;
                gp.bonusDice.add(die);
                gp.minigamePodiums++;
                sb.append("\n <dim>").append(place + 1).append(". ").append(gp.tagName()).append(" <dim>→ ").append(die.label());
                Player p = gp.player();
                if (p != null) Msg.title(p, die.display + "!", "<mut>Zusätzlicher Würfel für deinen nächsten Wurf", 50);
            }
            place += group.size();
        }
        game.broadcast(sb.toString());
    }

    // ── Felder ───────────────────────────────────────────────────

    private static final String[] EVENT = {"+1", "+2", "+3", "+4", "-1", "-2", "-3"};
    private static final int[] EVENT_MOVE = {1, 2, 3, 4, -1, -2, -3};

    /** Landung im Wettrennen. done läuft, wenn alles erledigt ist. */
    void land(GamePlayer gp, Runnable done) {
        Field f = board().field(gp.field);
        String head = "<mut>" + f.type.display + ": ";
        switch (f.type) {
            case RED -> {
                gp.reds++;
                game.broadcast(head + gp.tagName() + " <bad>muss 2 Felder zurück.");
                moveBy(gp, -2);
                later(done, 25);
            }
            case EVENT -> {
                gp.events++;
                int pick = game.random().nextInt(EVENT.length);
                Events.spin(plugin, game, "?", "<ok>", EVENT, pick);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (game.state() != GameState.BOARD) return;
                    int n = EVENT_MOVE[pick];
                    game.broadcast("<ok>? " + gp.tagName() + (n > 0 ? " <ok>darf " + n + " Felder vor!" : " <bad>muss " + -n + " Felder zurück."));
                    moveBy(gp, n);
                    later(done, 25);
                }, 60L);
            }
            case LUCKY -> spinThen(gp, "Glück!", "<#F9A8D4>", new String[]{"Rückenwind +3", "Goldwürfel", "Silberwürfel", "Item"}, pick -> {
                switch (pick) {
                    case 0 -> moveBy(gp, 3);
                    case 1 -> giveDie(gp, BonusDie.GOLD);
                    case 2 -> giveDie(gp, BonusDie.SILVER);
                    default -> giveItem(gp);
                }
            }, done);
            case UNLUCKY -> {
                gp.reds++;
                spinThen(gp, "Pech!", "<#7C3AED>", new String[]{"Gegenwind -3", "Würfel weg", "Sturz -5"}, pick -> {
                    switch (pick) {
                        case 0 -> moveBy(gp, -3);
                        case 1 -> {
                            if (gp.bonusDice.isEmpty()) {
                                game.broadcast(gp.tagName() + " <mut>hat keine Zusatzwürfel – stattdessen 2 Felder zurück.");
                                moveBy(gp, -2);
                            } else {
                                gp.bonusDice.clear();
                                game.broadcast(gp.tagName() + " <bad>verliert alle Zusatzwürfel.");
                            }
                        }
                        default -> moveBy(gp, -5);
                    }
                }, done);
            }
            case CHANCE -> chance(gp, done);
            case GHOST -> {
                GamePlayer leader = null;
                for (GamePlayer o : game.ranking()) {
                    if (o != gp && o.finishPlace == 0 && o.present()) {
                        leader = o;
                        break;
                    }
                }
                if (leader == null || remaining(leader) >= remaining(gp)) {
                    game.broadcast("<#C4B5FD>Geist: " + gp.tagName() + " <mut>ist schon vorne – 2 Felder Bonus.");
                    moveBy(gp, 2);
                } else swap(gp, leader, "<#C4B5FD>Der Geist <mut>tauscht " + gp.tagName() + " <mut>mit dem Führenden " + leader.tagName() + "<mut>!");
                later(done, 40);
            }
            case DRAGON -> {
                gp.dragons++;
                Location at = gp.location();
                if (at != null) {
                    at.getWorld().playSound(at, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 0.9f);
                    at.getWorld().spawnParticle(Particle.FLAME, at.clone().add(0, 2, 0), 60, 0.8, 1, 0.8, 0.05);
                }
                game.broadcast("<#DC2626>Drache! " + gp.tagName() + " <bad>wird 5 Felder zurückgepustet.");
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    moveBy(gp, -5);
                    later(done, 25);
                }, 30L);
            }
            case DUEL -> {
                List<GamePlayer> others = new ArrayList<>();
                for (GamePlayer o : game.players().values()) if (o != gp && o.present()) others.add(o);
                if (others.isEmpty()) {
                    later(done, 20);
                    return;
                }
                Player p = gp.player();
                if (gp.bot || p == null) {
                    game.duel(gp, others.get(game.random().nextInt(others.size())), () -> later(done, 10));
                    return;
                }
                Msg.title(p, "<#E879F9><b>⚔ Duell!", "<mut>Der Sieger bekommt einen Goldwürfel", 40);
                game.menus().pickPlayer(p, "Duell – wähle deinen Gegner", others, true, opp -> game.duel(gp, opp, () -> later(done, 10)));
            }
            default -> later(done, 15);
        }
    }

    private void chance(GamePlayer gp, Runnable done) {
        List<GamePlayer> all = new ArrayList<>();
        for (GamePlayer o : game.players().values()) if (o.present() && o.finishPlace == 0) all.add(o);
        if (all.size() < 2) {
            moveBy(gp, 2);
            later(done, 20);
            return;
        }
        GamePlayer a = all.get(game.random().nextInt(all.size())), b;
        do b = all.get(game.random().nextInt(all.size())); while (b == a);
        GamePlayer x = a, y = b;
        boolean swap = game.random().nextInt(100) < 60;
        for (Player o : game.audience()) {
            Msg.title(o, "<gradient:#FDE047:#F97316><b>CHANCE TIME!", x.tagName() + " <dim>↔ " + y.tagName(), 60);
            plugin.pack().playTo(o, o.getLocation(), "event.chance", Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.5f);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            if (swap) swap(x, y, "<gradient:#FDE047:#F97316><b>Chance Time!</b> " + x.tagName() + " <mut>und " + y.tagName() + " <mut>tauschen die Plätze!");
            else {
                y.bonusDice.addAll(x.bonusDice);
                int n = x.bonusDice.size();
                x.bonusDice.clear();
                if (n == 0) {
                    y.bonusDice.add(BonusDie.SILVER);
                    game.broadcast("<gradient:#FDE047:#F97316><b>Chance Time!</b> " + y.tagName() + " <mut>bekommt einen " + BonusDie.SILVER.display + "<mut>.");
                } else game.broadcast("<gradient:#FDE047:#F97316><b>Chance Time!</b> " + x.tagName() + " <mut>gibt " + y.tagName() + " <mut>alle " + n + " Zusatzwürfel.");
            }
            game.hud().sidebarAll();
            later(done, 40);
        }, 70L);
    }

    private void spinThen(GamePlayer gp, String title, String color, String[] names, java.util.function.IntConsumer apply, Runnable done) {
        int pick = game.random().nextInt(names.length);
        Events.spin(plugin, game, title, color, names, pick);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            game.broadcast(color + title + " <txt>" + names[pick] + " <dim>– " + gp.tagName());
            apply.accept(pick);
            game.hud().sidebarAll();
            later(done, 30);
        }, 60L);
    }

    void swap(GamePlayer a, GamePlayer b, String msg) {
        int fa = a.field, fb = b.field;
        game.placeOn(a, fb);
        game.placeOn(b, fa);
        a.teleport(game.standLocation(a));
        b.teleport(game.standLocation(b));
        game.broadcast(msg);
        for (Player o : game.audience()) o.playSound(o.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.1f);
        if (fb == goal) reachGoal(a);
        if (fa == goal) reachGoal(b);
    }

    void giveDie(GamePlayer gp, BonusDie die) {
        gp.bonusDice.add(die);
        game.broadcast(gp.tagName() + " <mut>bekommt einen " + die.label() + "<mut>.");
        game.hud().sidebarAll();
    }

    private void giveItem(GamePlayer gp) {
        if (gp.items.size() >= GamePlayer.MAX_ITEMS) {
            giveDie(gp, BonusDie.BRONZE);
            return;
        }
        PartyItem item = PartyItem.values()[game.random().nextInt(PartyItem.values().length)];
        gp.items.add(item);
        game.broadcast(gp.tagName() + " <mut>bekommt <ok>" + item.display + "<mut>.");
        Player p = gp.player();
        if (p != null) game.hud().boardHotbar(p, gp);
    }

    private void later(Runnable r, long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    private static void firework(Location at) {
        at.getWorld().spawn(at, Firework.class, f -> {
            FireworkMeta m = f.getFireworkMeta();
            m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(Color.fromRGB(0xFDE047), Color.WHITE, Color.fromRGB(0x111111)).withFlicker().build());
            m.setPower(1);
            f.setFireworkMeta(m);
            f.addScoreboardTag(Board.TAG);
        });
    }
}
