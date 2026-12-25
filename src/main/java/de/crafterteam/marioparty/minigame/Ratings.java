package de.crafterteam.marioparty.minigame;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Minigame-Bewertungen (Daumen hoch/runter nach jedem Minigame). Gut bewertete kommen öfter dran, schlechte seltener.
 * Gespeichert in plugins/MarioParty/ratings.yml.
 */
public final class Ratings {

    private final MarioParty plugin;
    private final File file;
    private final Map<String, int[]> votes = new HashMap<>();
    /** Wer darf gerade welches Minigame bewerten (einmal pro Runde) */
    private final Map<UUID, String> open = new HashMap<>();
    private final Set<String> dirty = new HashSet<>();

    public Ratings(MarioParty plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ratings.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) votes.put(k, new int[]{y.getInt(k + ".up"), y.getInt(k + ".down")});
    }

    public int up(MinigameType t) {
        return votes.getOrDefault(t.id, new int[2])[0];
    }

    public int down(MinigameType t) {
        return votes.getOrDefault(t.id, new int[2])[1];
    }

    /** Gewicht für die Auswahl: 0,3 (unbeliebt) … 1,7 (beliebt) */
    public double weight(MinigameType t) {
        int u = up(t), d = down(t);
        return Math.max(0.3, Math.min(1.7, 1 + (u - d) / (double) (u + d + 6)));
    }

    /** Gewichtete Zufallsauswahl */
    public MinigameType pick(List<MinigameType> from, Random random) {
        if (from.isEmpty()) return null;
        double sum = 0;
        for (MinigameType t : from) sum += weight(t);
        double r = random.nextDouble() * sum;
        for (MinigameType t : from) {
            r -= weight(t);
            if (r <= 0) return t;
        }
        return from.get(from.size() - 1);
    }

    /** Nach einem Minigame: klickbare Bewertung im Chat */
    public void ask(Player p, MinigameType t) {
        if (!plugin.getConfig().getBoolean("minigame-ratings", true) || t == MinigameType.BOSS) return;
        open.put(p.getUniqueId(), t.id);
        Component msg = Msg.mm("<mut>Wie fandest du <txt>" + t.display + "<mut>? ")
                .append(Msg.mm("<ok><b>[👍 Gut]").clickEvent(ClickEvent.runCommand("/mp rate up"))
                        .hoverEvent(HoverEvent.showText(Msg.mm("<ok>Kommt öfter dran"))))
                .append(Component.text(" "))
                .append(Msg.mm("<bad><b>[👎 Nicht so]").clickEvent(ClickEvent.runCommand("/mp rate down"))
                        .hoverEvent(HoverEvent.showText(Msg.mm("<bad>Kommt seltener dran"))));
        p.sendMessage(msg);
    }

    public void rate(Player p, boolean good) {
        String id = open.remove(p.getUniqueId());
        if (id == null) {
            Msg.send(p, "<mut>Gerade gibt es nichts zu bewerten.");
            return;
        }
        int[] v = votes.computeIfAbsent(id, k -> new int[2]);
        v[good ? 0 : 1]++;
        dirty.add(id);
        Msg.send(p, good ? "<ok>Danke! 👍" : "<mut>Danke für dein Feedback! 👎");
        save();
    }

    public void save() {
        if (dirty.isEmpty()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (Map.Entry<String, int[]> e : votes.entrySet()) {
            y.set(e.getKey() + ".up", e.getValue()[0]);
            y.set(e.getKey() + ".down", e.getValue()[1]);
        }
        try {
            y.save(file);
            dirty.clear();
        } catch (IOException e) {
            plugin.getLogger().warning("ratings.yml nicht speicherbar: " + e.getMessage());
        }
    }
}
