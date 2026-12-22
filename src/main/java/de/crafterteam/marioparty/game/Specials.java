package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.board.CustomBoard;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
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
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Glücks-, Pech- und Chance-Time-Felder, versteckte Blöcke und Brett-Ereignisse. */
final class Specials {

    private Specials() {
    }

    // ── Glücksfeld ───────────────────────────────────────────────

    private static final String[] LUCKY = {"Münzsack", "Gratis-Item", "Goldregen", "Doppelwürfel", "Sternrabatt"};

    static void lucky(MarioParty plugin, Game game, GamePlayer gp, Runnable done) {
        int pick = game.random().nextInt(LUCKY.length);
        Events.spin(plugin, game, "Glück!", "<#F9A8D4>", LUCKY, pick);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            String tag = "<#F9A8D4>Glück: <txt>";
            switch (pick) {
                case 0 -> {
                    int n = 8 + game.random().nextInt(8);
                    game.addCoins(gp, n);
                    game.broadcast(tag + "Münzsack! " + gp.tagName() + " <mut>bekommt <coin>" + n + " ●<mut>.");
                }
                case 1 -> giveItem(game, gp, tag + "Gratis-Item! ");
                case 2 -> {
                    for (GamePlayer o : game.players().values()) game.addCoins(o, o == gp ? 6 : 2);
                    game.broadcast(tag + "Goldregen! <mut>Alle bekommen <coin>2 ●<mut>, " + gp.tagName() + " <coin>6 ●<mut>.");
                }
                case 3 -> {
                    gp.nextDice = 2;
                    game.broadcast(tag + "Doppelwürfel! " + gp.tagName() + " <mut>würfelt nächsten Zug mit zwei Würfeln.");
                }
                default -> {
                    gp.starDiscount = true;
                    game.broadcast(tag + "Sternrabatt! " + gp.tagName() + " <mut>bekommt den nächsten <star>★ Stern<mut> zum halben Preis.");
                }
            }
            sparkle(gp, Particle.HEART);
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
        }, 60L);
    }

    // ── Pechfeld ─────────────────────────────────────────────────

    private static final String[] UNLUCKY = {"Loch in der Tasche", "Item verloren", "Spende an den Letzten", "Zurück!", "Blitz"};

    static void unlucky(MarioParty plugin, Game game, GamePlayer gp, Runnable done) {
        int pick = game.random().nextInt(UNLUCKY.length);
        Events.spin(plugin, game, "Pech!", "<#7C3AED>", UNLUCKY, pick);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            String tag = "<#A78BFA>Pech: <txt>";
            switch (pick) {
                case 0 -> {
                    int lost = -game.addCoins(gp, -(6 + game.random().nextInt(6)));
                    game.broadcast(tag + "Loch in der Tasche! " + gp.tagName() + " <mut>verliert <coin>" + lost + " ●<mut>.");
                }
                case 1 -> {
                    if (gp.items.isEmpty()) {
                        int lost = -game.addCoins(gp, -5);
                        game.broadcast(tag + "Item verloren! " + gp.tagName() + " <mut>hat keins – <coin>-" + lost + " ●<mut>.");
                    } else {
                        PartyItem it = gp.items.remove(game.random().nextInt(gp.items.size()));
                        game.broadcast(tag + "Item verloren! " + gp.tagName() + " <mut>verliert <bad>" + it.display + "<mut>.");
                        Player p = gp.player();
                        if (p != null) game.hud().boardHotbar(p, gp);
                    }
                }
                case 2 -> {
                    List<GamePlayer> rank = game.ranking();
                    GamePlayer last = rank.get(rank.size() - 1);
                    if (last == gp && rank.size() > 1) last = rank.get(rank.size() - 2);
                    int amount = -game.addCoins(gp, -8);
                    game.addCoins(last, amount);
                    game.broadcast(tag + "Spende! " + gp.tagName() + " <mut>gibt " + last.tagName() + " <coin>" + amount + " ●<mut>.");
                }
                case 3 -> {
                    int back = gp.field;
                    for (int i = 0; i < 3; i++) back = game.board().back(back);
                    game.placeOn(gp, back);
                    gp.teleport(game.standLocation(gp));
                    game.broadcast(tag + "Zurück! " + gp.tagName() + " <mut>muss 3 Felder zurück.");
                }
                default -> {
                    Location l = gp.location();
                    if (l != null) l.getWorld().strikeLightningEffect(l);
                    int lost = -game.addCoins(gp, -(gp.coins / 4));
                    game.broadcast(tag + "Blitz! " + gp.tagName() + " <mut>verliert ein Viertel: <coin>" + lost + " ●<mut>.");
                }
            }
            sparkle(gp, Particle.SMOKE);
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
        }, 60L);
    }

    // ── Chance Time ──────────────────────────────────────────────

    private static final String[] CHANCE = {"10 ●", "20 ●", "1 ★", "Münzen tauschen", "Sterne tauschen"};

    static void chance(MarioParty plugin, Game game, GamePlayer gp, Runnable done) {
        List<GamePlayer> all = new ArrayList<>();
        for (GamePlayer o : game.players().values()) if (o.present()) all.add(o);
        if (all.size() < 2) {
            game.addCoins(gp, 10);
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
            return;
        }
        GamePlayer a = all.get(game.random().nextInt(all.size()));
        GamePlayer b;
        do b = all.get(game.random().nextInt(all.size())); while (b == a);
        int action = game.random().nextInt(100) < 12 ? 2 : game.random().nextInt(CHANCE.length);
        GamePlayer giver = a, taker = b;
        for (Player o : game.audience()) {
            Msg.title(o, "<gradient:#FDE047:#F97316><b>CHANCE TIME!", "<mut>Wer gibt wem was?", 40);
            plugin.pack().playTo(o, o.getLocation(), "event.chance", Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.5f);
        }
        String[] names = new String[all.size()];
        for (int i = 0; i < all.size(); i++) names[i] = all.get(i).tagName();
        // drei Walzen nacheinander anhalten
        int steps = 36;
        for (int i = 0; i < steps; i++) {
            int step = i;
            long at = 40 + i * 3L + (i > 28 ? (i - 28) * 3L : 0);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                String r1 = step >= 12 ? giver.tagName() : names[game.random().nextInt(names.length)];
                String r2 = step >= 24 ? taker.tagName() : names[game.random().nextInt(names.length)];
                String r3 = step == steps - 1 ? "<acc><b>" + CHANCE[action] : "<txt>" + CHANCE[game.random().nextInt(CHANCE.length)];
                for (Player o : game.audience()) {
                    Msg.title(o, r1 + " <dim>→ " + r2, r3, step == steps - 1 ? 50 : 6);
                    o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_COW_BELL, 0.4f,
                            step == 11 || step == 23 || step == steps - 1 ? 2f : 1.2f);
                }
            }, at);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            String tag = "<gradient:#FDE047:#F97316><b>Chance Time!</b> ";
            switch (action) {
                case 0, 1 -> {
                    int n = -game.addCoins(giver, action == 0 ? -10 : -20);
                    game.addCoins(taker, n);
                    game.broadcast(tag + giver.tagName() + " <mut>gibt " + taker.tagName() + " <coin>" + n + " ●<mut>.");
                }
                case 2 -> {
                    if (giver.stars > 0) {
                        giver.stars--;
                        game.giveStar(taker, "bekommt einen Stern von " + giver.name + "!");
                    } else {
                        int n = -game.addCoins(giver, -20);
                        game.addCoins(taker, n);
                        game.broadcast(tag + giver.tagName() + " <mut>hat keinen Stern – gibt stattdessen <coin>" + n + " ●<mut>.");
                    }
                }
                case 3 -> {
                    int c = giver.coins;
                    giver.coins = taker.coins;
                    taker.coins = c;
                    game.broadcast(tag + giver.tagName() + " <mut>und " + taker.tagName() + " <mut>tauschen ihre Münzen!");
                }
                default -> {
                    int s = giver.stars;
                    giver.stars = taker.stars;
                    taker.stars = s;
                    game.broadcast(tag + giver.tagName() + " <mut>und " + taker.tagName() + " <mut>tauschen ihre <star>Sterne<mut>!");
                }
            }
            game.hud().sidebarAll();
            for (Player o : game.audience()) o.playSound(o.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
            Bukkit.getScheduler().runTaskLater(plugin, done, 40L);
        }, 40 + steps * 3L + 30);
    }

    // ── Versteckter Block ────────────────────────────────────────

    /** @return true, wenn ein versteckter Block erschienen ist (done läuft danach) */
    static boolean hiddenBlock(MarioParty plugin, Game game, GamePlayer gp, Runnable done) {
        double chance = plugin.getConfig().getDouble("hidden-block.chance", 0.07);
        if (game.random().nextDouble() >= chance) return false;
        Location base = gp.location();
        if (base == null) return false;
        int r = game.random().nextInt(100);
        int starW = plugin.getConfig().getInt("hidden-block.star-percent", 10);
        int itemW = plugin.getConfig().getInt("hidden-block.item-percent", 30);
        int kind = r < starW ? 2 : r < starW + itemW ? 1 : 0;
        Location at = base.clone().add(-0.4, 2.6, -0.4);
        at.setYaw(0);
        at.setPitch(0);
        BlockDisplay block = at.getWorld().spawn(at.clone().add(0, -1.2, 0), BlockDisplay.class, d -> {
            d.setBlock(Material.YELLOW_GLAZED_TERRACOTTA.createBlockData());
            d.setTeleportDuration(5);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.YELLOW);
            d.addScoreboardTag(Board.TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.8f), new AxisAngle4f()));
        });
        TextDisplay mark = at.getWorld().spawn(at.clone().add(0.4, 1.1, 0.4), TextDisplay.class, t -> {
            t.text(Msg.mm("<#FDE047><b>?"));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.addScoreboardTag(Board.TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.4f), new AxisAngle4f()));
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> block.teleport(at), 2L);
        for (Player o : game.audience()) plugin.pack().playTo(o, base, "board.hidden", Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.8f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            block.remove();
            mark.remove();
            if (game.state() != GameState.BOARD) return;
            at.getWorld().spawnParticle(Particle.WAX_ON, at.clone().add(0.4, 0.4, 0.4), 30, 0.4, 0.4, 0.4, 0.2);
            if (game.race()) {
                game.broadcast("<#FDE047>Versteckter Block! " + gp.tagName() + " <mut>findet etwas!");
                if (kind == 1) giveItem(game, gp, "<#FDE047>Versteckter Block! ");
                else game.raceInfo().giveDie(gp, kind == 2 ? BonusDie.GOLD : BonusDie.SILVER);
                gp.hiddenBlocks++;
                Bukkit.getScheduler().runTaskLater(plugin, done, 35L);
                return;
            }
            switch (kind) {
                case 2 -> {
                    game.broadcast("<#FDE047>Versteckter Block! " + gp.tagName() + " <mut>findet einen <star>★ Stern<mut>!");
                    game.giveStar(gp, "aus einem versteckten Block!");
                }
                case 1 -> giveItem(game, gp, "<#FDE047>Versteckter Block! ");
                default -> {
                    int n = 10 + game.random().nextInt(11);
                    game.addCoins(gp, n);
                    game.broadcast("<#FDE047>Versteckter Block! " + gp.tagName() + " <mut>findet <coin>" + n + " ●<mut>.");
                }
            }
            gp.hiddenBlocks++;
            Bukkit.getScheduler().runTaskLater(plugin, done, 35L);
        }, 35L);
        return true;
    }

    // ── Brett-Ereignisse (zu Rundenbeginn) ───────────────────────

    enum BoardEvent {
        COIN_RAIN("Münzregen", "Es regnet Münzen – alle bekommen 5 ●."),
        SALE("Ausverkauf", "Diese Runde kostet alles im Shop die Hälfte."),
        LUCKY_ROUND("Glücksrunde", "Blaue Felder geben diese Runde doppelt."),
        LAVA("Lavarunde", "Rote Felder kosten diese Runde doppelt."),
        TAX("Sturm", "Der Spitzenreiter verliert Münzen an den Letzten."),
        SHUFFLE("Erdrutsch", "Zwei Spieler tauschen die Plätze."),
        STAR_MOVE("Sternschnuppe", "Der Stern zieht weiter."),
        STAR_SALE("Sternenfest", "Sterne kosten diese Runde 5 ● weniger."),
        TAILWIND("Rückenwind", "Alle rücken 2 Felder vor."),
        HEADWIND("Gegenwind", "Der Führende muss 3 Felder zurück."),
        DICE_RAIN("Würfelregen", "Alle bekommen einen Bronzewürfel.");

        final String display, text;

        BoardEvent(String display, String text) {
            this.display = display;
            this.text = text;
        }
    }

    /** Welche Ereignisse auf welchem Brett vorkommen */
    private static List<BoardEvent> pool(MarioParty plugin, Game game) {
        String id = game.board().def().id().toLowerCase(Locale.ROOT);
        CustomBoard cb = plugin.boards().custom(id);
        List<BoardEvent> out = new ArrayList<>();
        if (game.race()) return new ArrayList<>(List.of(BoardEvent.TAILWIND, BoardEvent.HEADWIND, BoardEvent.DICE_RAIN, BoardEvent.SHUFFLE));
        if (cb != null && !cb.events.isEmpty()) {
            for (String s : cb.events) {
                try {
                    out.add(BoardEvent.valueOf(s.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                }
            }
            if (!out.isEmpty()) return out;
        }
        switch (id) {
            case "pilzwald" -> out.addAll(List.of(BoardEvent.COIN_RAIN, BoardEvent.LUCKY_ROUND, BoardEvent.SALE));
            case "wueste" -> out.addAll(List.of(BoardEvent.TAX, BoardEvent.SHUFFLE, BoardEvent.STAR_MOVE));
            case "eisgipfel" -> out.addAll(List.of(BoardEvent.SHUFFLE, BoardEvent.STAR_SALE, BoardEvent.COIN_RAIN));
            case "vulkan" -> out.addAll(List.of(BoardEvent.LAVA, BoardEvent.TAX, BoardEvent.STAR_MOVE));
            case "geisterschloss" -> out.addAll(List.of(BoardEvent.STAR_MOVE, BoardEvent.SHUFFLE, BoardEvent.TAX));
            case "stadt" -> out.addAll(List.of(BoardEvent.SALE, BoardEvent.STAR_SALE, BoardEvent.LUCKY_ROUND));
            default -> out.addAll(List.of(BoardEvent.values()));
        }
        return out;
    }

    /** Zu Rundenbeginn evtl. ein Brett-Ereignis auslösen. @return true = läuft, done danach */
    static boolean boardEvent(MarioParty plugin, Game game, Runnable done) {
        if (game.round() < 2 || game.random().nextDouble() >= plugin.getConfig().getDouble("board-events.chance", 0.3)) return false;
        List<BoardEvent> pool = pool(plugin, game);
        if (pool.isEmpty()) return false;
        BoardEvent e = pool.get(game.random().nextInt(pool.size()));
        String head = game.board().color() + "<b>" + game.board().display() + ":</b> ";
        for (Player o : game.audience()) {
            Msg.title(o, game.board().color() + "<b>" + e.display + "!", "<mut>" + e.text, 60);
            plugin.pack().playTo(o, o.getLocation(), "event.board", Sound.ENTITY_EVOKER_PREPARE_SUMMON, 0.6f, 1.2f);
        }
        game.broadcast(head + "<txt>" + e.display + " <dim>– <mut>" + e.text);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            switch (e) {
                case COIN_RAIN -> {
                    for (GamePlayer o : game.players().values()) {
                        game.addCoins(o, 5);
                        Location l = o.location();
                        if (l != null) l.getWorld().spawnParticle(Particle.WAX_ON, l.clone().add(0, 3, 0), 20, 0.6, 0.4, 0.6, 0.1);
                    }
                }
                case SALE -> game.roundMods().sale = true;
                case LUCKY_ROUND -> game.roundMods().blue = 2;
                case LAVA -> game.roundMods().red = 2;
                case STAR_SALE -> game.roundMods().starDiscount = 5;
                case STAR_MOVE -> game.board().placeStar(Set.of());
                case TAILWIND -> {
                    for (GamePlayer o : new ArrayList<>(game.players().values())) if (o.finishPlace == 0) game.raceInfo().moveBy(o, 2);
                }
                case HEADWIND -> {
                    for (GamePlayer o : game.ranking()) {
                        if (o.finishPlace > 0) continue;
                        game.broadcast(o.tagName() + " <mut>kämpft gegen den Wind.");
                        game.raceInfo().moveBy(o, -3);
                        break;
                    }
                }
                case DICE_RAIN -> {
                    for (GamePlayer o : game.players().values()) if (o.finishPlace == 0) o.bonusDice.add(BonusDie.BRONZE);
                }
                case TAX -> {
                    List<GamePlayer> rank = game.ranking();
                    if (rank.size() > 1) {
                        GamePlayer top = rank.get(0), last = rank.get(rank.size() - 1);
                        int n = -game.addCoins(top, -10);
                        game.addCoins(last, n);
                        game.broadcast("<mut>" + top.tagName() + " <mut>verliert <coin>" + n + " ●<mut> an " + last.tagName() + "<mut>.");
                    }
                }
                case SHUFFLE -> {
                    List<GamePlayer> list = new ArrayList<>(game.players().values());
                    if (list.size() > 1) {
                        GamePlayer x = list.get(game.random().nextInt(list.size())), y;
                        do y = list.get(game.random().nextInt(list.size())); while (y == x);
                        int fx = x.field, fy = y.field;
                        game.placeOn(x, fy);
                        game.placeOn(y, fx);
                        x.teleport(game.standLocation(x));
                        y.teleport(game.standLocation(y));
                        game.broadcast(x.tagName() + " <mut>und " + y.tagName() + " <mut>tauschen die Plätze.");
                        for (Player o : game.audience()) o.playSound(o.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1f);
                    }
                }
            }
            game.hud().sidebarAll();
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
        }, 50L);
        return true;
    }

    // ── Hilfen ───────────────────────────────────────────────────

    private static void giveItem(Game game, GamePlayer gp, String tag) {
        if (gp.items.size() < GamePlayer.MAX_ITEMS) {
            PartyItem item = PartyItem.values()[game.random().nextInt(PartyItem.values().length)];
            gp.items.add(item);
            game.broadcast(tag + gp.tagName() + " <mut>bekommt <ok>" + item.display + "<mut>.");
            Player p = gp.player();
            if (p != null) game.hud().boardHotbar(p, gp);
        } else {
            game.addCoins(gp, 8);
            game.broadcast(tag + gp.tagName() + " <mut>hat volle Taschen und bekommt <coin>8 ●<mut>.");
        }
    }

    private static void sparkle(GamePlayer gp, Particle particle) {
        Location l = gp.location();
        if (l != null) l.getWorld().spawnParticle(particle, l.clone().add(0, 1.6, 0), 12, 0.5, 0.5, 0.5, 0);
    }
}
