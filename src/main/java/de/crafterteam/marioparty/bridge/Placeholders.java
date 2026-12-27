package de.crafterteam.marioparty.bridge;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.profile.Profile;
import de.crafterteam.marioparty.profile.Progression;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * PlaceholderAPI: %mp_wins%, %mp_games%, %mp_stars%, %mp_level%, %mp_xp%, %mp_minigame_wins%, %mp_duels%, %mp_achievements%
 * und im Spiel %mp_state%, %mp_round%, %mp_rounds%, %mp_board%, %mp_coins%, %mp_board_stars%, %mp_place%, %mp_game%.
 */
public final class Placeholders extends PlaceholderExpansion {

    private final MarioParty plugin;

    public Placeholders(MarioParty plugin) {
        this.plugin = plugin;
    }

    /** Nur aufrufen, wenn PlaceholderAPI aktiv ist. */
    public static void hook(MarioParty plugin) {
        if (new Placeholders(plugin).register()) plugin.getLogger().info("PlaceholderAPI: %mp_…% registriert.");
    }

    @Override
    public @NotNull String getIdentifier() {
        return "mp";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Constantin";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer op, @NotNull String params) {
        if (op == null) return "";
        Profile pr = plugin.profiles().get(op.getUniqueId());
        String key = params.toLowerCase(Locale.ROOT);
        // %mp_season_top_1_name% / %mp_season_top_1_points%
        if (key.startsWith("season_top_")) {
            String[] parts = key.split("_");
            try {
                int n = Integer.parseInt(parts[2]) - 1;
                var top = plugin.seasons().cachedTop();
                if (n < 0 || n >= top.size()) return "-";
                return parts.length > 3 && parts[3].equals("points") ? String.valueOf(top.get(n).getValue()) : top.get(n).getKey();
            } catch (RuntimeException e) {
                return "";
            }
        }
        switch (key) {
            case "wins" -> {
                return String.valueOf(pr.wins);
            }
            case "games" -> {
                return String.valueOf(pr.games);
            }
            case "stars" -> {
                return String.valueOf(pr.stars);
            }
            case "level" -> {
                return String.valueOf(Progression.level(pr.xp));
            }
            case "xp" -> {
                return String.valueOf(pr.xp);
            }
            case "minigame_wins" -> {
                return String.valueOf(pr.minigameWins);
            }
            case "duels" -> {
                return String.valueOf(pr.duelsWon);
            }
            case "achievements" -> {
                return String.valueOf(pr.achievements.size());
            }
            case "season_points" -> {
                return String.valueOf(de.crafterteam.marioparty.profile.Seasons.current().equals(pr.seasonKey) ? pr.seasonPoints : 0);
            }
            case "season" -> {
                return de.crafterteam.marioparty.profile.Seasons.display(de.crafterteam.marioparty.profile.Seasons.current());
            }
            default -> {
            }
        }
        Player p = op.getPlayer();
        Game g = p == null ? null : plugin.games().of(p);
        if (g == null) return "";
        GamePlayer gp = g.player(p);
        return switch (key) {
            case "state" -> g.state().name();
            case "game" -> String.valueOf(g.id() + 1);
            case "round" -> String.valueOf(g.round());
            case "rounds" -> String.valueOf(g.rounds());
            case "board" -> g.board() == null ? "" : g.board().display();
            case "coins" -> gp == null ? "0" : String.valueOf(gp.coins);
            case "board_stars" -> gp == null ? "0" : String.valueOf(gp.stars);
            case "place" -> gp == null ? "-" : String.valueOf(g.ranking().indexOf(gp) + 1);
            case "players" -> String.valueOf(g.humans());
            case "fields" -> String.valueOf(g.race() ? g.raceLength() : 0);
            case "remaining" -> gp == null || !g.race() ? "-" : String.valueOf(g.remaining(gp));
            case "bonus_dice" -> gp == null ? "0" : String.valueOf(gp.bonusDice.size());
            default -> null;
        };
    }
}
