package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.util.Sidebar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Hotbars, Rüstung in Figurfarbe, Seitenleiste und schwebende Texte. */
public final class Hud {

    private final MarioParty plugin;
    private final Game game;

    Hud(MarioParty plugin, Game game) {
        this.plugin = plugin;
        this.game = game;
    }

    /** Spieler komplett zurücksetzen (Inventar, Effekte, Leben, Modus). */
    public static void reset(Player p, GameMode mode) {
        p.getInventory().clear();
        p.getInventory().setArmorContents(null);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setExp(0);
        p.setLevel(0);
        p.setVelocity(new Vector());
        p.setGameMode(mode);
        p.setAllowFlight(false);
        p.setFlying(false);
        p.setGlowing(false);
        p.setInvisible(false);
        p.setCollidable(false);
    }

    public void waitingHotbar(Player p, GamePlayer gp) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        // Aufbau wie MC Party: Minispielabstimmung, Spielerklärung, …, Kosmetik, Verlassen
        inv.setItem(0, Items.model(Items.make(Material.NOTE_BLOCK, "mgvote", "<acc><b>Minispielabstimmung",
                "<mut>Welche Minigames willst du spielen?", "", "<dim>» Rechtsklick"), "controller"));
        inv.setItem(1, Items.model(Items.make(Material.WRITTEN_BOOK, "rules", "<#E879F9><b>Spielerklärung",
                "<mut>So funktioniert MC Party", "", "<dim>» Rechtsklick"), "info"));
        inv.setItem(2, Items.model(Items.make(Material.FILLED_MAP, "vote_board", "<pri><b>Map-Abstimmung",
                "<mut>Auf welchem Brett wird gespielt?", "", "<dim>» Rechtsklick"), "vote_board"));
        inv.setItem(3, armor(Items.model(Items.make(Material.LEATHER_CHESTPLATE, "figure", "<acc><b>Figur wählen",
                "<mut>Deine Farbe auf dem Brett", "", "<dim>» Rechtsklick"), "figure"), gp == null ? null : gp.color));
        inv.setItem(4, Items.make(Material.CHEST, "cosmetics", "<ok><b>Kosmetik",
                "<mut>Hüte, Spuren, Würfel, Siegestänze", "", "<dim>» Rechtsklick"));
        inv.setItem(5, Items.model(Items.make(Material.PLAYER_HEAD, "profile", "<pri><b>Profil",
                "<mut>Level, Erfolge, Saison, Statistiken", "", "<dim>» Rechtsklick"), "profile"));
        if (!game.leadingIsRace())
            inv.setItem(6, Items.model(Items.make(Material.CLOCK, "vote_rounds", "<info><b>Rundenzahl",
                    "<mut>Wie viele Runden?", "", "<dim>» Rechtsklick"), "vote_rounds"));
        inv.setItem(7, plugin.mapPreview().item(game.leadingBoard(), "<mut>" + game.leadingFields() + " Felder · "
                + (game.leadingIsRace() ? "Wettrennen" : "Sterne")));
        if (plugin.network().lobbyConfigured())
            inv.setItem(8, Items.model(Items.make(Material.BARRIER, "leave", "<bad><b>Verlassen", "<mut>Zurück zur Lobby", "", "<dim>» Rechtsklick"), "no"));
        plugin.pack().apply(p);
    }

    public void boardHotbar(Player p, GamePlayer gp) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(0, Items.model(Items.make(Material.QUARTZ_BLOCK, "dice", "<txt><b>Würfel",
                "<mut>Wenn du dran bist: würfeln", "", "<dim>» Rechtsklick"), "dice"));
        inv.setItem(1, Items.model(Items.make(Material.BUNDLE, "bag", "<ok><b>Item-Tasche",
                "<mut>Deine Items (" + gp.items.size() + "/" + GamePlayer.MAX_ITEMS + ")", "", "<dim>» Rechtsklick"), "bag"));
        inv.setItem(2, Items.model(Items.make(Material.GOLD_INGOT, "ranking", "<star><b>Rangliste",
                game.race() ? "<mut>Wer ist am nächsten am Ziel?" : "<mut>Sterne, Münzen, Items", "", "<dim>» Rechtsklick"), "ranking"));
        if (game.race() && !gp.bonusDice.isEmpty()) {
            BonusDie d = gp.bonusDice.get(0);
            ItemStack it = Items.model(Items.make(d.material, null, d.display + " <dim>×" + gp.bonusDice.size(),
                    "<mut>Wird bei deinem nächsten Wurf", "<mut>automatisch mitgewürfelt."), d.model);
            it.setAmount(Math.min(64, gp.bonusDice.size()));
            inv.setItem(3, it);
        }
        inv.setItem(4, Items.model(Items.make(Material.BOOK, "info", "<ok><b>So geht's", "<dim>» Rechtsklick"), "info"));
        inv.setItem(5, Items.make(Material.PAPER, "emote", "<#E879F9><b>Emotes", "<mut>GG, 😂, ❤ …", "", "<dim>» Rechtsklick"));
        if (plugin.network().lobbyConfigured())
            inv.setItem(8, Items.model(Items.make(Material.RED_BED, "leave", "<bad><b>Spiel verlassen", "<dim>» Rechtsklick"), "leave"));
        dress(p, gp);
        plugin.pack().apply(p);
    }

    /** Lederrüstung (Brust + Schuhe) in der Figurfarbe + gewählter Hut */
    public void dress(Player p, GamePlayer gp) {
        if (gp == null || gp.color == null) return;
        p.getInventory().setChestplate(armor(new ItemStack(Material.LEATHER_CHESTPLATE), gp.color));
        p.getInventory().setBoots(armor(new ItemStack(Material.LEATHER_BOOTS), gp.color));
        p.getInventory().setHelmet(plugin.cosmetics().hat(p.getUniqueId()));
    }

    private static ItemStack armor(ItemStack it, PlayerColor color) {
        if (color != null && it.getItemMeta() instanceof LeatherArmorMeta m) {
            m.setColor(color.color());
            m.setUnbreakable(true);
            it.setItemMeta(m);
        }
        return it;
    }

    public static void setDiceGlow(Player p, boolean on) {
        ItemStack it = p.getInventory().getItem(0);
        if (it != null && "dice".equals(Items.tag(it))) Items.glow(it, on);
    }

    // ── Schwebender Text ("+3", "-5" …) ─────────────────────────

    public void floating(Location at, String text, int ticks) {
        TextDisplay d = at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.text(Msg.mm(text));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setTeleportDuration(ticks);
            t.addScoreboardTag(Board.TAG);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.8f), new AxisAngle4f()));
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (d.isValid()) d.teleport(at.clone().add(0, 0.9, 0));
        }, 2L);
        Bukkit.getScheduler().runTaskLater(plugin, d::remove, ticks + 4L);
    }

    // ── Seitenleiste ─────────────────────────────────────────────

    public void sidebar(Player p) {
        List<String> l = new ArrayList<>();
        GameState s = game.state();
        l.add("<dim>────────────");
        if (s.lobby()) {
            if (plugin.games().all().size() > 1) l.add("<mut>Spiel <txt>#" + (game.id() + 1));
            l.add("<#E879F9><b>MAP");
            l.add("<txt>" + game.leadingBoard().display());
            l.add("<#E879F9><b>FELDER");
            l.add("<txt>" + game.leadingFields() + " Felder");
            l.add("<#E879F9><b>MODUS");
            l.add("<txt>" + (game.leadingIsRace() ? "Spielbrett" : "Sterne · " + game.leadingRounds() + " Runden"));
            l.add("<#E879F9><b>SPIELER");
            l.add("<txt>" + game.humans() + "<dim>/<txt>" + game.maxPlayers());
            l.add(" ");
            l.add(s == GameState.COUNTDOWN ? "<mut>Start in <acc>" + Msg.time(game.countdown())
                    : "<mut>Warte auf <txt>" + Math.max(0, game.minPlayers() - game.humans()) + "<mut> Spieler …");
            GamePlayer gp = game.player(p);
            if (gp != null && gp.color != null) l.add("<mut>Figur " + gp.color.tag() + gp.color.display);
        } else {
            if (game.race()) {
                GamePlayer me = game.player(p);
                l.add("<mut>Ziel nach <txt>" + game.raceInfo().length() + " Feldern");
                if (me != null) l.add("<mut>Du: " + (me.finishPlace > 0 ? "<acc>🏁 im Ziel" : "<txt>noch " + game.remaining(me) + " Felder"));
            } else l.add("<mut>Runde <txt>" + Math.max(1, Math.min(game.round(), game.rounds())) + "<dim>/<txt>" + game.rounds()
                    + (game.finalRounds() ? " <bad><b>ENDSPURT" : ""));
            if (game.board() != null) l.add("<mut>Brett " + game.board().color() + game.board().display());
            l.add(" ");
            int place = 0;
            if (game.race()) l.add("<mut>Felder bis zum Ziel:");
            for (GamePlayer gp : game.ranking()) {
                place++;
                boolean turn = game.currentTurnPlayer() == gp;
                if (game.race()) {
                    StringBuilder dice = new StringBuilder();
                    for (BonusDie d : gp.bonusDice) dice.append(d == BonusDie.GOLD ? "<#FDE047>■" : d == BonusDie.SILVER ? "<#E5E7EB>■" : "<#F59E0B>■");
                    l.add((turn ? "<acc>▶ " : "<dim>" + place + ". ") + gp.color.tag() + Msg.esc(cut(gp.name)) + (gp.bot ? "<dim>⚙" : "")
                            + (gp.finishPlace > 0 ? " <acc>🏁" : " <txt>" + game.remaining(gp)) + " " + dice);
                    if (l.size() >= 13) break;
                    continue;
                }
                l.add((turn ? "<acc>▶ " : "<dim>" + place + ". ") + gp.color.tag() + Msg.esc(cut(gp.name)) + (gp.bot ? "<dim>⚙" : "")
                        + " <star>★" + gp.stars + " <coin>●" + gp.coins);
                if (l.size() >= 13) break;
            }
        }
        l.add("<dim>────────────");
        l.add("<gradient:#22D3EE:#A78BFA>CrafterTeam");
        Sidebar.show(p, l);
    }

    private static String cut(String name) {
        return name.length() > 11 ? name.substring(0, 10) + "…" : name;
    }

    public void sidebarAll() {
        for (Player p : game.audience()) sidebar(p);
    }
}
