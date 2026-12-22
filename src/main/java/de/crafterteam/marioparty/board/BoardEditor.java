package de.crafterteam.marioparty.board;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Brett-Editor für eigene Maps (/mp board …): Felder setzen oder automatisch erkennen, verbinden, ausrichten, speichern.
 * Automatische Erkennung: Markierungsblöcke 1–3 Blöcke unter begehbarem Boden (Standard wie bei Voxel-Party-Maps:
 * hellblauer Beton = blau, roter = rot, …), Verbindungen über begehbare Wege dazwischen.
 */
public final class BoardEditor {

    private static final class Session {
        CustomBoard board;
        final List<Entity> labels = new ArrayList<>();
        /** Ungerichtete Nachbarn aus dem Scan, bis "orient" ausgeführt wurde */
        Map<Integer, Set<Integer>> undirected;
        int last = -1;
    }

    private final MarioParty plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public BoardEditor(MarioParty plugin) {
        this.plugin = plugin;
    }

    public static final String HELP = "<acc><b>Brett-Editor</b>"
            + "\n <txt>/mp board world <Ordner> <dim>– Map laden und hinteleportieren"
            + "\n <txt>/mp board create <id> [Name] <dim>– neues Brett in dieser Welt"
            + "\n <txt>/mp board edit <id> <dim>· <txt>/mp board list <dim>· <txt>/mp board tp <id> <dim>· <txt>/mp board delete <id>"
            + "\n <txt>/mp board scan [Radius] [Höhe] <dim>– Felder automatisch erkennen (Markierungsblöcke im/unter dem Boden)"
            + "\n <txt>/mp board auto <id> [Radius] [Höhe] <dim>– alles automatisch: aufs Startfeld stellen, fertig"
            + "\n <txt>/mp board orient <dim>– auf dem Startfeld stehen, zum 2. Feld schauen → feste Laufrichtung"
            + "\n <txt>/mp board free <dim>– freies Laufen (in beide Richtungen, nur zurück ist gesperrt)"
            + "\n <txt>/mp board field [Typ] <dim>– Feld unter dir setzen (wird mit dem letzten verbunden)"
            + "\n <txt>/mp board type <Typ> <dim>· <txt>/mp board remove <dim>· <txt>/mp board start <dim>– für das Feld unter dir"
            + "\n <txt>/mp board link <von> <nach> <dim>· <txt>/mp board unlink <von> <nach>"
            + "\n <txt>/mp board name <Name> <dim>· <txt>/mp board radius <r> <dim>· <txt>/mp board labels <an|aus> <dim>· <txt>/mp board icon <dim>(Item in der Hand)"
            + "\n <txt>/mp board save <dim>· <txt>/mp board cancel"
            + "\n <dim>Typen: START, BLUE, RED, EVENT, SHOP, DUEL, GHOST, DRAGON";

