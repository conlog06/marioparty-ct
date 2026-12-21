package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lokale Statistiken (stats.yml): Spiele, Siege, Sterne, Minigame-Siege, lokales Guthaben ohne LobbySystem. */
public final class Stats {

    private final MarioParty plugin;
    private final File file;
    private final YamlConfiguration yml;

    public Stats(MarioParty plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    public void add(UUID id, String name, String key, long amount) {
        String base = id.toString();
        yml.set(base + ".name", name);
        yml.set(base + "." + key, yml.getLong(base + "." + key) + amount);
    }

    public long get(UUID id, String key) {
        return yml.getLong(id + "." + key);
    }

    public void addWallet(UUID id, long amount) {
        yml.set(id + ".wallet", yml.getLong(id + ".wallet") + amount);
    }

    /** Top-Liste nach einem Wert: [Name, Wert] */
    public List<Map.Entry<String, Long>> top(String key, int limit) {
        List<Map.Entry<String, Long>> list = new ArrayList<>();
        for (String k : yml.getKeys(false)) {
            ConfigurationSection s = yml.getConfigurationSection(k);
            if (s == null) continue;
            list.add(Map.entry(s.getString("name", "?"), s.getLong(key)));
        }
        list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return list.subList(0, Math.min(limit, list.size()));
    }

    public void save() {
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("stats.yml konnte nicht gespeichert werden: " + e.getMessage());
        }
    }
}
