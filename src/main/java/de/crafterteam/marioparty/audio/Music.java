package de.crafterteam.marioparty.audio;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.CustomBoard;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.pack.ResourcePack;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Hintergrundmusik pro Brett (aus dem Ressourcenpaket, Kategorie „Musik/Schallplatten“).
 * Läuft nur auf dem Brett – in Minigames und bei der Siegerehrung ist Ruhe. Jeder Track ist ein 32-Sekunden-Loop.
 */
public final class Music {

    public static final List<String> THEMES = List.of("pilzwald", "wueste", "eisgipfel", "vulkan", "geisterschloss", "stadt");
    private static final long LOOP_MS = 32_000L;

    private final MarioParty plugin;
    private final Map<UUID, String> track = new HashMap<>();
    private final Map<UUID, Long> started = new HashMap<>();

    public Music(MarioParty plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 40L, 10L);
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("music.enabled", true);
    }

    /** Musikthema eines Bretts */
    public String theme(Game g) {
        if (g.board() == null) return null;
        String id = g.board().def().id().toLowerCase(Locale.ROOT);
        if (THEMES.contains(id)) return id;
        CustomBoard cb = plugin.boards().custom(id);
        if (cb != null && cb.music != null && THEMES.contains(cb.music.toLowerCase(Locale.ROOT))) return cb.music.toLowerCase(Locale.ROOT);
        return THEMES.get(Math.floorMod(id.hashCode(), THEMES.size()));
    }

    private void tick() {
        long now = System.currentTimeMillis();
        float vol = (float) plugin.getConfig().getDouble("music.volume", 0.5);
        for (Game g : plugin.games().all()) {
            String want = enabled() && g.musicTime() ? theme(g) : null;
            for (Player p : g.audience()) {
                UUID id = p.getUniqueId();
                String key = want != null && plugin.pack().loaded(p) && plugin.profiles().music(id) ? "music." + want : null;
                String cur = track.get(id);
                boolean loopOver = key != null && now - started.getOrDefault(id, 0L) >= LOOP_MS;
                if (Objects.equals(key, cur) && !loopOver) continue;
                if (cur != null && !Objects.equals(key, cur)) p.stopSound(ResourcePack.NS + ":" + cur, SoundCategory.RECORDS);
                if (key != null) {
                    p.playSound(p, ResourcePack.NS + ":" + key, SoundCategory.RECORDS, vol, 1f);
                    track.put(id, key);
                    started.put(id, now);
                } else {
                    track.remove(id);
                    started.remove(id);
                }
            }
        }
    }

    /** Sofort für alle im Spiel stoppen */
    public void stop(Game g) {
        for (Player p : g.audience()) stop(p);
    }

    public void stop(Player p) {
        String cur = track.remove(p.getUniqueId());
        started.remove(p.getUniqueId());
        if (cur != null) p.stopSound(ResourcePack.NS + ":" + cur, SoundCategory.RECORDS);
    }

    /** Spieler (wieder) beschallen – passiert beim nächsten Tick */
    public void play(Game g, Player p) {
        stop(p);
    }

    public void forget(UUID id) {
        track.remove(id);
        started.remove(id);
    }
}
