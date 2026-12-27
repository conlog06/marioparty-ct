package de.crafterteam.marioparty.profile;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.PlayerColor;
import org.bukkit.Bukkit;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.configuration.ConfigurationSection;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Profile im Speicher + Laden/Speichern im Hintergrund. Geladen wird schon beim Login (AsyncPlayerPreLoginEvent),
 * gespeichert nach jedem Spiel und beim Verlassen.
 */
public final class Profiles {

    private final MarioParty plugin;
    private final Map<UUID, Profile> cache = new ConcurrentHashMap<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MarioParty-Profiles");
        t.setDaemon(true);
        return t;
    });
    private ProfileStore store;

    public Profiles(MarioParty plugin) {
        this.plugin = plugin;
    }

    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    public void start() {
        ConfigurationSection m = plugin.getConfig().getConfigurationSection("mysql");
        // 1) Datenbank des LobbySystems mitbenutzen (plugins/LobbySystem/config.json → "mysql")
        if (m == null || m.getBoolean("use-lobbysystem", true)) {
            JsonObject lobby = lobbyMysql();
            if (lobby != null) {
                try {
                    store = new MysqlStore(str(lobby, "host", "localhost"), lobby.has("port") ? lobby.get("port").getAsInt() : 3306,
                            str(lobby, "database", "lobby"), str(lobby, "user", "root"), str(lobby, "password", ""), str(lobby, "properties", ""));
                    plugin.getLogger().info("Nutze die MySQL-Datenbank des LobbySystems (" + str(lobby, "database", "lobby") + ").");
                } catch (Exception e) {
                    plugin.getLogger().warning("LobbySystem-Datenbank nicht erreichbar (" + e.getMessage() + ").");
                }
            }
        }
        // 2) eigene Zugangsdaten
        if (store == null && m != null && m.getBoolean("enabled", false)) {
            try {
                store = new MysqlStore(m.getString("host", "localhost"), m.getInt("port", 3306), m.getString("database", "lobby"),
                        m.getString("user", "root"), m.getString("password", ""), m.getString("properties", ""));
            } catch (Exception e) {
                plugin.getLogger().warning("MySQL nicht erreichbar (" + e.getMessage() + ") – nutze lokale Dateien.");
            }
        }
        if (store == null) store = new JsonStore(plugin.getDataFolder());
        plugin.getLogger().info("Profile: " + store.describe());
    }

    /** mysql-Block aus plugins/LobbySystem/config.json, nur wenn dort MySQL aktiv ist (sonst nutzt die Lobby SQLite) */
    private JsonObject lobbyMysql() {
        File f = new File(plugin.getDataFolder().getParentFile(), "LobbySystem/config.json");
        if (!f.isFile()) return null;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject my = root.has("mysql") ? root.getAsJsonObject("mysql") : null;
            return my != null && my.has("enabled") && my.get("enabled").getAsBoolean() ? my : null;
        } catch (Exception e) {
            plugin.getLogger().warning("LobbySystem/config.json nicht lesbar: " + e.getMessage());
            return null;
        }
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : def;
    }

    public String storeName() {
        return store == null ? "–" : store.describe();
    }

    /** Im Login-Thread: Profil vorladen */
    public void preload(UUID id, String name) {
        Profile cached = cache.get(id);
        if (cached != null && !cached.incomplete) {
            cached.leaving = false;
            cached.name = name;
            return;
        }
        try {
            Profile p = store.load(id);
            p.name = name;
            cache.put(id, p);
        } catch (Exception e) {
            plugin.getLogger().warning("Profil " + name + " nicht ladbar: " + e.getMessage());
        }
    }

    /** Profil aus dem Speicher (lädt notfalls direkt) */
    public Profile get(UUID id) {
        Profile p = cache.get(id);
        if (p != null) return p;
        try {
            p = store.load(id);
        } catch (Exception e) {
            plugin.getLogger().warning("Profil " + id + " nicht ladbar: " + e.getMessage());
            p = new Profile();
            p.incomplete = true;
        }
        cache.put(id, p);
        return p;
    }

    public void save(UUID id) {
        Profile p = cache.get(id);
        if (p == null || p.incomplete) return;
        // Kopie: das Spiel ändert das Profil weiter, während im Hintergrund geschrieben wird
        Profile copy = GSON.fromJson(GSON.toJson(p), Profile.class);
        io.execute(() -> {
            try {
                store.save(id, copy);
            } catch (Exception e) {
                plugin.getLogger().warning("Profil speichern fehlgeschlagen: " + e.getMessage());
            }
        });
    }

    public void unload(UUID id) {
        Profile p = cache.get(id);
        if (p == null) return;
        p.leaving = true;
        save(id);
        // nur entfernen, wenn er nicht inzwischen wieder da ist
        io.execute(() -> {
            if (p.leaving) cache.remove(id, p);
        });
    }

    public void top(String key, int limit, Consumer<List<Map.Entry<String, Long>>> done) {
        io.execute(() -> {
            List<Map.Entry<String, Long>> l;
            try {
                l = store.top(key, limit);
            } catch (Exception e) {
                l = List.of();
            }
            List<Map.Entry<String, Long>> result = l;
            Bukkit.getScheduler().runTask(plugin, () -> done.accept(result));
        });
    }

    public void shutdown() {
        for (Map.Entry<UUID, Profile> e : cache.entrySet()) {
            if (e.getValue().incomplete) continue;
            try {
                store.save(e.getKey(), e.getValue());
            } catch (Exception ignored) {
                // beim Herunterfahren nichts mehr zu machen
            }
        }
        io.shutdown();
        try {
            io.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        if (store != null) store.close();
    }

    // ── Kurzzugriffe ─────────────────────────────────────────────

    public PlayerColor favoriteColor(UUID id) {
        String c = get(id).favoriteColor;
        if (c == null) return null;
        try {
            return PlayerColor.valueOf(c);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setFavoriteColor(UUID id, PlayerColor c) {
        get(id).favoriteColor = c == null ? null : c.name();
    }

    public boolean cameraFollow(UUID id) {
        return get(id).cameraFollow;
    }

    public boolean music(UUID id) {
        Profile p = cache.get(id);
        return p == null || p.music;
    }

    /** Profil ändern – auch wenn der Spieler offline ist (dann im Hintergrund laden, ändern, speichern) */
    public void update(UUID id, Consumer<Profile> change) {
        Profile cached = cache.get(id);
        if (cached != null && !cached.incomplete) {
            change.accept(cached);
            save(id);
            return;
        }
        io.execute(() -> {
            try {
                Profile p = store.load(id);
                change.accept(p);
                store.save(id, p);
            } catch (Exception e) {
                plugin.getLogger().warning("Profil-Update fehlgeschlagen: " + e.getMessage());
            }
        });
    }

    /** Saison-Bestenliste mit UUIDs (asynchron, Ergebnis im Hauptthread) */
    public void seasonTop(String season, int limit, Consumer<List<Map.Entry<UUID, Long>>> done) {
        io.execute(() -> {
            List<Map.Entry<UUID, Long>> l;
            try {
                l = store.seasonTop(season, limit);
            } catch (Exception e) {
                l = List.of();
            }
            List<Map.Entry<UUID, Long>> result = l;
            Bukkit.getScheduler().runTask(plugin, () -> done.accept(result));
        });
    }
}
