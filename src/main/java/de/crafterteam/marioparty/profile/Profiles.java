package de.crafterteam.marioparty.profile;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.PlayerColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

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

    public void start() {
        ConfigurationSection m = plugin.getConfig().getConfigurationSection("mysql");
        if (m != null && m.getBoolean("enabled", false)) {
            try {
                store = new MysqlStore(m.getString("host", "localhost"), m.getInt("port", 3306), m.getString("database", "lobby"),
                        m.getString("user", "root"), m.getString("password", ""));
            } catch (Exception e) {
                plugin.getLogger().warning("MySQL nicht erreichbar (" + e.getMessage() + ") – nutze lokale Dateien.");
            }
        }
        if (store == null) store = new JsonStore(plugin.getDataFolder());
        plugin.getLogger().info("Profile: " + store.describe());
    }

    public String storeName() {
        return store == null ? "–" : store.describe();
    }

    /** Im Login-Thread: Profil vorladen */
    public void preload(UUID id, String name) {
        Profile cached = cache.get(id);
        if (cached != null) {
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
            p = new Profile();
        }
        cache.put(id, p);
        return p;
    }

    public void save(UUID id) {
        Profile p = cache.get(id);
        if (p == null) return;
        io.execute(() -> {
            try {
                store.save(id, p);
            } catch (Exception e) {
                plugin.getLogger().warning("Profil speichern fehlgeschlagen: " + e.getMessage());
            }
        });
    }

    public void unload(UUID id) {
        save(id);
        io.execute(() -> cache.remove(id));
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
}
