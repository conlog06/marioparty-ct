package de.crafterteam.marioparty.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.game.GamePlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Nach jedem Spiel: Endstand per Discord-Webhook posten und für die Statistik-Webseite merken.
 */
public final class Integrations {

    /** Ein beendetes Spiel für die Webseite */
    public record GameLog(long time, String board, boolean race, boolean partners, int rounds, List<String[]> rank) {
    }

    private final MarioParty plugin;
    private final Deque<GameLog> recent = new ArrayDeque<>();
    private final HttpClient http = HttpClient.newHttpClient();

    public Integrations(MarioParty plugin) {
        this.plugin = plugin;
    }

    public synchronized List<GameLog> recent() {
        return new ArrayList<>(recent);
    }

    public void gameFinished(Game game, List<GamePlayer> rank) {
        if (rank.isEmpty() || game.board() == null) return;
        // Platzierung: Partner teilen sich den Platz ihres Teams
        List<Integer> places = new ArrayList<>();
        int place = 0;
        for (int i = 0; i < rank.size(); i++) {
            GamePlayer g = rank.get(i);
            GamePlayer prev = i > 0 ? rank.get(i - 1) : null;
            boolean sameTeam = prev != null && g.partner != null && g.partner.equals(prev.id);
            if (!sameTeam) place++;
            places.add(place);
        }
        List<String[]> lines = new ArrayList<>();
        for (int i = 0; i < rank.size(); i++) {
            GamePlayer g = rank.get(i);
            String detail = game.race() ? (g.finishPlace > 0 ? "im Ziel" : "noch " + game.remaining(g) + " Felder") : g.stars + " Sterne, " + g.coins + " Münzen";
            lines.add(new String[]{String.valueOf(places.get(i)), g.name, detail, g.bot ? "bot" : "", String.valueOf(g.minigameWins)});
        }
        GameLog log = new GameLog(System.currentTimeMillis(), plain(game.board().display()), game.race(), game.partners(), game.round(), lines);
        synchronized (this) {
            recent.addFirst(log);
            while (recent.size() > plugin.getConfig().getInt("web.recent-games", 30)) recent.removeLast();
        }
        // Turnier-Meldung übernimmt util/TurnierHook (im Spielende von Game)
        discord(log);
    }

    private static String plain(String mm) {
        return mm.replaceAll("<[^>]*>", "");
    }

    // ── Discord ──────────────────────────────────────────────────

    private void discord(GameLog log) {
        String url = plugin.getConfig().getString("discord.webhook", "");
        if (url == null || !url.startsWith("https://")) return;
        JsonObject embed = new JsonObject();
        embed.addProperty("title", "🎲 Minecraft Party – " + log.board());
        StringBuilder sb = new StringBuilder();
        for (String[] l : log.rank()) {
            String medal = switch (l[0]) {
                case "1" -> "🥇";
                case "2" -> "🥈";
                case "3" -> "🥉";
                default -> l[0] + ".";
            };
            sb.append(medal).append(" **").append(l[1]).append("**").append(l[3].isEmpty() ? "" : " (Bot)").append(" – ").append(l[2]).append('\n');
        }
        embed.addProperty("description", sb.toString());
        embed.addProperty("color", 0xE879F9);
        JsonObject footer = new JsonObject();
        footer.addProperty("text", (log.race() ? "Wettrennen" : "Sterne") + (log.partners() ? " · Partner-Modus" : "") + " · " + log.rounds() + " Runden");
        embed.add("footer", footer);
        embed.addProperty("timestamp", Instant.ofEpochMilli(log.time()).toString());
        JsonObject body = new JsonObject();
        body.addProperty("username", plugin.getConfig().getString("discord.name", "Minecraft Party"));
        JsonArray embeds = new JsonArray();
        embeds.add(embed);
        body.add("embeds", embeds);
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(java.time.Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        http.sendAsync(req, HttpResponse.BodyHandlers.discarding()).exceptionally(e -> {
            plugin.getLogger().warning("Discord-Webhook fehlgeschlagen: " + e.getMessage());
            return null;
        });
    }
}
