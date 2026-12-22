package de.crafterteam.marioparty.profile;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Monatliche Saison: Punkte pro Spiel (Platzierung + Sterne), Bestenliste, Belohnungen (Lobby-Coins) für die Top-Plätze
 * beim Monatswechsel. Der Stand liegt im Profil (Datei oder MySQL) – mehrere Server teilen sich so eine Saison.
 */
public final class Seasons {

    private final MarioParty plugin;
    private final File file;
    private List<Map.Entry<String, Long>> cachedTop = List.of();

    public Seasons(MarioParty plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "season.yml");
    }

    /** Aktuelle Saison, z. B. "2026-12" */
    public static String current() {
        return YearMonth.now().toString();
    }

    public static String display(String key) {
        try {
            YearMonth ym = YearMonth.parse(key);
            return ym.getMonth().getDisplayName(TextStyle.FULL, Locale.GERMAN) + " " + ym.getYear();
        } catch (RuntimeException e) {
            return key;
        }
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("season.enabled", true);
    }

    public void start() {
        if (!enabled()) return;
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, 100L, 20L * 60 * 5);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshTop, 60L, 20L * 60);
    }

    /** Punkte nach einem Spiel */
    public void addGame(GamePlayer g, int place, int players) {
        if (!enabled()) return;
        List<Integer> table = plugin.getConfig().getIntegerList("season.points");
        if (table.isEmpty()) table = List.of(10, 6, 4, 2);
        int pts = (place - 1 < table.size() ? table.get(place - 1) : table.get(table.size() - 1))
                + g.stars * plugin.getConfig().getInt("season.points-per-star", 1);
        if (players < 2) pts = Math.max(1, pts / 3);
        int points = pts;
        String season = current();
        plugin.profiles().update(g.id, p -> {
            if (!season.equals(p.seasonKey)) {
                p.seasonKey = season;
                p.seasonPoints = 0;
            }
            p.seasonPoints += points;
        });
        Player online = g.player();
        if (online != null) Msg.send(online, "<info>Saison " + display(season) + ": <ok>+" + points + " Punkte");
    }

    /** Saisonpunkte eines Spielers (aktuelle Saison) */
    public int points(UUID id) {
        Profile p = plugin.profiles().get(id);
        return current().equals(p.seasonKey) ? p.seasonPoints : 0;
    }

    public List<Map.Entry<String, Long>> cachedTop() {
        return cachedTop;
    }

    private void refreshTop() {
        plugin.profiles().top("season", 10, l -> cachedTop = l);
    }

    /** Monatswechsel erkennen → Belohnungen für die letzte Saison */
    private void check() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        String last = y.getString("season", "");
        String now = current();
        if (now.equals(last)) return;
        y.set("season", now);
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("season.yml nicht speicherbar: " + e.getMessage());
        }
        if (last.isBlank() || !plugin.getConfig().getBoolean("season.rewards-enabled", true)) return;
        List<Integer> rewards = plugin.getConfig().getIntegerList("season.rewards");
        if (rewards.isEmpty()) rewards = List.of(1000, 600, 400, 200, 200, 100, 100, 100, 100, 100);
        List<Integer> r = rewards;
        plugin.profiles().seasonTop(last, r.size(), top -> {
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < top.size(); i++) {
                UUID id = top.get(i).getKey();
                int coins = r.get(i);
                plugin.network().addCoins(id, coins, "Minecraft Party Saison " + last);
                OfflinePlayer op = Bukkit.getOfflinePlayer(id);
                String name = op.getName() == null ? "?" : op.getName();
                lines.add("<dim>" + (i + 1) + ". <txt>" + Msg.esc(name) + " <mut>" + top.get(i).getValue() + " Punkte <coin>+" + coins + " Coins");
                Player p = op.getPlayer();
                if (p != null) Msg.title(p, "<acc><b>Saison vorbei!", "<mut>Platz " + (i + 1) + " – <coin>+" + coins + " Coins", 80);
            }
            if (lines.isEmpty()) return;
            String msg = "<acc><b>Saison " + display(last) + " beendet!</b>\n " + String.join("\n ", lines)
                    + "\n<mut>Die neue Saison <txt>" + display(now) + " <mut>läuft – viel Glück!";
            for (Player p : Bukkit.getOnlinePlayers()) Msg.send(p, msg);
            plugin.getLogger().info("Saison " + last + " abgeschlossen, " + top.size() + " Belohnungen vergeben.");
        });
    }
}