    public void command(Player p, String[] args) {
        String sub = args.length < 2 ? "help" : args[1].toLowerCase(Locale.ROOT);
        Session s = sessions.get(p.getUniqueId());
        switch (sub) {
            case "create" -> {
                if (args.length < 3) {
                    Msg.send(p, "<bad>/mp board create <id> [Name]");
                    return;
                }
                String id = args[2].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
                if (id.isEmpty() || plugin.boards().byId(id) != null) {
                    Msg.send(p, "<bad>Ungültige oder vergebene ID.");
                    return;
                }
                close(p);
                s = new Session();
                s.board = new CustomBoard(id, p.getWorld().getName());
                if (args.length > 3) s.board.display = String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length));
                sessions.put(p.getUniqueId(), s);
                Msg.send(p, "<ok>Neues Brett <txt>" + id + "<ok> in Welt <txt>" + p.getWorld().getName()
                        + "<ok>. Jetzt <txt>/mp board scan<ok> oder Felder mit <txt>/mp board field<ok> setzen.");
            }
            case "edit" -> {
                CustomBoard b = args.length > 2 ? plugin.boards().custom(args[2]) : null;
                if (b == null) {
                    Msg.send(p, "<bad>Brett nicht gefunden. <dim>/mp board list");
                    return;
                }
                close(p);
                s = new Session();
                s.board = b;
                sessions.put(p.getUniqueId(), s);
                World w = plugin.boards().world(b);
                if (w != null && !b.nodes.isEmpty() && p.getWorld() != w) p.teleport(at(w, b.nodes.get(b.start)));
                show(p, s);
                Msg.send(p, "<ok>Bearbeite <txt>" + b.display + " <dim>(" + b.nodes.size() + " Felder)");
            }
            case "list" -> {
                StringBuilder sb = new StringBuilder("<acc><b>Eigene Bretter</b>");
                for (CustomBoard b : plugin.boards().customs().values()) {
                    String problem = b.problem();
                    sb.append("\n <dim>• <txt>").append(b.id).append(" <mut>").append(Msg.esc(b.display)).append(" <dim>(").append(b.world)
                            .append(", ").append(b.nodes.size()).append(" Felder) ").append(problem == null ? "<ok>spielbar" : "<bad>" + problem);
                }
                Msg.send(p, sb.toString());
            }
            case "tp" -> {
                CustomBoard b = args.length > 2 ? plugin.boards().custom(args[2]) : null;
                World w = b == null ? null : plugin.boards().world(b);
                if (w == null || b.nodes.isEmpty()) {
                    Msg.send(p, "<bad>Brett/Welt nicht gefunden.");
                    return;
                }
                p.teleport(at(w, b.nodes.get(Math.max(0, Math.min(b.start, b.nodes.size() - 1)))));
            }
            case "delete" -> {
                if (args.length < 3) return;
                Msg.send(p, plugin.boards().delete(args[2]) ? "<ok>Brett gelöscht." : "<bad>Brett nicht gefunden.");
            }
            case "world" -> {
                if (args.length < 3) {
                    Msg.send(p, "<bad>/mp board world <Ordnername> <dim>– Map-Ordner im Server-Verzeichnis laden");
                    return;
                }
                String name = args[2];
                if (!org.bukkit.Bukkit.getWorldContainer().toPath().resolve(name).resolve("level.dat").toFile().isFile()) {
                    Msg.send(p, "<bad>Kein Welt-Ordner \"" + Msg.esc(name) + "\" mit level.dat gefunden.");
                    return;
                }
                World w = org.bukkit.Bukkit.getWorld(name);
                if (w == null) {
                    Msg.send(p, "<mut>Lade Welt " + Msg.esc(name) + " … <dim>(alte Maps werden beim ersten Laden konvertiert)");
                    w = new org.bukkit.WorldCreator(name).createWorld();
                }
                if (w != null) p.teleport(w.getSpawnLocation());
            }
            case "auto" -> {
                // Alles in einem: anlegen, Felder erkennen, frei laufbar machen, Startfeld = hier, speichern
                if (args.length < 3) {
                    Msg.send(p, "<bad>/mp board auto <id> [Radius] [Höhe] <dim>– auf das Startfeld stellen");
                    return;
                }
                String id = args[2].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
                close(p);
                s = new Session();
                CustomBoard existing = plugin.boards().custom(id);
                s.board = existing != null ? existing : new CustomBoard(id, p.getWorld().getName());
                s.board.world = p.getWorld().getName();
                sessions.put(p.getUniqueId(), s);
                int r = args.length > 3 ? Math.max(10, Math.min(160, Integer.parseInt(args[3]))) : 115;
                int h = args.length > 4 ? Math.max(3, Math.min(64, Integer.parseInt(args[4]))) : plugin.getConfig().getInt("board-scan.height", 25);
                scan(p, s, r, h);
                if (s.undirected == null || s.board.nodes.isEmpty()) return;
                makeFree(s);
                int st = here(p, s.board);
                s.board.start = st >= 0 ? st : 0;
                s.board.nodes.get(s.board.start).type = FieldType.START;
                try {
                    plugin.boards().save(s.board);
                    Msg.send(p, "<ok>Brett <txt>" + s.board.display + "<ok> automatisch angelegt (" + s.board.nodes.size()
                            + " Felder, freies Laufen) und gespeichert. <mut>Feinschliff: /mp board edit " + id);
                } catch (Exception e) {
                    Msg.send(p, "<bad>Speichern fehlgeschlagen: " + Msg.esc(String.valueOf(e.getMessage())));
                }
                show(p, s);
            }
            case "help" -> Msg.send(p, HELP);
            default -> {
                if (s == null) {
                    Msg.send(p, "<bad>Kein Brett in Bearbeitung. <dim>/mp board create <id> · /mp board edit <id>");
                    return;
                }
                edit(p, s, sub, args);
            }
        }
    }

    private void edit(Player p, Session s, String sub, String[] args) {
        CustomBoard b = s.board;
        switch (sub) {
            case "field" -> {
                FieldType t = args.length > 2 ? type(args[2]) : FieldType.BLUE;
                if (t == null) return;
                Location l = p.getLocation();
                CustomBoard.Node n = new CustomBoard.Node(l.getBlockX(), l.getBlockY(), l.getBlockZ(), b.nodes.isEmpty() ? FieldType.START : t);
                b.nodes.add(n);
                int idx = b.nodes.size() - 1;
                int from = s.last;
                if (from >= 0 && from < idx) b.nodes.get(from).next.add(idx);
                s.last = idx;
                Msg.bar(p, "<ok>Feld #" + idx + " <txt>" + n.type + (from >= 0 ? " <dim>(verbunden mit #" + from + ")" : ""));
            }
            case "type" -> {
                int i = here(p, b);
                FieldType t = args.length > 2 ? type(args[2]) : null;
                if (i < 0 || t == null) {
                    Msg.send(p, "<bad>Stell dich auf ein Feld: /mp board type <Typ>");
                    return;
                }
                b.nodes.get(i).type = t;
            }
            case "remove" -> {
                int i = here(p, b);
                if (i < 0) {
                    Msg.send(p, "<bad>Stell dich auf das Feld, das weg soll.");
                    return;
                }
                b.nodes.remove(i);
                for (CustomBoard.Node n : b.nodes) {
                    n.next.removeIf(v -> v == i);
                    n.next.replaceAll(v -> v > i ? v - 1 : v);
                }
                if (b.start > i) b.start--;
                if (s.last >= i) s.last = b.nodes.size() - 1;
                s.undirected = null;
            }
            case "start" -> {
                int i = here(p, b);
                if (i < 0) return;
                b.start = i;
                Msg.bar(p, "<ok>Startfeld: #" + i);
            }
            case "link", "unlink" -> {
                if (args.length < 4) {
                    Msg.send(p, "<bad>/mp board " + sub + " <von> <nach>");
                    return;
                }
                int from = Integer.parseInt(args[2]), to = Integer.parseInt(args[3]);
                if (from < 0 || to < 0 || from >= b.nodes.size() || to >= b.nodes.size()) return;
                List<Integer> next = b.nodes.get(from).next;
                if (sub.equals("link") && !next.contains(to)) next.add(to);
                if (sub.equals("unlink")) next.remove(Integer.valueOf(to));
            }
            case "name" -> {
                if (args.length > 2) b.display = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
            }
            case "radius" -> {
                if (args.length > 2) b.radius = Math.max(0.6, Math.min(5, Double.parseDouble(args[2].replace(',', '.'))));
            }
            case "labels" -> b.labels = args.length < 3 || args[2].equalsIgnoreCase("an") || args[2].equalsIgnoreCase("on");
            case "icon" -> {
                Material m = p.getInventory().getItemInMainHand().getType();
                if (m != Material.AIR) b.icon = m;
            }
            case "scan" -> {
                int r = args.length > 2 ? Math.max(10, Math.min(160, Integer.parseInt(args[2]))) : 60;
                int h = args.length > 3 ? Math.max(3, Math.min(64, Integer.parseInt(args[3]))) : plugin.getConfig().getInt("board-scan.height", 25);
                scan(p, s, r, h);
            }
            case "orient" -> orient(p, s);
            case "free" -> {
                if (s.undirected != null) makeFree(s);
                else b.freeWalk = !b.freeWalk;
                Msg.send(p, "<mut>Freies Laufen: " + (b.freeWalk ? "<ok>an" : "<bad>aus") + " <dim>(Verbindungen in beide Richtungen, nur das letzte Feld gesperrt)");
            }
            case "save" -> {
                String problem = b.problem();
                if (s.undirected != null) problem = "erst /mp board orient (Laufrichtung) ausführen";
                try {
                    plugin.boards().save(b);
                } catch (Exception e) {
                    Msg.send(p, "<bad>Speichern fehlgeschlagen: " + Msg.esc(String.valueOf(e.getMessage())));
                    return;
                }
                Msg.send(p, "<ok>Brett <txt>" + b.display + "<ok> gespeichert. " + (problem == null ? "<ok>Es ist jetzt in der Abstimmung!" : "<bad>Noch nicht spielbar: " + problem));
                if (problem == null) close(p);
                return;
            }
            case "cancel" -> {
                close(p);
                Msg.send(p, "<mut>Bearbeitung beendet (nicht gespeichert).");
                return;
            }
            default -> {
                Msg.send(p, HELP);
                return;
            }
        }
        show(p, s);
    }

    private static FieldType type(String s) {
        try {
            return FieldType.valueOf(s.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Location at(World w, CustomBoard.Node n) {
        return new Location(w, n.x + 0.5, n.y, n.z + 0.5);
    }

    /** Feld unter dem Spieler (innerhalb des Feldradius + 1) */
    private static int here(Player p, CustomBoard b) {
        Location l = p.getLocation();
        int best = -1;
        double bd = (b.radius + 1) * (b.radius + 1);
        for (int i = 0; i < b.nodes.size(); i++) {
            CustomBoard.Node n = b.nodes.get(i);
            if (Math.abs(n.y - l.getY()) > 3) continue;
            double dx = n.x + 0.5 - l.getX(), dz = n.z + 0.5 - l.getZ(), d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    // ── Anzeige ──────────────────────────────────────────────────

    private void show(Player p, Session s) {
        for (Entity e : s.labels) e.remove();
        s.labels.clear();
        World w = p.getWorld();
        if (!w.getName().equals(s.board.world)) return;
        List<CustomBoard.Node> nodes = s.board.nodes;
        for (int i = 0; i < nodes.size(); i++) {
            CustomBoard.Node n = nodes.get(i);
            String next;
            if (s.undirected != null) next = "↔ " + s.undirected.getOrDefault(i, Set.of());
            else next = "→ " + n.next;
            String text = (i == s.board.start ? "<acc><b>START</b>\n" : "") + "<txt><b>#" + i + "</b> " + color(n.type) + n.type.name()
                    + "\n<dim>" + next;
            Location at = at(w, n).add(0, 1.6, 0);
            s.labels.add(w.spawn(at, TextDisplay.class, t -> {
                t.text(Msg.mm(text));
                t.setBillboard(Display.Billboard.CENTER);
                t.setBackgroundColor(Color.fromARGB(140, 0, 0, 0));
                t.setPersistent(false);
                t.addScoreboardTag(Board.TAG);
                t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.9f), new AxisAngle4f()));
            }));
        }
        String problem = s.undirected != null ? "Laufrichtung fehlt (/mp board orient)" : s.board.problem();
        Msg.bar(p, "<acc>" + Msg.esc(s.board.display) + " <dim>· <txt>" + nodes.size() + " Felder <dim>· "
                + (problem == null ? "<ok>spielbar" : "<bad>" + problem));
    }

    private static String color(FieldType t) {
        int i = t.label.indexOf('>');
        return i > 0 ? t.label.substring(0, i + 1) : "<txt>";
    }

    public void close(Player p) {
        Session s = sessions.remove(p.getUniqueId());
        if (s != null) for (Entity e : s.labels) e.remove();
    }

    // ── Automatische Erkennung ───────────────────────────────────

    private Map<Material, FieldType> markers() {
        Map<Material, FieldType> m = new EnumMap<>(Material.class);
        var sec = plugin.getConfig().getConfigurationSection("board-scan.markers");
        if (sec != null) {
            for (String k : sec.getKeys(false)) {
                Material mat = Material.matchMaterial(k);
                FieldType t = type(sec.getString(k, ""));
                if (mat != null && t != null) m.put(mat, t);
            }
        }
        if (m.isEmpty()) {
            m.put(Material.LIGHT_BLUE_CONCRETE, FieldType.BLUE);
            m.put(Material.RED_CONCRETE, FieldType.RED);
            m.put(Material.LIME_CONCRETE, FieldType.EVENT);
            m.put(Material.ORANGE_CONCRETE, FieldType.DUEL);
            m.put(Material.PINK_CONCRETE, FieldType.LUCKY);
            m.put(Material.PURPLE_CONCRETE, FieldType.UNLUCKY);
            m.put(Material.RAW_IRON_BLOCK, FieldType.CHANCE);
        }
        return m;
    }

    private static boolean walkable(World w, int x, int y, int z) {
        Block below = w.getBlockAt(x, y - 1, z);
        return below.getType().isSolid() && w.getBlockAt(x, y, z).isPassable() && w.getBlockAt(x, y + 1, z).isPassable();
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private void scan(Player p, Session s, int r, int dy) {
        World w = p.getWorld();
        if (!w.getName().equals(s.board.world)) {
            Msg.send(p, "<bad>Du bist nicht in der Welt des Bretts (" + s.board.world + ").");
            return;
        }
        Map<Material, FieldType> markers = markers();
        int maxCluster = plugin.getConfig().getInt("board-scan.max-field-size", 30);
        int minCluster = plugin.getConfig().getInt("board-scan.min-field-size", 4);
        int cx = p.getLocation().getBlockX(), cy = p.getLocation().getBlockY(), cz = p.getLocation().getBlockZ();
        // 1) begehbare Zellen mit Markierung darunter
        Map<Long, FieldType> marked = new HashMap<>();
        Map<Long, int[]> pos = new HashMap<>();
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                if ((x - cx) * (x - cx) + (z - cz) * (z - cz) > r * r) continue;
                for (int y = cy - dy; y <= cy + dy; y++) {
                    if (!walkable(w, x, y, z)) continue;
                    for (int d = 1; d <= 3; d++) {
                        FieldType t = markers.get(w.getBlockAt(x, y - d, z).getType());
                        if (t != null) {
                            long k = key(x, y, z);
                            marked.put(k, t);
                            pos.put(k, new int[]{x, y, z});
                            break;
                        }
                    }
                }
            }
        // 2) zusammenhängende gleiche Markierungen = ein Feld
        Map<Long, Integer> clusterOf = new HashMap<>();
        List<List<int[]>> clusters = new ArrayList<>();
        List<FieldType> types = new ArrayList<>();
        for (Map.Entry<Long, FieldType> e : marked.entrySet()) {
            if (clusterOf.containsKey(e.getKey())) continue;
            List<int[]> cells = new ArrayList<>();
            ArrayDeque<Long> q = new ArrayDeque<>();
            q.add(e.getKey());
            clusterOf.put(e.getKey(), -2);
            while (!q.isEmpty()) {
                long k = q.poll();
                int[] c = pos.get(k);
                cells.add(c);
                for (int ax = -1; ax <= 1; ax++)
                    for (int az = -1; az <= 1; az++)
                        for (int ay = -1; ay <= 1; ay++) {
                            long nk = key(c[0] + ax, c[1] + ay, c[2] + az);
                            if (marked.get(nk) == e.getValue() && !clusterOf.containsKey(nk)) {
                                clusterOf.put(nk, -2);
                                q.add(nk);
                            }
                        }
            }
            int id = cells.size() <= maxCluster && cells.size() >= minCluster ? clusters.size() : -1;
            for (int[] c : cells) clusterOf.put(key(c[0], c[1], c[2]), id);
            if (id >= 0) {
                clusters.add(cells);
                types.add(e.getValue());
            }
        }
        if (clusters.isEmpty()) {
            Msg.send(p, "<bad>Keine Felder gefunden. <mut>Markierungen (board-scan.markers) müssen 1–3 Blöcke unter begehbarem Boden liegen.");
            return;
        }
        // 3) Feldmittelpunkte
        List<CustomBoard.Node> nodes = new ArrayList<>();
        for (int i = 0; i < clusters.size(); i++) {
            List<int[]> cells = clusters.get(i);
            double mx = 0, mz = 0;
            for (int[] c : cells) {
                mx += c[0];
                mz += c[2];
            }
            mx /= cells.size();
            mz /= cells.size();
            int[] best = cells.get(0);
            double bd = Double.MAX_VALUE;
            for (int[] c : cells) {
                double d = (c[0] - mx) * (c[0] - mx) + (c[2] - mz) * (c[2] - mz);
                if (d < bd) {
                    bd = d;
                    best = c;
                }
            }
            nodes.add(new CustomBoard.Node(best[0], best[1], best[2], types.get(i)));
        }
        // 4) Verbindungen: über begehbare Zellen zum nächsten Feld (Weg darf kein anderes Feld kreuzen)
        int maxPath = plugin.getConfig().getInt("board-scan.max-path", 40);
        Map<Integer, Set<Integer>> adj = new LinkedHashMap<>();
        for (int i = 0; i < clusters.size(); i++) adj.put(i, new HashSet<>());
        for (int i = 0; i < clusters.size(); i++) {
            Map<Integer, Integer> hits = new HashMap<>();
            Map<Long, Integer> dist = new HashMap<>();
            ArrayDeque<int[]> q = new ArrayDeque<>();
            for (int[] c : clusters.get(i)) {
                dist.put(key(c[0], c[1], c[2]), 0);
                q.add(c);
            }
            while (!q.isEmpty()) {
                int[] c = q.poll();
                int d = dist.get(key(c[0], c[1], c[2]));
                if (d >= maxPath) continue;
                for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    for (int ay = -1; ay <= 1; ay++) {
                        int nx = c[0] + dir[0], ny = c[1] + ay, nz = c[2] + dir[1];
                        long nk = key(nx, ny, nz);
                        if (dist.containsKey(nk)) continue;
                        if ((nx - cx) * (nx - cx) + (nz - cz) * (nz - cz) > (r + maxPath) * (r + maxPath)) continue;
                        if (!walkable(w, nx, ny, nz)) continue;
                        if (ay == 1 && !w.getBlockAt(c[0], c[1] + 2, c[2]).isPassable()) continue;
                        dist.put(nk, d + 1);
                        Integer other = clusterOf.get(nk);
                        if (other != null && other >= 0 && other != i) {
                            hits.putIfAbsent(other, d + 1);
                            continue; // nicht durch andere Felder hindurch
                        }
                        q.add(new int[]{nx, ny, nz});
                        break;
                    }
                }
            }
            // nur die nächsten Felder verbinden (max. 3, kaum weiter als das nächste) – offene Plätze verbinden sonst alles mit allem
            List<Map.Entry<Integer, Integer>> sorted = new ArrayList<>(hits.entrySet());
            sorted.sort(Map.Entry.comparingByValue());
            if (sorted.isEmpty()) continue;
            int d0 = sorted.get(0).getValue();
            for (int k = 0; k < Math.min(3, sorted.size()); k++) {
                if (sorted.get(k).getValue() > d0 * 1.5 + 2) break;
                int o = sorted.get(k).getKey();
                adj.get(i).add(o);
                adj.get(o).add(i);
            }
        }
        s.board.nodes.clear();
        s.board.nodes.addAll(nodes);
        s.board.start = 0;
        s.undirected = adj;
        s.last = nodes.size() - 1;
        int lonely = 0;
        for (Set<Integer> a : adj.values()) if (a.isEmpty()) lonely++;
        Msg.send(p, "<ok>" + nodes.size() + " Felder erkannt" + (lonely > 0 ? " <bad>(" + lonely + " ohne Verbindung – ggf. /mp board remove)" : "")
                + "<ok>. Jetzt aufs Startfeld stellen, zum nächsten Feld schauen und <txt>/mp board orient<ok>.");
    }

    /** Ungerichtete Scan-Verbindungen übernehmen: freies Laufen (nur das letzte Feld ist gesperrt) */
    private static void makeFree(Session s) {
        CustomBoard b = s.board;
        for (int i = 0; i < b.nodes.size(); i++) {
            b.nodes.get(i).next.clear();
            b.nodes.get(i).next.addAll(s.undirected.getOrDefault(i, Set.of()));
        }
        b.freeWalk = true;
        s.undirected = null;
    }

    // ── Laufrichtung ─────────────────────────────────────────────

    /**
     * Hauptrunde vom Startfeld aus ablaufen (an Kreuzungen geradeaus), danach jede übrige Kette (Abkürzung)
     * von dem Rundenfeld aus ausrichten, das früher in der Runde kommt.
     */
    private void orient(Player p, Session s) {
        CustomBoard b = s.board;
        Map<Integer, Set<Integer>> adj = s.undirected;
        if (adj == null) {
            adj = new HashMap<>();
            for (int i = 0; i < b.nodes.size(); i++) adj.put(i, new HashSet<>());
            for (int i = 0; i < b.nodes.size(); i++)
                for (int n : b.nodes.get(i).next) {
                    adj.get(i).add(n);
                    adj.get(n).add(i);
                }
        }
        int start = here(p, b);
        if (start < 0) {
            Msg.send(p, "<bad>Stell dich auf das Startfeld.");
            return;
        }
        Vector look = p.getLocation().getDirection().setY(0).normalize();
        int first = -1;
        double bestDot = -2;
        for (int n : adj.getOrDefault(start, Set.of())) {
            CustomBoard.Node a = b.nodes.get(start), c = b.nodes.get(n);
            Vector d = new Vector(c.x - a.x, 0, c.z - a.z).normalize();
            if (d.dot(look) > bestDot) {
                bestDot = d.dot(look);
                first = n;
            }
        }
        if (first < 0) {
            Msg.send(p, "<bad>Das Startfeld hat keine Nachbarn.");
            return;
        }
        Map<Integer, List<Integer>> out = new HashMap<>();
        Set<Long> used = new HashSet<>();
        List<Integer> loop = new ArrayList<>(List.of(start));
        int prev = start, cur = first;
        out.computeIfAbsent(start, k -> new ArrayList<>()).add(first);
        used.add(edge(start, first));
        while (cur != start && loop.size() <= b.nodes.size()) {
            loop.add(cur);
            int next = -1;
            double best = -3;
            CustomBoard.Node pn = b.nodes.get(prev), cn = b.nodes.get(cur);
            Vector heading = new Vector(cn.x - pn.x, 0, cn.z - pn.z);
            if (heading.lengthSquared() > 0) heading.normalize();
            for (int n : adj.getOrDefault(cur, Set.of())) {
                if (n == prev || used.contains(edge(cur, n))) continue;
                if (loop.contains(n) && n != start) continue;
                CustomBoard.Node nn = b.nodes.get(n);
                Vector d = new Vector(nn.x - cn.x, 0, nn.z - cn.z);
                if (d.lengthSquared() > 0) d.normalize();
                double dot = d.dot(heading) + (n == start ? 0.5 : 0);
                if (dot > best) {
                    best = dot;
                    next = n;
                }
            }
            if (next < 0) break;
            out.computeIfAbsent(cur, k -> new ArrayList<>()).add(next);
            used.add(edge(cur, next));
            prev = cur;
            cur = next;
        }
        boolean closed = cur == start;
        Map<Integer, Integer> loopPos = new HashMap<>();
        for (int i = 0; i < loop.size(); i++) loopPos.put(loop.get(i), i);
        // übrige Ketten zwischen Rundenfeldern ausrichten
        for (int u : loop) {
            for (int n : adj.getOrDefault(u, Set.of())) {
                if (used.contains(edge(u, n))) continue;
                List<Integer> chain = new ArrayList<>(List.of(u));
                int pr = u, c = n;
                Set<Long> chainEdges = new HashSet<>(Set.of(edge(u, n)));
                while (!loopPos.containsKey(c) && chain.size() < 200) {
                    chain.add(c);
                    int nx = -1;
                    for (int m : adj.getOrDefault(c, Set.of())) {
                        if (m != pr && !used.contains(edge(c, m)) && !chainEdges.contains(edge(c, m))) {
                            nx = m;
                            break;
                        }
                    }
                    if (nx < 0) break;
                    chainEdges.add(edge(c, nx));
                    pr = c;
                    c = nx;
                }
                if (!loopPos.containsKey(c)) continue; // Sackgasse – ignorieren
                chain.add(c);
                if (loopPos.get(chain.get(0)) > loopPos.get(c)) java.util.Collections.reverse(chain);
                for (int i = 0; i + 1 < chain.size(); i++) {
                    out.computeIfAbsent(chain.get(i), k -> new ArrayList<>()).add(chain.get(i + 1));
                    used.add(edge(chain.get(i), chain.get(i + 1)));
                }
            }
        }
        for (int i = 0; i < b.nodes.size(); i++) {
            b.nodes.get(i).next.clear();
            b.nodes.get(i).next.addAll(out.getOrDefault(i, List.of()));
        }
        b.start = start;
        b.nodes.get(start).type = FieldType.START;
        s.undirected = null;
        int off = b.nodes.size() - (int) b.nodes.stream().filter(n -> !n.next.isEmpty()).count();
        Msg.send(p, (closed ? "<ok>Runde geschlossen" : "<bad>Runde nicht geschlossen – prüfe die Wege") + " <dim>· <txt>" + loop.size()
                + " <mut>Felder in der Hauptrunde" + (off > 0 ? " <bad>· " + off + " Felder ohne Nachfolger" : "") + " <dim>– dann /mp board save");
        show(p, s);
    }

    private static long edge(int a, int b) {
        return ((long) Math.min(a, b) << 32) | Math.max(a, b);
    }
}
