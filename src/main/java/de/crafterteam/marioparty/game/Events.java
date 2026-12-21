package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Set;

/** Ereignisfelder: kleine Glücksrad-Animation, dann ein zufälliges Ereignis. */
final class Events {

    private static final String[] NAMES = {"Münzregen", "Pech gehabt", "Platztausch", "Spendabel", "Geschenk",
            "Sternensturm", "Rückenwind", "Robin Hood"};

    private Events() {
    }

    static void run(MarioParty plugin, Game game, GamePlayer gp, Runnable done) {
        Player p = gp.player();
        if (p == null) {
            done.run();
            return;
        }
        int pick = game.random().nextInt(NAMES.length);
        // "Glücksrad": Namen durchlaufen lassen
        for (int i = 0; i < 12; i++) {
            int idx = i == 11 ? pick : game.random().nextInt(NAMES.length);
            int tick = i * 3 + (i > 8 ? (i - 8) * 4 : 0);
            boolean last = i == 11;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                Msg.title(p, "<ok><b>?</b> " + (last ? "<acc><b>" : "<txt>") + NAMES[idx], "<mut>Ereignisfeld", last ? 40 : 6);
                plugin.pack().playTo(p, p.getLocation(), "event.spin", Sound.BLOCK_NOTE_BLOCK_COW_BELL, 0.6f, last ? 2f : 1.2f);
            }, tick);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (game.state() != GameState.BOARD) return;
            apply(plugin, game, gp, pick);
            p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 25, 0.5, 0.8, 0.5, 0);
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
        }, 60L);
    }

    private static void apply(MarioParty plugin, Game game, GamePlayer gp, int pick) {
        List<Player> all = game.online();
        switch (pick) {
            case 0 -> {
                game.addCoins(gp, 10);
                Msg.broadcast(all, "<ok>? <txt>Münzregen! " + gp.tagName() + " <mut>bekommt <coin>10 ●<mut>.");
            }
            case 1 -> {
                int lost = -game.addCoins(gp, -5);
                Msg.broadcast(all, "<ok>? <txt>Pech gehabt! " + gp.tagName() + " <mut>verliert <coin>" + lost + " ●<mut>.");
            }
            case 2 -> game.withRandomOther(gp, other -> {
                int a = gp.field, b = other.field;
                game.placeOn(gp, b);
                game.placeOn(other, a);
                Player op = other.player();
                if (op != null) op.teleport(game.standLocation(other));
                Player me = gp.player();
                if (me != null) me.teleport(game.standLocation(gp));
                Msg.broadcast(all, "<ok>? <txt>Platztausch! " + gp.tagName() + " <mut>und " + other.tagName() + " <mut>tauschen die Plätze.");
                for (Player p : all) p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
            });
            case 3 -> {
                int given = 0;
                for (GamePlayer o : game.players().values()) {
                    if (o == gp || gp.coins < 2) continue;
                    game.addCoins(gp, -2);
                    game.addCoins(o, 2);
                    given += 2;
                }
                Msg.broadcast(all, "<ok>? <txt>Spendabel! " + gp.tagName() + " <mut>verschenkt <coin>" + given + " ●<mut> an alle.");
            }
            case 4 -> {
                if (gp.items.size() < GamePlayer.MAX_ITEMS) {
                    PartyItem item = PartyItem.values()[game.random().nextInt(PartyItem.values().length)];
                    gp.items.add(item);
                    Msg.broadcast(all, "<ok>? <txt>Geschenk! " + gp.tagName() + " <mut>bekommt <ok>" + item.display + "<mut>.");
                    Player p = gp.player();
                    if (p != null) game.hud().boardHotbar(p, gp);
                } else {
                    game.addCoins(gp, 5);
                    Msg.broadcast(all, "<ok>? <txt>Geschenk! " + gp.tagName() + " <mut>hat volle Taschen und bekommt <coin>5 ●<mut>.");
                }
            }
            case 5 -> {
                game.board().placeStar(Set.of());
                Msg.broadcast(all, "<ok>? <txt>Sternensturm! <star>★ <mut>Der Stern ist an einen neuen Ort gezogen.");
            }
            case 6 -> {
                game.placeOn(gp, gp.field + 3);
                gp.steps += 3;
                Player me = gp.player();
                if (me != null) me.teleport(game.standLocation(gp));
                Msg.broadcast(all, "<ok>? <txt>Rückenwind! " + gp.tagName() + " <mut>rückt 3 Felder vor.");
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
                    Msg.broadcast(all, "<ok>? <txt>Robin Hood! " + gp.tagName() + " <mut>bekommt <coin>5 ●<mut>.");
                } else {
                    int amount = -game.addCoins(leader, -5);
                    game.addCoins(gp, amount);
                    Msg.broadcast(all, "<ok>? <txt>Robin Hood! " + gp.tagName() + " <mut>nimmt " + leader.tagName()
                            + " <coin>" + amount + " ●<mut> ab.");
                }
            }
        }
    }
}
