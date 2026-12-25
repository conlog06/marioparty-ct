package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.BoardDef;
import de.crafterteam.marioparty.board.FieldType;
import de.crafterteam.marioparty.minigame.MinigameType;
import de.crafterteam.marioparty.util.Gui;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Alle Menüs – jedes mit eigenem Hintergrund aus dem Resourcepack. */
public final class Menus {

    private final MarioParty plugin;
    private final Game game;

    Menus(MarioParty plugin, Game game) {
        this.plugin = plugin;
        this.game = game;
    }

    private static void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
    }

    private static int[] centered(int count, int row) {
        int[] slots = new int[count];
        int start = row * 9 + (9 - Math.min(count, 9)) / 2;
        for (int i = 0; i < count; i++) slots[i] = start + i;
        return slots;
    }

    // ── Wartebereich ─────────────────────────────────────────────

    public void figure(Player p) {
        GamePlayer gp = game.player(p);
        if (gp == null || !game.state().lobby()) return;
        Gui g = new Gui(p, Gui.Texture.FIGURE, "<acc>Figur wählen");
        PlayerColor[] cs = PlayerColor.values();
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 22};
        for (int i = 0; i < cs.length; i++) {
            PlayerColor c = cs[i];
            GamePlayer owner = null;
            for (GamePlayer o : game.players().values()) if (o.color == c) owner = o;
            boolean mine = owner == gp, taken = owner != null && !mine;
            ItemStack it = Items.make(c.wool, null, c.tag() + "<b>" + c.display,
                    mine ? "<ok>✔ Deine Figur" : taken ? "<bad>Vergeben an " + owner.name : "<dim>» Klicken zum Wählen");
            if (mine) Items.glow(it, true);
            g.set(slots[i], it, taken ? null : pl -> {
                gp.color = game.freeColor(c);
                plugin.profiles().setFavoriteColor(pl.getUniqueId(), gp.color);
                game.hud().waitingHotbar(pl, gp);
                game.hud().dress(pl, gp);
                click(pl);
                Msg.send(pl, "<mut>Deine Figur: " + gp.color.tag() + gp.color.display);
                g.closeSilently(pl);
                game.hud().sidebarAll();
                plugin.tab().update(pl);
            });
        }
        g.fill().open(p);
    }

    public void boardVote(Player p) {
        if (!game.state().lobby()) return;
        Gui g = new Gui(p, Gui.Texture.VOTE, "<pri>Brett-Abstimmung");
        List<BoardDef> maps = plugin.boards().choices(game.id());
        int[] slots = maps.size() <= 5 ? centered(maps.size() * 2 - 1, 1) : centered(Math.min(9, maps.size()), 1);
        boolean spaced = maps.size() <= 5;
        for (int i = 0; i < maps.size() && i < 18; i++) {
            BoardDef m = maps.get(i);
            ItemStack it = Items.make(m.icon(), null, m.color() + "<b>" + m.display(),
                    m.custom() ? "<info>Eigene Map" : "<dim>Eingebautes Brett", "<mut>Stimmen: <txt>" + game.votes(m), "", "<dim>» Klicken zum Abstimmen");
            int slot = spaced ? slots[i * 2] : i < 9 ? 9 + i : 18 + (i - 9);
            g.set(slot, it, pl -> {
                click(pl);
                game.voteBoard(pl, m);
                g.closeSilently(pl);
            });
        }
        g.fill().open(p);
    }

    /** Minispielabstimmung: bis zu 3 Lieblings-Minigames wählen; die beliebtesten kommen im Spiel öfter dran */
    public void minigameVote(Player p, int page) {
        Gui g = new Gui(p, Gui.Texture.MGVOTE, "<txt>Minispielabstimmung");
        List<de.crafterteam.marioparty.minigame.MinigameType> top = game.topMinigames();
        int[] topSlots = {2, 3, 4, 5, 6};
        for (int i = 0; i < topSlots.length; i++) {
            if (i < top.size()) {
                var t = top.get(i);
                g.set(topSlots[i], Items.make(t.icon, null, "<acc><b>" + t.display, "<mut>Platz " + (i + 1) + " · <txt>" + game.mgVotes(t) + " Stimmen"), null);
            } else g.set(topSlots[i], Items.model(Items.make(Material.GRAY_DYE, null, "<dim>Noch frei", "<mut>Stimm für ein Minigame ab!"), "empty_slot"), null);
        }
        g.set(7, Items.model(Items.make(Material.PURPLE_DYE, null, "<#C084FC><b>Zufall",
                "<mut>Ab und zu kommt auch ein Minigame,", "<mut>das niemand gewählt hat."), "random_mg"), null);
        List<de.crafterteam.marioparty.minigame.MinigameType> all = new ArrayList<>();
        for (var t : de.crafterteam.marioparty.minigame.MinigameType.values()) if (t != de.crafterteam.marioparty.minigame.MinigameType.BOSS) all.add(t);
        int per = 27, pages = Math.max(1, (all.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(pages - 1, page));
        int max = plugin.getConfig().getInt("minigame-vote.max-votes", 3);
        for (int i = 0; i < per && pg * per + i < all.size(); i++) {
            var t = all.get(pg * per + i);
            boolean mine = game.mgVoted(p, t);
            List<String> lore = new ArrayList<>();
            lore.add("");
            for (String line : wrap(t.description, 38)) lore.add("<txt>" + line);
            lore.add("");
            lore.add("<mut>Steuerung: <txt>" + t.controls);
            lore.add(t.team ? "<ok>Auch als Team-Spiel" : "<bad>Teams sind verboten!");
            if (t.duel) lore.add("<#E879F9>Auch als Duell");
            lore.add("<mut>Stimmen: <txt>" + game.mgVotes(t));
            lore.add("");
            lore.add(mine ? "<acc>Linksklick <dim>» <txt>Stimme zurücknehmen" : "<acc>Linksklick <dim>» <txt>Minispiel wählen");
            ItemStack it = Items.make(t.icon, null, (mine ? "<ok>✔ " : "<acc>") + "<b>" + t.display, lore.toArray(String[]::new));
            if (mine) Items.glow(it, true);
            g.set(18 + i, it, pl -> {
                if (!game.state().lobby()) return;
                if (!game.toggleMgVote(pl, t)) {
                    Msg.send(pl, "<bad>Du hast schon " + max + " Stimmen vergeben – nimm erst eine zurück.");
                    pl.playSound(pl.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                    return;
                }
                click(pl);
                minigameVote(pl, pg);
            });
        }
        g.set(46, Items.model(Items.make(Material.ARROW, null, "<txt>« Zurück"), "next"), pg > 0 ? pl -> minigameVote(pl, pg - 1) : null);
        if (plugin.getConfig().getBoolean("partner-mode.enabled", true)) {
            boolean mine = game.partnerVoted(p);
            ItemStack pm = Items.make(Material.LEAD, null, "<#E879F9><b>Partner-Modus " + (mine ? "<ok>✔" : ""),
                    "<mut>Spielt in Zweierteams: Sterne/Münzen zählen", "<mut>zusammen, im Wettrennen reicht ein Partner im Ziel.",
                    "<mut>Stimmen: <txt>" + game.partnerVotes() + "<dim>/" + game.humans() + " <dim>(Mehrheit nötig)", "",
                    mine ? "<acc>Klick <dim>» <txt>Stimme zurücknehmen" : "<acc>Klick <dim>» <txt>dafür stimmen");
            if (mine) Items.glow(pm, true);
            g.set(47, pm, pl -> {
                if (!game.state().lobby()) return;
                game.togglePartnerVote(pl);
                click(pl);
                minigameVote(pl, pg);
            });
        }
        g.set(49, Items.make(Material.PAPER, null, "<txt>Seite " + (pg + 1) + "/" + pages,
                "<mut>Du kannst bis zu <txt>" + max + "<mut> Minigames wählen."), null);
        g.set(52, Items.model(Items.make(Material.ARROW, null, "<txt>Weiter »"), "next"), pg < pages - 1 ? pl -> minigameVote(pl, pg + 1) : null);
        g.fill().open(p);
    }

    private static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : text.split(" ")) {
            if (line.length() + w.length() + 1 > width && !line.isEmpty()) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(w);
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    /** Emotes über dem Kopf */
    public void emotes(Player p) {
        Gui g = new Gui(p, Gui.Texture.MINIGAME, "<#E879F9>Emotes");
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 22};
        for (int i = 0; i < Game.EMOTES.length && i < slots.length; i++) {
            int idx = i;
            g.set(slots[i], Items.make(Material.PAPER, null, Game.EMOTES[i], "<dim>» Klicken"), pl -> {
                pl.closeInventory();
                game.emote(pl, idx);
            });
        }
        g.fill().open(p);
    }

    /** Spielerklärung als Buch */
    public void rules(Player p) {
        boolean race = game.state().lobby() ? game.leadingIsRace() : game.race();
        List<String> pages = new ArrayList<>();
        if (race) {
            pages.add("<b>MC Party</b>\n\nDu trittst gegen andere Spieler an und ziehst mit dem Würfel über ein Spielbrett. "
                    + "Wer zuerst im <b>Ziel</b> ist, gewinnt!\n\nZwischen den Runden spielt ihr Minigames und erspielt euch bessere Würfel.");
            pages.add("<b>Minigames</b>\n\nViele verschiedene Minigames testen Geschick, Reaktion, Strategie und PvP.\n\n"
                    + "Die <b>besten 3</b> jedes Minigames bekommen einen zusätzlichen Würfel für ihren nächsten Wurf.");
            pages.add("<b>Würfel</b>\n\nJeder würfelt normal mit 1–6. Dazu kommen:\n\n"
                    + "<#B8860B>■</#B8860B> Goldwürfel (4–6)\n<gray>■</gray> Silberwürfel (2–5)\n<#A0522D>■</#A0522D> Bronzewürfel (1–3)\n\n"
                    + "Zusatzwürfel werden beim nächsten Wurf automatisch mitgewürfelt.");
            pages.add("<b>Spielbrett</b>\n\nDie Bretter unterscheiden sich in Länge und Aussehen. "
                    + "Ereignis-, Glücks- und Pechfelder werfen dich vor oder zurück, Chance Time tauscht Plätze, "
                    + "im Duell gibt es einen Goldwürfel.");
        } else {
            pages.add("<b>MC Party</b>\n\nWürfle dich übers Brett, sammle Münzen und kauf Sterne. "
                    + "Wer am Ende die meisten <b>Sterne</b> hat, gewinnt!");
            pages.add("<b>Minigames</b>\n\nNach jeder Runde gibt es ein Minigame. Je besser du abschneidest, desto mehr Münzen bekommst du.");
            pages.add("<b>Felder</b>\n\nBlau +3 Münzen, Rot −3, Ereignis, Glück, Pech, Chance Time, Shop, Duell, Geist und Drache.");
        }
        pages.add("<b>Tipps</b>\n\n• Ein schlechter Wurf lässt sich mit einem guten Minigame ausgleichen.\n"
                + "• Stimm in der Minispielabstimmung für deine Lieblingsspiele.\n• Hab Spaß – Glück kann alles drehen!");
        List<net.kyori.adventure.text.Component> comps = new ArrayList<>();
        for (String s : pages) comps.add(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<black>" + s));
        p.openBook(net.kyori.adventure.inventory.Book.book(Msg.mm("MC Party"), Msg.mm("CrafterTeam"), comps));
    }

    public void roundsVote(Player p) {
        if (!game.state().lobby()) return;
        Gui g = new Gui(p, Gui.Texture.VOTE, "<info>Rundenzahl");
        List<Integer> opts = plugin.getConfig().getIntegerList("rounds-options");
        int[] slots = centered(Math.max(1, opts.size() * 2 - 1), 1);
        for (int i = 0; i < opts.size(); i++) {
            int n = opts.get(i);
            ItemStack it = Items.make(Material.CLOCK, null, "<info><b>" + n + " Runden",
                    "<mut>Stimmen: <txt>" + game.votes(n), "<dim>ca. " + (n * 3) + " Minuten", "", "<dim>» Klicken zum Abstimmen");
            it.setAmount(Math.min(64, n));
            g.set(slots[i * 2], it, pl -> {
                click(pl);
                game.voteRounds(pl, n);
                g.closeSilently(pl);
            });
        }
        g.fill().open(p);
    }

    public void info(Player p) {
        Gui g = new Gui(p, Gui.Texture.INFO, "<ok>So geht's");
        int star = plugin.getConfig().getInt("star-cost", 20);
        g.set(10, Items.make(Material.QUARTZ_BLOCK, null, "<txt><b>Würfeln",
                "<mut>Bist du dran, klick mit dem Würfel.", "<mut>Du läufst 1–" + plugin.getConfig().getInt("dice-max", 10) + " Felder."), null);
        g.set(12, Items.model(Items.make(Material.NETHER_STAR, null, "<star><b>Sterne",
                "<mut>Lauf am Stern vorbei und kauf ihn", "<mut>für <coin>" + star + " Münzen<mut>. Wer am Ende die",
                "<mut>meisten Sterne hat, gewinnt!"), "star"), null);
        g.set(14, Items.model(Items.make(Material.GOLD_NUGGET, null, "<coin><b>Münzen",
                "<mut>Gibt's auf blauen Feldern und", "<mut>in den Minigames nach jeder Runde."), "coin"), null);
        g.set(16, Items.model(Items.make(Material.BUNDLE, null, "<ok><b>Items",
                "<mut>Im Shop kaufen, vor dem Würfeln", "<mut>benutzen (max. 3, eins pro Zug)."), "bag"), null);
        int slot = 28;
        for (FieldType t : FieldType.values()) {
            String desc = switch (t) {
                case START -> "Hier beginnt die Runde.";
                case BLUE -> "+3 Münzen (Endspurt: +6)";
                case RED -> "-3 Münzen (Endspurt: -6)";
                case EVENT -> "Zufälliges Ereignis";
                case SHOP -> "Items kaufen (auch beim Vorbeilaufen)";
                case DUEL -> "Fordere jemanden zum Duell heraus";
                case GHOST -> "Münzen oder einen Stern stehlen";
                case DRAGON -> "Der Drache schlägt zu …";
                case LUCKY -> "Glücksrad mit guten Überraschungen";
                case UNLUCKY -> "Pech: Münzen, Items oder Felder weg";
                case CHANCE -> "Chance Time: wer gibt wem was?";
            };
            g.set(slot++, Items.make(t.outer, null, "<b>" + t.label + " <txt>" + t.display, "<mut>" + desc), null);
        }
        g.set(40, Items.model(Items.make(Material.FIREWORK_ROCKET, null, "<acc><b>Minigames",
                "<mut>Nach jeder Runde: " + MinigameType.values().length + " verschiedene Spiele.",
                "<mut>Platz 1 bekommt die meisten Münzen."), "minigame"), null);
        g.fill().open(p);
    }

    // ── Brett ────────────────────────────────────────────────────

    public void bag(Player p) {
        GamePlayer gp = game.player(p);
        if (gp == null) return;
        Turn turn = game.turn();
        boolean usable = turn != null && turn.player() == gp && turn.canUseItem();
        Gui g = new Gui(p, Gui.Texture.BAG, "<ok>Item-Tasche");
        int[] slots = {11, 13, 15};
        for (int i = 0; i < GamePlayer.MAX_ITEMS; i++) {
            if (i >= gp.items.size()) {
                g.set(slots[i], Items.model(Items.make(Material.LIGHT_GRAY_STAINED_GLASS_PANE, null, "<dim>Leerer Platz"), "empty_slot"), null);
                continue;
            }
            PartyItem item = gp.items.get(i);
            ItemStack it = Items.model(Items.make(item.material, null, "<ok><b>" + item.display, "<mut>" + item.description, "",
                    usable ? "<acc>» Klicken zum Benutzen" : "<dim>Nur in deinem Zug vor dem Würfeln"), item.model);
            g.set(slots[i], it, usable ? pl -> {
                click(pl);
                g.closeSilently(pl);
                if (game.turn() != null) game.turn().useItem(item);
            } : null);
        }
        g.fill().open(p);
    }

    public void ranking(Player p) {
        if (game.state().lobby()) return;
        Gui g = new Gui(p, Gui.Texture.RANKING, "<star>Rangliste");
        List<GamePlayer> rank = game.ranking();
        int[] slots = centered(Math.min(rank.size(), 9), 1);
        for (int i = 0; i < rank.size() && i < slots.length; i++) {
            GamePlayer o = rank.get(i);
            List<String> lore = new ArrayList<>(List.of("<star>★ " + o.stars + " Sterne", "<coin>● " + o.coins + " Münzen",
                    "<mut>Feld " + (o.field + 1) + " · Items: " + o.items.size()));
            g.set(slots[i], head(o, "<dim>" + (i + 1) + ". " + o.tagName(), lore), null);
        }
        g.fill().open(p);
    }

    private static ItemStack head(GamePlayer o, String name, List<String> lore) {
        ItemStack it = Items.make(Material.PLAYER_HEAD, null, name, lore.toArray(String[]::new));
        if (it.getItemMeta() instanceof SkullMeta m) {
            Player op = o.player();
            if (op != null) m.setOwningPlayer(op);
            it.setItemMeta(m);
        }
        return it;
    }

    /** Shop beim Vorbeilaufen/Landen. done läuft genau einmal, wenn der Spieler weitergeht. */
    public void shop(Player p, GamePlayer gp, Runnable done) {
        Gui g = new Gui(p, Gui.Texture.SHOP, "<acc>Shop");
        int[] slots = {10, 11, 12, 14, 15, 16};
        PartyItem[] items = PartyItem.values();
        for (int i = 0; i < items.length && i < slots.length; i++) {
            PartyItem item = items[i];
            int price = game.price(item);
            boolean afford = gp.coins >= price, room = gp.items.size() < GamePlayer.MAX_ITEMS;
            ItemStack it = Items.model(Items.make(item.material, null, "<ok><b>" + item.display, "<mut>" + item.description, "",
                    "<mut>Preis: <coin>" + price + " ●" + (price < item.price ? " <dim><st>" + item.price + "</st> <ok>Ausverkauf!" : ""),
                    !room ? "<bad>Tasche voll" : afford ? "<acc>» Klicken zum Kaufen" : "<bad>Zu wenig Münzen"), item.model);
            g.set(slots[i], it, afford && room ? pl -> {
                if (gp.coins < price || gp.items.size() >= GamePlayer.MAX_ITEMS) return;
                game.addCoins(gp, -price);
                gp.items.add(item);
                pl.playSound(pl.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1.1f);
                Msg.broadcast(game.online(), gp.tagName() + " <mut>kauft <ok>" + item.display + "<mut>.");
                game.hud().boardHotbar(pl, gp);
                g.closeSilently(pl);
                done.run();
            } : null);
        }
        g.set(30, Items.model(Items.make(Material.GOLD_NUGGET, null, "<coin><b>" + gp.coins + " Münzen",
                "<mut>Items: " + gp.items.size() + "/" + GamePlayer.MAX_ITEMS), "coin"), null);
        g.set(32, Items.model(Items.make(Material.ARROW, null, "<txt><b>Weiterlaufen", "<dim>» Nichts kaufen"), "next"), pl -> {
            click(pl);
            g.closeSilently(pl);
            done.run();
        });
        g.onClose(pl -> done.run());
        g.fill().open(p);
    }

    /** Stern kaufen? answer(true/false) genau einmal */
    public void star(Player p, int cost, Consumer<Boolean> answer) {
        Gui g = new Gui(p, Gui.Texture.STAR, "<star>Stern kaufen?");
        g.set(11, Items.model(Items.make(Material.NETHER_STAR, null, "<star><b>Ja, Stern kaufen!",
                "<mut>Kostet <coin>" + cost + " Münzen"), "star"), pl -> {
            g.closeSilently(pl);
            answer.accept(true);
        });
        g.set(15, Items.model(Items.make(Material.BARRIER, null, "<bad><b>Nein danke", "<dim>» Weiterlaufen"), "no"), pl -> {
            click(pl);
            g.closeSilently(pl);
            answer.accept(false);
        });
        g.onClose(pl -> answer.accept(false));
        g.fill().open(p);
    }

    /** Spieler auswählen. forced: Schließen wählt zufällig. */
    public void pickPlayer(Player p, String title, List<GamePlayer> options, boolean forced, Consumer<GamePlayer> pick) {
        Gui g = new Gui(p, Gui.Texture.DUEL, "<#E879F9>" + title);
        int[] slots = centered(Math.min(options.size(), 7), 1);
        for (int i = 0; i < options.size() && i < slots.length; i++) {
            GamePlayer o = options.get(i);
            g.set(slots[i], head(o, o.tagName(), List.of("<star>★ " + o.stars + " <coin>● " + o.coins, "", "<dim>» Auswählen")), pl -> {
                click(pl);
                g.closeSilently(pl);
                pick.accept(o);
            });
        }
        if (forced) g.onClose(pl -> pick.accept(options.get(game.random().nextInt(options.size()))));
        g.fill().open(p);
        if (forced) org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.getOpenInventory().getTopInventory().getHolder() == g) p.closeInventory();
        }, 20L * 15);
    }

    /** Abzweigung: 0 = Hauptweg, 1 = Abkürzung (Schließen = Hauptweg) */
    public void branch(Player p, int distMain, int distShort, IntConsumer pick) {
        Gui g = new Gui(p, Gui.Texture.BRANCH, "<acc>Abzweigung");
        String sm = distMain == Integer.MAX_VALUE ? "?" : String.valueOf(distMain);
        String ss = distShort == Integer.MAX_VALUE ? "?" : String.valueOf(distShort);
        g.set(11, Items.model(Items.make(Material.OAK_SIGN, null, "<ok><b>Hauptweg", "<mut>Sicher – mehr blaue Felder",
                "<star>★ <mut>in <txt>" + sm + " <mut>Feldern", "", "<dim>» Klicken"), "path_main"), pl -> {
            click(pl);
            g.closeSilently(pl);
            pick.accept(0);
        });
        g.set(15, Items.model(Items.make(Material.DARK_OAK_SIGN, null, "<bad><b>Abkürzung", "<mut>Schneller – aber Drachen & Geister!",
                "<star>★ <mut>in <txt>" + ss + " <mut>Feldern", "", "<dim>» Klicken"), "path_short"), pl -> {
            click(pl);
            g.closeSilently(pl);
            pick.accept(1);
        });
        g.onClose(pl -> pick.accept(0));
        g.fill().open(p);
    }

    /** Geisterfeld: 1 = Münzen, 2 = Stern, 0 = nichts */
    public void ghost(Player p, boolean canStar, int starPrice, IntConsumer pick) {
        Gui g = new Gui(p, Gui.Texture.GHOST, "<#C4B5FD>Der Geist hilft dir");
        g.set(11, Items.model(Items.make(Material.GOLD_NUGGET, null, "<coin><b>Münzen stehlen", "<mut>Gratis: 5–15 Münzen von jemandem",
                "", "<dim>» Klicken"), "coin"), pl -> {
            click(pl);
            g.closeSilently(pl);
            pick.accept(1);
        });
        g.set(15, Items.model(Items.make(Material.NETHER_STAR, null, "<star><b>Stern stehlen", "<mut>Kostet <coin>" + starPrice + " Münzen",
                canStar ? "<dim>» Klicken" : "<bad>Nicht genug Münzen / niemand hat Sterne"), "star"), canStar ? pl -> {
            click(pl);
            g.closeSilently(pl);
            pick.accept(2);
        } : null);
        g.onClose(pl -> pick.accept(1));
        g.fill().open(p);
    }

    /** Goldener Würfel: Augenzahl wählen */
    public void goldenDice(Player p, IntConsumer pick) {
        Gui g = new Gui(p, Gui.Texture.DICE, "<acc>Goldener Würfel");
        int max = Math.min(10, Math.max(2, plugin.getConfig().getInt("dice-max", 10)));
        for (int n = 1; n <= max; n++) {
            int v = n;
            ItemStack it = Items.model(Items.make(Material.GOLD_BLOCK, null, "<acc><b>" + n, "<dim>» " + n + " Felder laufen"), "item_golden_dice");
            it.setAmount(n);
            g.set(n <= 5 ? 10 + n : 14 + n, it, pl -> {
                click(pl);
                g.closeSilently(pl);
                pick.accept(v);
            });
        }
        g.fill().open(p);
    }
}
