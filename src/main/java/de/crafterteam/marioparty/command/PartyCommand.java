package de.crafterteam.marioparty.command;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.minigame.MinigameType;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Locs;
import org.bukkit.Bukkit;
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

/** /mp – Info, Statistiken, Bestenliste und Admin-Befehle */
public final class PartyCommand implements CommandExecutor, TabCompleter {

    private static final List<String> ADMIN = List.of("start", "stop", "test", "setlobby", "resetlobby", "reload");
    private static final List<String> TOP = List.of("wins", "stars", "games", "minigame-wins");

    private final MarioParty plugin;

    public PartyCommand(MarioParty plugin) {
        this.plugin = plugin;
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
                var st = plugin.stats();
                var id = target.getUniqueId();
                Msg.send(s, "<acc>" + target.getName() + " <dim>· <mut>Siege <txt>" + st.get(id, "wins") + " <dim>· <mut>Spiele <txt>"
                        + st.get(id, "games") + " <dim>· <star>★ " + st.get(id, "stars") + " <dim>· <mut>Minigame-Siege <txt>" + st.get(id, "minigame-wins"));
            }
            case "top" -> {
                String key = args.length > 1 && TOP.contains(args[1].toLowerCase(Locale.ROOT)) ? args[1].toLowerCase(Locale.ROOT) : "wins";
                StringBuilder sb = new StringBuilder("<acc><b>Bestenliste</b> <dim>(" + key + ")");
                int i = 0;
                for (Map.Entry<String, Long> e : plugin.stats().top(key, 10))
                    sb.append("\n <dim>").append(++i).append(". <txt>").append(Msg.esc(e.getKey())).append(" <mut>").append(e.getValue());
                Msg.send(s, sb.toString());
            }
            case "minigames" -> {
                StringBuilder sb = new StringBuilder("<acc><b>Minigames</b>");
                for (MinigameType t : MinigameType.values())
                    sb.append("\n <dim>• <txt>").append(t.display).append(" <dim>(").append(t.id).append(t.duel ? ", Duell" : "")
                            .append(") <mut>").append(t.description);
                Msg.send(s, sb.toString());
            }
            case "start" -> Msg.send(s, plugin.game().forceStart() ? "<ok>Spiel wird gestartet." : "<bad>Gerade nicht möglich.");
            case "stop" -> {
                plugin.game().stop();
                Msg.send(s, "<ok>Spiel beendet.");
            }
            case "test" -> {
                if (!(s instanceof Player p)) return true;
                MinigameType t = args.length > 1 ? MinigameType.byId(args[1]) : null;
                if (t == null) {
                    Msg.send(s, "<bad>/mp test <minigame> <dim>– siehe /mp minigames");
                    return true;
                }
                if (!plugin.game().state().lobby()) {
                    Msg.send(s, "<bad>Nur im Wartebereich (vor dem Spiel) möglich.");
                    return true;
                }
                List<Player> list = new ArrayList<>(plugin.game().online());
                if (!list.contains(p)) list.add(p);
                Msg.send(s, plugin.game().testMinigame(t, list) ? "<ok>Teste " + t.display + " mit " + list.size() + " Spieler(n)."
                        : "<bad>Es läuft schon ein Minigame.");
            }
            case "setlobby" -> {
                if (!(s instanceof Player p)) return true;
                plugin.getConfig().set("waiting-spawn", Locs.format(p.getLocation()));
                plugin.saveConfig();
                Msg.send(s, "<ok>Wartebereich gesetzt.");
            }
            case "resetlobby" -> {
                plugin.getConfig().set("waiting-spawn", "");
                plugin.saveConfig();
                Msg.send(s, "<ok>Eingebauter Wartebereich wird wieder benutzt (nach Neustart neu gebaut).");
            }
            case "reload" -> {
                plugin.reloadConfig();
                Msg.send(s, "<ok>Config neu geladen.");
            }
            default -> {
                Msg.send(s, Msg.LOGO + " <dim>v" + plugin.getPluginMeta().getVersion());
                Msg.send(s, "<txt>/mp stats [Spieler] <dim>· <txt>/mp top [wins|stars|games|minigame-wins] <dim>· <txt>/mp minigames");
                if (s.hasPermission("marioparty.admin"))
                    Msg.send(s, "<txt>/mp start <dim>· <txt>/mp stop <dim>· <txt>/mp test <id> <dim>· <txt>/mp setlobby <dim>· <txt>/mp resetlobby <dim>· <txt>/mp reload");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command cmd, @NotNull String alias, String @NotNull [] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> all = new ArrayList<>(List.of("stats", "top", "minigames"));
            if (s.hasPermission("marioparty.admin")) all.addAll(ADMIN);
            for (String a : all) if (a.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(a);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("test")) {
            for (MinigameType t : MinigameType.values()) if (t.id.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(t.id);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("top")) {
            out.addAll(TOP);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("stats")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        return out;
    }
}
