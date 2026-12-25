package de.crafterteam.marioparty.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.bridge.Integrations;
import de.crafterteam.marioparty.minigame.MinigameType;
import de.crafterteam.marioparty.profile.Seasons;
import org.bukkit.Bukkit;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Kleine Statistik-Webseite (eingebauter HTTP-Server): Ranglisten, Saison, letzte Spiele, Minigame-Bewertungen.
 * Aufruf: http://&lt;server&gt;:&lt;web.port&gt;/  – Daten als JSON unter /api/stats.
 */
public final class StatsWeb {

    private static final String[] BOARDS = {"wins", "stars", "xp", "minigame-wins", "games", "season"};

    private final MarioParty plugin;
    private final Map<String, List<Map.Entry<String, Long>>> tops = new ConcurrentHashMap<>();
    private HttpServer server;
    private volatile String json = "{}";

    public StatsWeb(MarioParty plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("web.enabled", true)) return;
        int port = plugin.getConfig().getInt("web.port", 8167);
        try {
            server = HttpServer.create(new InetSocketAddress(plugin.getConfig().getString("web.bind", "0.0.0.0"), port), 0);
            server.createContext("/api/stats", ex -> send(ex, 200, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8)));
            server.createContext("/", ex -> {
                if (!ex.getRequestURI().getPath().equals("/")) {
                    send(ex, 404, "text/plain", "404".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                try (InputStream in = plugin.getResource("web/index.html")) {
                    byte[] page = in == null ? "Seite fehlt".getBytes(StandardCharsets.UTF_8) : in.readAllBytes();
                    send(ex, 200, "text/html; charset=utf-8", page);
                }
            });
            server.setExecutor(Executors.newFixedThreadPool(2));
            server.start();
            plugin.getLogger().info("Statistik-Webseite läuft auf Port " + port);
        } catch (IOException e) {
            plugin.getLogger().warning("Statistik-Webseite konnte nicht starten (Port " + port + "): " + e.getMessage());
            server = null;
            return;
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 40L, 20L * 60);
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    /** Ranglisten im Hintergrund laden, dann JSON neu bauen */
    private void refresh() {
        for (String key : BOARDS) plugin.profiles().top(key, 10, l -> {
            tops.put(key, l);
            rebuild();
        });
        rebuild();
    }

    private void rebuild() {
        JsonObject root = new JsonObject();
        root.addProperty("server", plugin.getConfig().getString("web.title", "CrafterTeam – Minecraft Party"));
        root.addProperty("season", Seasons.display(Seasons.current()));
        root.addProperty("online", Bukkit.getOnlinePlayers().size());
        JsonObject boards = new JsonObject();
        for (String key : BOARDS) {
            JsonArray arr = new JsonArray();
            for (Map.Entry<String, Long> e : tops.getOrDefault(key, List.of())) {
                JsonObject o = new JsonObject();
                o.addProperty("name", e.getKey());
                o.addProperty("value", e.getValue());
                arr.add(o);
            }
            boards.add(key, arr);
        }
        root.add("top", boards);
        JsonArray games = new JsonArray();
        for (Integrations.GameLog g : plugin.integrations().recent()) {
            JsonObject o = new JsonObject();
            o.addProperty("time", g.time());
            o.addProperty("board", g.board());
            o.addProperty("mode", g.race() ? "Wettrennen" : "Sterne");
            o.addProperty("partners", g.partners());
            o.addProperty("rounds", g.rounds());
            JsonArray rank = new JsonArray();
            for (String[] l : g.rank()) {
                JsonObject r = new JsonObject();
                r.addProperty("place", l[0]);
                r.addProperty("name", l[1]);
                r.addProperty("detail", l[2]);
                r.addProperty("bot", !l[3].isEmpty());
                rank.add(r);
            }
            o.add("rank", rank);
            games.add(o);
        }
        root.add("games", games);
        JsonArray ratings = new JsonArray();
        for (MinigameType t : MinigameType.values()) {
            if (t == MinigameType.BOSS) continue;
            JsonObject o = new JsonObject();
            o.addProperty("name", t.display);
            o.addProperty("up", plugin.ratings().up(t));
            o.addProperty("down", plugin.ratings().down(t));
            ratings.add(o);
        }
        root.add("ratings", ratings);
        json = root.toString();
    }

    private static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(code, body.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(body);
        }
    }
}
