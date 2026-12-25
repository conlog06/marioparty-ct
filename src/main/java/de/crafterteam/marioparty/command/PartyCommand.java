package de.crafterteam.marioparty.command;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.cosmetic.Cosmetic;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.minigame.MinigameType;
import de.crafterteam.marioparty.profile.Profile;
import de.crafterteam.marioparty.profile.Progression;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Locs;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /mp – Spiele, Profil, Statistiken, Bestenliste, Kosmetik und Admin-Befehle */
public final class PartyCommand implements CommandExecutor, TabCompleter {

    private static final List<String> ADMIN = List.of("start", "stop", "test", "setlobby", "resetlobby", "reload", "cosmetic", "update", "board");
    private static final List<String> TOP = List.of("wins", "stars", "games", "minigame-wins", "xp", "duels");

    private final MarioParty plugin;

    public PartyCommand(MarioParty plugin) {
        this.plugin = plugin;
    }

    /** Spiel aus Argument (#nr) oder das des Spielers */
    private Game game(CommandSender s, String[] args, int index) {
        if (args.length > index) {
            try {
                return plugin.games().get(Integer.parseInt(args[index].replace("#", "")) - 1);
            } catch (NumberFormatException ignored) {
                // kein Zahl-Argument
            }
        }
        Game g = s instanceof Player p ? plugin.games().of(p) : null;
        return g != null ? g : plugin.games().get(0);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender s, @NotNull Command cmd, @NotNull String label, String @NotNull [] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (ADMIN.contains(sub) && !s.hasPermission("marioparty.admin")) {
            Msg.send(s, "<bad>Dafür fehlt dir die Berechtigung.");
            return true;
        }
        switch (sub) {
            case "stats" -> {
                Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : s instanceof Player p ? p : null;
                if (target == null) {
                    Msg.send(s, "<bad>Spieler nicht gefunden.");
                    return true;
                }
                Profile pr = plugin.profiles().get(target.getUniqueId());
                Msg.send(s, "<acc>" + target.getName() + " <dim>· <mut>Level <txt>" + Progression.level(pr.xp) + " <dim>· <mut>Siege <txt>" + pr.wins
                        + " <dim>· <mut>Spiele <txt>" + pr.games + " <dim>· <star>★ " + pr.stars + " <dim>· <mut>Minigame-Siege <txt>" + pr.minigameWins
                        + " <dim>· <mut>Erfolge <txt>" + pr.achievements.size() + "/" + Progression.Achievement.values().length);
            }
            case "top" -> {
                String key = args.length > 1 && TOP.contains(args[1].toLowerCase(Locale.ROOT)) ? args[1].toLowerCase(Locale.ROOT) : "wins";
                plugin.profiles().top(key, 10, list -> {
                    StringBuilder sb = new StringBuilder("<acc><b>Bestenliste</b> <dim>(" + key + ")");
                    int i = 0;
                    for (Map.Entry<String, Long> e : list)
                        sb.append("\n <dim>").append(++i).append(". <txt>").append(Msg.esc(e.getKey())).append(" <mut>").append(e.getValue());
                    Msg.send(s, sb.toString());
                });
            }
            case "minigames" -> {
                StringBuilder sb = new StringBuilder("<acc><b>Minigames</b> <dim>(" + MinigameType.values().length + ")");
                for (MinigameType t : MinigameType.values())
                    sb.append("\n <dim>• <txt>").append(t.display).append(" <dim>(").append(t.id).append(t.duel ? ", Duell" : "")
                            .append(t.team ? ", 2v2" : "").append(") <mut>").append(t.description);
                Msg.send(s, sb.toString());
            }
            case "list" -> {
                StringBuilder sb = new StringBuilder("<acc><b>Spiele</b>");
                for (Game g : plugin.games().all())
                    sb.append("\n <dim>#").append(g.id() + 1).append(" <txt>").append(g.state().name()).append(" <mut>").append(g.humans())
                            .append("/").append(g.maxPlayers()).append(g.board() != null ? " <dim>· " + g.board().display() + " · Runde " + g.round() : "");
                Msg.send(s, sb.toString());
            }
            case "join", "spectate" -> {
                if (!(s instanceof Player p)) return true;
                Game g = args.length > 1 ? game(s, args, 1) : plugin.games().bestJoinable();
                if (g == null) {
                    Msg.send(s, "<bad>Kein Spiel gefunden. <dim>/mp list");
                    return true;
                }
                plugin.games().switchTo(p, g);
            }
            case "rate" -> {
                if (s instanceof Player p && args.length > 1) plugin.ratings().rate(p, args[1].equalsIgnoreCase("up"));
            }
            case "saison", "season" -> {
                String season = de.crafterteam.marioparty.profile.Seasons.current();
                plugin.profiles().top("season", 10, list -> {
                    StringBuilder sb = new StringBuilder("<acc><b>Saison " + de.crafterteam.marioparty.profile.Seasons.display(season) + "</b>");
                    int i = 0;
                    for (Map.Entry<String, Long> e : list)
                        sb.append("\n <dim>").append(++i).append(". <txt>").append(Msg.esc(e.getKey())).append(" <mut>").append(e.getValue()).append(" Punkte");
                    if (list.isEmpty()) sb.append("\n <mut>Noch keine Punkte – spiel eine Runde!");
                    if (s instanceof Player p) sb.append("\n<info>Deine Punkte: <txt>").append(plugin.seasons().points(p.getUniqueId()));
                    sb.append("\n<dim>Am Monatsende gibt es Coins für die besten Plätze.");
                    Msg.send(s, sb.toString());
                });
            }
            case "musik", "music" -> {
                if (!(s instanceof Player p)) return true;
                var pr = plugin.profiles().get(p.getUniqueId());
                pr.music = !pr.music;
                plugin.profiles().save(p.getUniqueId());
                if (!pr.music) plugin.music().stop(p);
                Msg.send(p, "<mut>Brett-Musik: " + (pr.music ? "<ok>an" : "<bad>aus"));
            }
            case "profile", "profil" -> {
                if (s instanceof Player p) plugin.progression().openProfile(p);
            }
            case "cosmetics", "kosmetik", "shop" -> {
                if (s instanceof Player p) plugin.cosmetics().openShop(p);
            }
            case "start" -> Msg.send(s, game(s, args, 1).forceStart() ? "<ok>Spiel wird gestartet." : "<bad>Gerade nicht möglich.");
            case "stop" -> {
                game(s, args, 1).stop();
                Msg.send(s, "<ok>Spiel beendet.");
            }
            case "test" -> {
                if (!(s instanceof Player p)) return true;
                MinigameType t = args.length > 1 ? MinigameType.byId(args[1]) : null;
                if (t == null) {
                    Msg.send(s, "<bad>/mp test <minigame> <dim>– siehe /mp minigames");
                    return true;
                }
                Game g = game(s, args, 2);
                if (!g.state().lobby()) {
                    Msg.send(s, "<bad>Nur im Wartebereich (vor dem Spiel) möglich.");
                    return true;
                }
                List<Player> list = new ArrayList<>(g.online());
                if (!list.contains(p)) list.add(p);
                Msg.send(s, g.testMinigame(t, list) ? "<ok>Teste " + t.display + " mit " + list.size() + " Spieler(n)."
                        : "<bad>Es läuft schon ein Minigame.");
            }
            case "setlobby" -> {
                if (!(s instanceof Player p)) return true;
                plugin.getConfig().set("waiting-spawn", Locs.format(p.getLocation()));
                plugin.saveConfig();
                Msg.send(s, "<ok>Wartebereich gesetzt (für alle Spiele).");
            }
            case "resetlobby" -> {
                plugin.getConfig().set("waiting-spawn", "");
                plugin.saveConfig();
                Msg.send(s, "<ok>Eingebauter Wartebereich wird wieder benutzt (nach Neustart neu gebaut).");
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.boards().load();
                Msg.send(s, "<ok>Config und Bretter neu geladen.");
            }
            case "update" -> Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> plugin.updater().check(s));
            case "cosmetic" -> cosmetic(s, args);
            case "board" -> {
                if (!(s instanceof Player p)) return true;
                try {
                    plugin.boardEditor().command(p, args);
                } catch (NumberFormatException e) {
                    Msg.send(s, "<bad>Ungültige Zahl.");
                }
            }
            default -> {
                Msg.send(s, Msg.LOGO + " <dim>v" + plugin.getPluginMeta().getVersion());
                Msg.send(s, "<txt>/mp join [nr] <dim>· <txt>/mp list <dim>· <txt>/mp profil <dim>· <txt>/mp shop <dim>· <txt>/mp stats [Spieler] "
                        + "<dim>· <txt>/mp top [wins|stars|games|minigame-wins|xp|duels] <dim>· <txt>/mp saison <dim>· <txt>/mp musik <dim>· <txt>/mp minigames");
                if (s.hasPermission("marioparty.admin"))
                    Msg.send(s, "<txt>/mp start [nr] <dim>· <txt>/mp stop [nr] <dim>· <txt>/mp test <id> [nr] <dim>· <txt>/mp setlobby <dim>· "
                            + "<txt>/mp resetlobby <dim>· <txt>/mp reload <dim>· <txt>/mp update <dim>· <txt>/mp cosmetic give <Spieler> <id> <dim>· <txt>/mp board <dim>(Brett-Editor)");
            }
        }
        return true;
    }

    private void cosmetic(CommandSender s, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("list")) {
            StringBuilder sb = new StringBuilder("<acc><b>Kosmetik-IDs</b>");
            for (Cosmetic c : Cosmetic.values())
                sb.append("\n <dim>• <txt>").append(c.model()).append(" <mut>").append(c.display).append(" <dim>(").append(c.type.display).append(")");
            Msg.send(s, sb.toString());
            return;
        }
        if (args.length < 4 || !args[1].equalsIgnoreCase("give")) {
            Msg.send(s, "<bad>/mp cosmetic give <Spieler> <id> <dim>· /mp cosmetic list");
            return;
        }
        Cosmetic c = Cosmetic.byId(args[3]);
        if (c == null) {
            Msg.send(s, "<bad>Unbekannte Kosmetik. <dim>/mp cosmetic list");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[2]);
        boolean added = plugin.cosmetics().give(target.getUniqueId(), c);
        plugin.profiles().save(target.getUniqueId());
        Msg.send(s, added ? "<ok>" + c.display + " an " + args[2] + " vergeben." : "<mut>" + args[2] + " hat " + c.display + " schon.");
        Player online = target.getPlayer();
        if (online != null && added) Msg.send(online, "<ok>Du hast <txt>" + c.display + "<ok> bekommen! <dim>/mp shop");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command cmd, @NotNull String alias, String @NotNull [] args) {
        List<String> out = new ArrayList<>();
        String a0 = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (args.length == 1) {
            List<String> all = new ArrayList<>(List.of("join", "list", "profil", "shop", "stats", "top", "saison", "musik", "minigames"));
            if (s.hasPermission("marioparty.admin")) all.addAll(ADMIN);
            for (String a : all) if (a.startsWith(a0)) out.add(a);
        } else if (args.length == 2 && a0.equals("test")) {
            for (MinigameType t : MinigameType.values()) if (t.id.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(t.id);
        } else if (args.length == 2 && a0.equals("top")) {
            out.addAll(TOP);
        } else if (args.length == 2 && (a0.equals("join") || a0.equals("start") || a0.equals("stop"))) {
            for (Game g : plugin.games().all()) out.add(String.valueOf(g.id() + 1));
        } else if (args.length == 2 && a0.equals("board")) {
            for (String o : List.of("auto", "world", "create", "edit", "free", "list", "tp", "delete", "scan", "orient", "field", "type", "remove", "start", "link",
                    "unlink", "name", "radius", "labels", "icon", "save", "cancel"))
                if (o.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(o);
        } else if (args.length == 3 && a0.equals("board") && (args[1].equalsIgnoreCase("edit") || args[1].equalsIgnoreCase("tp")
                || args[1].equalsIgnoreCase("delete"))) {
            out.addAll(plugin.boards().customs().keySet());
        } else if (args.length == 3 && a0.equals("board") && (args[1].equalsIgnoreCase("field") || args[1].equalsIgnoreCase("type"))) {
            for (var t : de.crafterteam.marioparty.board.FieldType.values()) out.add(t.name());
        } else if (args.length == 2 && a0.equals("cosmetic")) {
            out.addAll(List.of("give", "list"));
        } else if (args.length == 3 && a0.equals("cosmetic") || args.length == 2 && a0.equals("stats")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (args.length == 4 && a0.equals("cosmetic")) {
            for (Cosmetic c : Cosmetic.values()) if (c.model().startsWith(args[3].toLowerCase(Locale.ROOT))) out.add(c.model());
        }
        return out;
    }
}
