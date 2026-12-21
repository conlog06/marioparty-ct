package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.Set;

/** Ereignisfelder (Glücksrad) und Drachenfelder. */
final class Events {

    private static final String[] NAMES = {"Münzregen", "Pech gehabt", "Platztausch", "Spendabel", "Geschenk",
            "Sternensturm", "Rückenwind", "Robin Hood"};
    private static final String[] DRAGON = {"Feueratem", "Sternenraub", "Drachensteuer", "Münzschmelze", "Gnade"};

    private Events() {
    }

    /** Namen durchlaufen lassen (für alle sichtbar), dann pick anwenden */
    private static void spin(MarioParty plugin, Game game, String title, String color, String[] names, int pick) {
        for (int i = 0; i < 12; i++) {
            int idx = i == 11 ? pick : game.random().nextInt(names.length);
            int tick = i * 3 + (i > 8 ? (i - 8) * 4 : 0);
            boolean last = i == 11;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player o : game.audience()) {
                    de.crafterteam.marioparty.util.Msg.title(o, color + "<b>" + title + "</b> " + (last ? "<acc><b>" : "<txt>") + names[idx],
                            "", last ? 40 : 6);
                    plugin.pack().playTo(o, o.getLocation(), "event.spin", Sound.BLOCK_NOTE_BLOCK_COW_BELL, 0.4f, last ? 2f : 1.2f);
                }
            }, tick);
        }
    }

    static void run(MarioParty plugin, Game game, GamePlayer gp, Runnable done) {
        int pick = game.random().nextInt(NAMES.length);
        spin(plugin, game, "?", "<ok>", NAMES, pick);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            apply(game, gp, pick);
            Location l = gp.location();
            if (l != null) l.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, 1, 0), 25, 0.5, 0.8, 0.5, 0);
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
        }, 60L);
    }

    private static void apply(Game game, GamePlayer gp, int pick) {
        switch (pick) {
            case 0 -> {
                game.addCoins(gp, 10);
                game.broadcast("<ok>? <txt>Münzregen! " + gp.tagName() + " <mut>bekommt <coin>10 ●<mut>.");
            }
            case 1 -> {
                int lost = -game.addCoins(gp, -5);
                game.broadcast("<ok>? <txt>Pech gehabt! " + gp.tagName() + " <mut>verliert <coin>" + lost + " ●<mut>.");
            }
            case 2 -> game.withRandomOther(gp, other -> {
                int a = gp.field, b = other.field;
                game.placeOn(gp, b);
                game.placeOn(other, a);
                other.teleport(game.standLocation(other));
                gp.teleport(game.standLocation(gp));
                game.broadcast("<ok>? <txt>Platztausch! " + gp.tagName() + " <mut>und " + other.tagName() + " <mut>tauschen die Plätze.");
                for (Player p : game.audience()) p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
            });
            case 3 -> {
                int given = 0;
                for (GamePlayer o : game.players().values()) {
                    if (o == gp || gp.coins < 2) continue;
                    game.addCoins(gp, -2);
                    game.addCoins(o, 2);
                    given += 2;
                }
                game.broadcast("<ok>? <txt>Spendabel! " + gp.tagName() + " <mut>verschenkt <coin>" + given + " ●<mut> an alle.");
            }
            case 4 -> {
                if (gp.items.size() < GamePlayer.MAX_ITEMS) {
                    PartyItem item = PartyItem.values()[game.random().nextInt(PartyItem.values().length)];
                    gp.items.add(item);
                    game.broadcast("<ok>? <txt>Geschenk! " + gp.tagName() + " <mut>bekommt <ok>" + item.display + "<mut>.");
                    Player p = gp.player();
                    if (p != null) game.hud().boardHotbar(p, gp);
                } else {
                    game.addCoins(gp, 5);
                    game.broadcast("<ok>? <txt>Geschenk! " + gp.tagName() + " <mut>hat volle Taschen und bekommt <coin>5 ●<mut>.");
                }
            }
            case 5 -> {
                game.board().placeStar(Set.of());
                game.broadcast("<ok>? <txt>Sternensturm! <star>★ <mut>Der Stern ist an einen neuen Ort gezogen.");
            }
            case 6 -> {
                game.placeOn(gp, game.board().advance(gp.field, 3));
                gp.steps += 3;
                gp.teleport(game.standLocation(gp));
                game.broadcast("<ok>? <txt>Rückenwind! " + gp.tagName() + " <mut>rückt 3 Felder vor.");
            }
            default -> {
                GamePlayer leader = null;
                for (GamePlayer o : game.ranking()) {
                    if (o != gp && o.coins > 0) {
                        leader = o;
                        break;
                    }
                }
                if (leader == null) {
                    game.addCoins(gp, 5);
                    game.broadcast("<ok>? <txt>Robin Hood! " + gp.tagName() + " <mut>bekommt <coin>5 ●<mut>.");
                } else {
                    int amount = -game.addCoins(leader, -5);
                    game.addCoins(gp, amount);
                    game.broadcast("<ok>? <txt>Robin Hood! " + gp.tagName() + " <mut>nimmt " + leader.tagName()
                            + " <coin>" + amount + " ●<mut> ab.");
                }
            }
        }
    }

    /** Drachenfeld: der Drache taucht auf und schlägt zu */
    static void dragon(MarioParty plugin, Game game, GamePlayer gp, Runnable done) {
        Location at = gp.location();
        if (at == null) {
            done.run();
            return;
        }
        ItemDisplay head = at.getWorld().spawn(at.clone().add(0, 4, 0), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.DRAGON_HEAD));
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setTeleportDuration(10);
            d.addScoreboardTag(Board.TAG);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(4.5f), new AxisAngle4f()));
        });
        at.getWorld().playSound(at, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 0.9f);
        for (int i = 0; i < 6; i++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!head.isValid()) return;
                at.getWorld().spawnParticle(Particle.FLAME, at.clone().add(0, 2.5, 0), 40, 0.8, 1, 0.8, 0.05);
                at.getWorld().spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 3.5, 0), 10, 0.6, 0.6, 0.6, 0.02);
            }, i * 10L);
        }
        // Gnade ist selten
        int pick = game.random().nextInt(100) < 10 ? 4 : game.random().nextInt(4);
        spin(plugin, game, "Drache!", "<#DC2626>", DRAGON, pick);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            head.remove();
            if (game.state() != GameState.BOARD) return;
            switch (pick) {
                case 0 -> {
                    int lost = -game.addCoins(gp, -10);
                    game.broadcast("<#DC2626>Drache: <txt>Feueratem! " + gp.tagName() + " <mut>verliert <coin>" + lost + " ●<mut>.");
                }
                case 1 -> {
                    if (gp.stars > 0) {
                        gp.stars--;
                        game.broadcast("<#DC2626>Drache: <txt>Sternenraub! " + gp.tagName() + " <mut>verliert einen <star>★ Stern<mut>!");
                        game.board().placeStar(Set.of());
                    } else {
                        int lost = -game.addCoins(gp, -20);
                        game.broadcast("<#DC2626>Drache: <txt>Sternenraub! " + gp.tagName() + " <mut>hat keinen Stern – stattdessen <coin>-"
                                + lost + " ●<mut>.");
                    }
                }
                case 2 -> {
                    for (GamePlayer o : game.players().values()) game.addCoins(o, -5);
                    game.broadcast("<#DC2626>Drache: <txt>Drachensteuer! <mut>Alle zahlen <coin>5 ●<mut>.");
                }
                case 3 -> {
                    int lost = -game.addCoins(gp, -(gp.coins / 2));
                    game.broadcast("<#DC2626>Drache: <txt>Münzschmelze! " + gp.tagName() + " <mut>verliert die Hälfte: <coin>" + lost + " ●<mut>.");
                }
                default -> {
                    game.addCoins(gp, 10);
                    game.broadcast("<#DC2626>Drache: <txt>Gnade! <mut>Der Drache ist satt und schenkt " + gp.tagName() + " <coin>10 ●<mut>.");
                }
            }
            game.hud().sidebarAll();
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
        }, 65L);
    }
}
