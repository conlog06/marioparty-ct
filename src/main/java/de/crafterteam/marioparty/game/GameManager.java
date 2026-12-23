package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Mehrere Spiele parallel auf einem Server (config: games). Jedes Spiel hat seinen eigenen Bereich in der Party-Welt.
 * Neue Spieler landen im vollsten Spiel, das noch Platz im Wartebereich hat.
 */
public final class GameManager {

    private final MarioParty plugin;
    private final List<Game> games = new ArrayList<>();

    public GameManager(MarioParty plugin) {
        this.plugin = plugin;
        int n = Math.max(1, Math.min(8, plugin.getConfig().getInt("games", 1)));
        for (int i = 0; i < n; i++) games.add(new Game(plugin, i));
    }

    public List<Game> all() {
        return games;
    }

    public Game get(int id) {
        return id >= 0 && id < games.size() ? games.get(id) : null;
    }

    public void init() {
        for (Game g : games) g.init();
    }

    public void shutdown() {
        for (Game g : games) g.shutdown();
    }

    /** Spiel, in dem der Spieler mitspielt oder zuschaut */
    public Game of(Player p) {
        for (Game g : games) if (g.player(p) != null || g.spectating(p)) return g;
        return null;
    }

    public GamePlayer player(Player p) {
        Game g = of(p);
        return g == null ? null : g.player(p);
    }

    public MinigameRunner runnerOf(Player p) {
        for (Game g : games) {
            MinigameRunner r = g.runnerOf(p);
            if (r != null) return r;
        }
        return null;
    }

    /** Laufendes Minigame, dessen Arena diesen Ort enthält */
    public MinigameRunner runnerAt(Location l) {
        for (Game g : games) {
            MinigameRunner r = g.minigame();
            if (r == null || !r.running()) continue;
            Location c = r.center();
            if (c.getWorld() == l.getWorld() && Math.abs(c.getX() - l.getX()) < 60 && Math.abs(c.getZ() - l.getZ()) < 60) return r;
        }
        return null;
    }

    public boolean anyJoinable() {
        for (Game g : games) if (g.joinable()) return true;
        return false;
    }

    /** Vollstes Spiel mit Platz im Wartebereich */
    public Game bestJoinable() {
        Game best = null;
        for (Game g : games)
            if (g.joinable() && (best == null || g.humans() > best.humans())) best = g;
        return best;
    }

    public void handleJoin(Player p) {
        if (de.crafterteam.marioparty.util.TurnierHook.shared()) {
            // gemeinsamer Server mit dem Turnier-Plugin: nur der Wiedereinstieg, sonst niemanden übernehmen
            for (Game running : games)
                if (running.isAway(p.getUniqueId()) && running.rejoin(p)) {
                    plugin.pack().send(p);
                    return;
                }
            return;
        }
        plugin.pack().send(p);
        for (Game running : games)
            if (running.isAway(p.getUniqueId()) && running.rejoin(p)) return;
        Game g = bestJoinable();
        if (g != null) plugin.network().requestParty(p);
        if (g != null) g.join(p);
        else games.get(0).spectate(p);
    }

    /** Gemeinsamer Server: Spieler leeren und zurück in die Turnier-Lobby. */
    public void release(Player p) {
        de.crafterteam.marioparty.util.Sidebar.remove(p);
        Hud.reset(p, org.bukkit.Bukkit.getDefaultGameMode());
        de.crafterteam.marioparty.util.TurnierHook.toLobby(p);
    }

    public void handleQuit(Player p) {
        for (Game g : games) g.handleQuit(p);
    }

    /** /mp join [id] */
    public void switchTo(Player p, Game target) {
        Game current = of(p);
        if (current == target) {
            Msg.send(p, "<mut>Du bist schon in Spiel <txt>#" + (target.id() + 1) + "<mut>.");
            return;
        }
        if (current != null) current.leave(p);
        if (de.crafterteam.marioparty.util.TurnierHook.shared() && !plugin.pack().loaded(p)) plugin.pack().send(p);
        if (target.joinable()) target.join(p);
        else target.spectate(p);
    }
}
