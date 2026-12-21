package de.crafterteam.marioparty.rank;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.game.GameState;
import de.crafterteam.marioparty.util.Msg;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Tab-Liste, Nametags & Chat im Netzwerk-Look:
 * <ul>
 *   <li>Tab-Name: Rang-Prefix + Name in Rangfarbe + Clantag (BungeeSystem); im Spiel Figurfarbe ■ davor und ★/● dahinter</li>
 *   <li>Sortierung: im Wartebereich nach Rang, im Spiel nach Platzierung, Zuschauer unten</li>
 *   <li>Nametags über dem Kopf mit Rang-Prefix, im Spiel in Figurfarbe</li>
 *   <li>Header/Footer je Situation (Wartebereich, Spiel, Zuschauer) mit Platzhaltern</li>
 * </ul>
 * Teams werden pro Scoreboard (jede Seitenleiste hat ein eigenes) nur bei Änderungen gesetzt.
 */
public final class TabList implements Listener {

    private final MarioParty plugin;
    /** Scoreboard → (Spielername → Teamname) */
    private final Map<Scoreboard, Map<String, String>> assigned = new WeakHashMap<>();
    private final Map<UUID, String> lastHeader = new HashMap<>();
    private final Map<UUID, Integer> lastOrder = new HashMap<>();

