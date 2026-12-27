package de.crafterteam.marioparty.rank;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.game.GamePlayer;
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
        return plugin.getConfig().getBoolean("tablist.enabled", true) && !de.crafterteam.marioparty.util.TurnierHook.shared();
    }

    private static boolean ingame(Game g) {
        return g != null && !g.state().lobby();
    }

    public void updateAll() {
        if (!enabled()) return;
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        Map<Game, List<GamePlayer>> rankings = new HashMap<>();
        for (Game g : plugin.games().all()) rankings.put(g, ingame(g) ? g.ranking() : List.of());
        for (Player p : online) {
            Game g = plugin.games().of(p);
            tabName(p, g, g == null ? List.of() : rankings.get(g));
        }
        for (Player viewer : online) {
            teams(viewer, online);
            Game g = plugin.games().of(viewer);
            header(viewer, g, online.size(), g == null ? List.of() : rankings.get(g));
        }
    }

    /** Einzelnen Spieler sofort neu (Join, Clantag, Figurwechsel). */
    public void update(Player p) {
        if (!enabled()) return;
        plugin.ranks().refresh(p);
        updateAll();
    }

    // ── Tab-Name & Sortierung ────────────────────────────────────

    private void tabName(Player p, Game g, List<GamePlayer> ranking) {
        Rank rank = plugin.ranks().rank(p);
        GamePlayer gp = g == null ? null : g.player(p);
        boolean spectator = gp == null || p.getGameMode() == GameMode.SPECTATOR && g.runnerOf(p) == null;
        Component marker = Component.empty(), stats = Component.empty();
        int group;
        if (ingame(g) && gp != null) {
            marker = Msg.mm(gp.color.tag() + "■ ");
            if (plugin.getConfig().getBoolean("tablist.show-stats-ingame", true))
                stats = Msg.mm(g.race() ? (gp.finishPlace > 0 ? " <acc>🏁" : " <txt>⚑" + g.remaining(gp))
                        : " <star>★" + gp.stars + " <coin>●" + gp.coins);
            int place = ranking.indexOf(gp);
            group = 9000 - Math.max(0, place) * 10;
        } else if (gp != null) {
            marker = Msg.mm(gp.color.tag() + "■ ");
            group = 5000;
        } else {
            marker = Msg.mm("<dim>◌ ");
            group = 0;
        }
        NamedTextColor nameColor = spectator && ingame(g) ? NamedTextColor.DARK_GRAY : rank.color();
        Component name = marker.append(rank.prefixComponent()).append(Component.text(p.getName(), nameColor))
                .append(plugin.ranks().suffix(p)).append(stats);
        if (!name.equals(p.playerListName())) p.playerListName(name);
        if (g != null && plugin.games().all().size() > 1) group += (plugin.games().all().size() - g.id()) * 10000;
        int order = group + (ingame(g) && gp != null ? 0 : 999 - Math.max(0, Math.min(999, rank.priority())));
        Integer before = lastOrder.put(p.getUniqueId(), order);
        if (before == null || before != order) p.setPlayerListOrder(order);
    }

    // ── Nametags (Teams) ─────────────────────────────────────────

    private void teams(Player viewer, List<Player> online) {
        Scoreboard sb = viewer.getScoreboard();
        Map<String, String> done = assigned.computeIfAbsent(sb, k -> new HashMap<>());
        for (Player target : online) {
            Rank rank = plugin.ranks().rank(target);
            Game tg = plugin.games().of(target);
            boolean in = ingame(tg);
            GamePlayer gp = tg == null ? null : tg.player(target);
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

    private void header(Player p, Game g, int online, List<GamePlayer> ranking) {
        GamePlayer gp = g == null ? null : g.player(p);
        String situation = !ingame(g) ? "waiting" : gp == null ? "spectator" : "ingame";
        String header = plugin.getConfig().getString("tablist.header", "\n<logo>\n<dark_gray>CrafterTeam-Netzwerk\n");
        boolean race = g == null ? plugin.games().get(0).leadingIsRace() : ingame(g) ? g.race() : g.leadingIsRace();
        String footer = race ? plugin.getConfig().getString("tablist.footer-" + situation + "-race", RACE_FOOTER.get(situation))
                : plugin.getConfig().getString("tablist.footer-" + situation, "");
        Map<String, String> ph = placeholders(p, g == null ? plugin.games().get(0) : g, gp, online, ranking);
        header = apply(header, ph);
        footer = apply(footer, ph);
        String both = header + "\u0000" + footer;
        if (both.equals(lastHeader.get(p.getUniqueId()))) return;
        lastHeader.put(p.getUniqueId(), both);
        p.sendPlayerListHeaderAndFooter(Msg.mm(header), Msg.mm(footer));
    }

    /** Wettrennen: Felder statt Runden/Sterne in der Tabliste */
    private static final Map<String, String> RACE_FOOTER = Map.of(
            "waiting", "\n<gray>Spieler <white>{players}/{max_players}<dark_gray> · <gray>Map <white>{board}<dark_gray> · <gray>Felder <white>{fields}\n<gray>Rang {rank}<dark_gray> · <gray>Siege <gold>{wins}<dark_gray> · <gray>Ping <white>{ping} ms\n",
            "ingame", "\n<gray>Ziel nach <white>{fields} Feldern<dark_gray> · <gray>Map <white>{board}<dark_gray> · <gray>Am Zug: {turn}\n<gray>Du: {figure}<dark_gray> · <gray>Platz <white>{place}<dark_gray> · <gray>noch <white>{remaining} Felder<dark_gray> · <gray>Zusatzwürfel <white>{dice}\n",
            "spectator", "\n<gray>Du schaust zu<dark_gray> · <gray>Map <white>{board}<dark_gray> · <gray>Ziel nach <white>{fields} Feldern\n<gray>Rang {rank}<dark_gray> · <gray>Ping <white>{ping} ms\n");

    private Map<String, String> placeholders(Player p, Game g, GamePlayer gp, int online, List<GamePlayer> ranking) {
        Map<String, String> m = new HashMap<>();
        m.put("fields", g.race() ? String.valueOf(g.raceLength()) : g.leadingFields());
        m.put("remaining", gp == null || !g.race() ? "–" : gp.finishPlace > 0 ? "0" : String.valueOf(g.remaining(gp)));
        m.put("dice", gp == null ? "0" : String.valueOf(gp.bonusDice.size()));
        m.put("online", String.valueOf(online));
        m.put("max", String.valueOf(Bukkit.getMaxPlayers()));
        m.put("server", Msg.esc(plugin.network().serverName()));
        m.put("rank", Msg.esc(plugin.ranks().rank(p).name()));
        m.put("ping", String.valueOf(p.getPing()));
        var pr = plugin.profiles().get(p.getUniqueId());
        m.put("wins", String.valueOf(pr.wins));
        m.put("games", String.valueOf(pr.games));
        m.put("level", String.valueOf(de.crafterteam.marioparty.profile.Progression.level(pr.xp)));
        m.put("game", String.valueOf(g.id() + 1));
        m.put("state", switch (g.state()) {
            case WAITING -> "<gray>Warten";
            case COUNTDOWN -> "<yellow>Startet";
            case BUILDING -> "<aqua>Aufbau";
            case BOARD -> "<green>Brett";
            case MINIGAME -> "<gold>Minigame";
            case ENDING -> "<red>Ende";
        });
        m.put("players", String.valueOf(g.humans()));
        m.put("max_players", String.valueOf(g.maxPlayers()));
        m.put("round", String.valueOf(Math.max(1, Math.min(g.round(), Math.max(1, g.rounds())))));
        m.put("rounds", String.valueOf(g.state().lobby() ? g.leadingRounds() : g.rounds()));
        m.put("board", g.board() != null ? g.board().display() : g.leadingBoard().display());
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
        Game sg = plugin.games().of(source);
        if (plugin.games().all().size() > 1)
            e.viewers().removeIf(v -> v instanceof Player vp && plugin.games().of(vp) != sg && !vp.hasPermission("marioparty.admin"));
        if (sg == null && de.crafterteam.marioparty.util.TurnierHook.shared()) return;   // Chat außerhalb der Spiele gehört dem Server
        GamePlayer gp = sg == null ? null : sg.player(source);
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