    public TabList(MarioParty plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 40L, 20L);
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("tablist.enabled", true);
    }

    private Game game() {
        return plugin.game();
    }

    private boolean ingame() {
        GameState s = game().state();
        return !s.lobby();
    }

    public void updateAll() {
        if (!enabled()) return;
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        List<GamePlayer> ranking = ingame() ? game().ranking() : List.of();
        for (Player p : online) tabName(p, ranking);
        for (Player viewer : online) {
            teams(viewer, online);
            header(viewer, online.size(), ranking);
        }
    }

    /** Einzelnen Spieler sofort neu (Join, Clantag, Figurwechsel). */
    public void update(Player p) {
        if (!enabled()) return;
        plugin.ranks().refresh(p);
        updateAll();
    }

    // ── Tab-Name & Sortierung ────────────────────────────────────

    private void tabName(Player p, List<GamePlayer> ranking) {
        Rank rank = plugin.ranks().rank(p);
        GamePlayer gp = game().player(p);
        boolean spectator = gp == null || p.getGameMode() == GameMode.SPECTATOR && game().runnerOf(p) == null;
        Component marker = Component.empty(), stats = Component.empty();
        int group;
        if (ingame() && gp != null) {
            marker = Msg.mm(gp.color.tag() + "■ ");
            if (plugin.getConfig().getBoolean("tablist.show-stats-ingame", true))
                stats = Msg.mm(" <star>★" + gp.stars + " <coin>●" + gp.coins);
            int place = ranking.indexOf(gp);
            group = 9000 - Math.max(0, place) * 10;
        } else if (gp != null) {
            marker = Msg.mm(gp.color.tag() + "■ ");
            group = 5000;
        } else {
            marker = Msg.mm("<dim>◌ ");
            group = 0;
        }
        NamedTextColor nameColor = spectator && ingame() ? NamedTextColor.DARK_GRAY : rank.color();
        Component name = marker.append(rank.prefixComponent()).append(Component.text(p.getName(), nameColor))
                .append(plugin.ranks().suffix(p)).append(stats);
        if (!name.equals(p.playerListName())) p.playerListName(name);
        int order = group + (ingame() && gp != null ? 0 : 999 - Math.max(0, Math.min(999, rank.priority())));
        Integer before = lastOrder.put(p.getUniqueId(), order);
        if (before == null || before != order) p.setPlayerListOrder(order);
    }

    // ── Nametags (Teams) ─────────────────────────────────────────

    private void teams(Player viewer, List<Player> online) {
        Scoreboard sb = viewer.getScoreboard();
        Map<String, String> done = assigned.computeIfAbsent(sb, k -> new HashMap<>());
        boolean in = ingame();
        for (Player target : online) {
            Rank rank = plugin.ranks().rank(target);
            GamePlayer gp = game().player(target);
            NamedTextColor color = in && gp != null ? NamedTextColor.nearestTo(gp.color.textColor()) : rank.color();
            Component prefix = rank.prefixComponent(), suffix = plugin.ranks().suffix(target);
            if (in && gp != null) prefix = Msg.mm(gp.color.tag() + "■ ").append(prefix);
            String key = Objects.hash(rank.prefix(), color, suffix, gp == null ? "" : gp.color, in) + "";
            String teamName = "mp" + String.format("%03d", Math.max(0, Math.min(999, rank.priority()))) + Integer.toHexString(key.hashCode());
            if (teamName.equals(done.get(target.getName())) && sb.getTeam(teamName) != null) continue;
            Team team = sb.getTeam(teamName);
            if (team == null) {
                team = sb.registerNewTeam(teamName);
                team.prefix(prefix);
                team.suffix(suffix);
                team.color(color);
                team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
                team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            }
            Team current = sb.getEntryTeam(target.getName());
            if (current != null && !current.equals(team)) {
                // fremde Teams (andere Plugins) auf dem Haupt-Scoreboard nicht anfassen
                if (!current.getName().startsWith("mp")) continue;
                current.removeEntry(target.getName());
                if (current.getEntries().isEmpty()) current.unregister();
            }
            team.addEntry(target.getName());
            done.put(target.getName(), teamName);
        }
    }

    // ── Header / Footer ──────────────────────────────────────────

    private void header(Player p, int online, List<GamePlayer> ranking) {
        GamePlayer gp = game().player(p);
        String situation = !ingame() ? "waiting" : gp == null ? "spectator" : "ingame";
        String header = plugin.getConfig().getString("tablist.header", "\n<logo>\n<dark_gray>CrafterTeam-Netzwerk\n");
        String footer = plugin.getConfig().getString("tablist.footer-" + situation, "");
        Map<String, String> ph = placeholders(p, gp, online, ranking);
        header = apply(header, ph);
        footer = apply(footer, ph);
        String both = header + "\u0000" + footer;
        if (both.equals(lastHeader.get(p.getUniqueId()))) return;
        lastHeader.put(p.getUniqueId(), both);
        p.sendPlayerListHeaderAndFooter(Msg.mm(header), Msg.mm(footer));
    }

    private Map<String, String> placeholders(Player p, GamePlayer gp, int online, List<GamePlayer> ranking) {
        Game g = game();
        Map<String, String> m = new HashMap<>();
        m.put("online", String.valueOf(online));
        m.put("max", String.valueOf(Bukkit.getMaxPlayers()));
        m.put("server", Msg.esc(plugin.network().serverName()));
        m.put("rank", Msg.esc(plugin.ranks().rank(p).name()));
        m.put("ping", String.valueOf(p.getPing()));
        m.put("wins", String.valueOf(plugin.stats().get(p.getUniqueId(), "wins")));
        m.put("games", String.valueOf(plugin.stats().get(p.getUniqueId(), "games")));
        m.put("state", switch (g.state()) {
            case WAITING -> "<gray>Warten";
            case COUNTDOWN -> "<yellow>Startet";
            case BUILDING -> "<aqua>Aufbau";
            case BOARD -> "<green>Brett";
            case MINIGAME -> "<gold>Minigame";
            case ENDING -> "<red>Ende";
        });
        m.put("players", String.valueOf(g.players().size()));
        m.put("max_players", String.valueOf(g.maxPlayers()));
        m.put("round", String.valueOf(Math.max(1, Math.min(g.round(), Math.max(1, g.rounds())))));
        m.put("rounds", String.valueOf(g.state().lobby() ? g.leadingRounds() : g.rounds()));
        m.put("board", g.board() != null ? g.board().map().display : g.leadingBoard().display);
        GamePlayer turn = g.currentTurnPlayer();
        m.put("turn", turn == null ? "<dark_gray>–" : turn.tagName());
        m.put("stars", gp == null ? "0" : String.valueOf(gp.stars));
        m.put("coins", gp == null ? "0" : String.valueOf(gp.coins));
        m.put("place", gp == null || ranking.indexOf(gp) < 0 ? "–" : String.valueOf(ranking.indexOf(gp) + 1));
        m.put("figure", gp == null || gp.color == null ? "–" : gp.color.tag() + gp.color.display);
        return m;
    }

    private static String apply(String s, Map<String, String> ph) {
        if (s == null) return "";
        for (var e : ph.entrySet()) s = s.replace("{" + e.getKey() + "}", e.getValue());
        return s.replace("\\n", "\n");
    }

    // ── Chat ─────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!plugin.getConfig().getBoolean("chat.enabled", true)) return;
        Player source = e.getPlayer();
        GamePlayer gp = game().player(source);
        String figure = gp != null && gp.color != null ? gp.color.tag() + "■ " : "";
        Component prefix = plugin.ranks().prefix(source), name = plugin.ranks().name(source), suffix = plugin.ranks().suffix(source);
        String format = plugin.getConfig().getString("chat.format", "{figure}{prefix}{name}{suffix}<dark_gray> » <white>");
        Component head = build(format, figure, prefix, name, suffix);
        e.renderer((src, displayName, message, viewer) -> head.append(message));
    }

    /** Format mit Platzhaltern zusammensetzen ({prefix}/{name}/{suffix} sind Komponenten) */
    private static Component build(String format, String figure, Component prefix, Component name, Component suffix) {
        Component out = Component.empty();
        String rest = format.replace("{figure}", figure);
        while (!rest.isEmpty()) {
            int i = rest.indexOf('{');
            int j = i < 0 ? -1 : rest.indexOf('}', i);
            if (i < 0 || j < 0) {
                out = out.append(Msg.mm(rest));
                break;
            }
            String key = rest.substring(i + 1, j);
            Component part = switch (key) {
                case "prefix" -> prefix;
                case "name" -> name;
                case "suffix" -> suffix;
                default -> null;
            };
            if (part == null) {
                out = out.append(Msg.mm(rest.substring(0, j + 1)));
            } else {
                if (i > 0) out = out.append(Msg.mm(rest.substring(0, i)));
                out = out.append(part);
            }
            rest = rest.substring(j + 1);
        }
        return out;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        lastHeader.remove(p.getUniqueId());
        lastOrder.remove(p.getUniqueId());
        plugin.ranks().forget(p.getUniqueId());
        plugin.network().forget(p.getUniqueId());
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = main.getEntryTeam(p.getName());
        if (t != null && t.getName().startsWith("mp")) {
            t.removeEntry(p.getName());
            if (t.getEntries().isEmpty()) t.unregister();
        }
        for (Map<String, String> m : assigned.values()) m.remove(p.getName());
    }
}
