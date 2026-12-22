package de.crafterteam.marioparty.board;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Eigenes Brett auf einer importierten Map (plugins/MarioParty/boards/&lt;id&gt;.yml), angelegt mit dem Brett-Editor.
 * Felder: Mittelpunkt (Block, auf dem man steht), Feldart und Nachfolger.
 */
public final class CustomBoard implements BoardDef {

    public static final class Node {
        public int x, y, z;
        public FieldType type;
        public List<Integer> next = new ArrayList<>();

        public Node(int x, int y, int z, FieldType type) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.type = type;
        }
    }

    public final String id;
    public String display, color = "<#A78BFA>", world;
    public Material icon = Material.FILLED_MAP;
    /** Radius, in dem ein Spieler als "auf dem Feld" gilt */
    public double radius = 1.6;
    /** Feld-Beschriftungen anzeigen */
    public boolean labels = true;
    public int start;
    /** Freies Laufen: Verbindungen gelten in beide Richtungen, nur das zuletzt besuchte Feld ist gesperrt (Voxel-Party-Stil) */
    public boolean freeWalk;
    /** Teleporter-Paare (x, y, z, x2, y2, z2) – z. B. Röhren/Leitern zwischen Ebenen */
    public final List<double[]> teleports = new ArrayList<>();
    /** Brett-Ereignisse (leer = alle), z. B. COIN_RAIN, SALE, LUCKY_ROUND, LAVA, TAX, SHUFFLE, STAR_MOVE, STAR_SALE */
    public final List<String> events = new ArrayList<>();
    /** Musik-Thema (pilzwald, wueste, eisgipfel, vulkan, geisterschloss, stadt) – leer = automatisch */
    public String music = "";
    /** Wettrennen-Modus (wer zuerst im Ziel ist, gewinnt) und Zielfeld (-1 = automatisch: am weitesten vom Start) */
    public boolean race;
    public int goal = -1;
    public final List<Node> nodes = new ArrayList<>();

    public CustomBoard(String id, String world) {
        this.id = id.toLowerCase(Locale.ROOT);
        this.display = id;
        this.world = world;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String display() {
        return display;
    }

    @Override
    public String color() {
        return color;
    }

    @Override
    public Material icon() {
        return icon;
    }

    @Override
    public boolean custom() {
        return true;
    }

    /** Spielbar: mindestens 6 Felder, jedes hat einen Nachfolger */
    public String problem() {
        if (nodes.size() < 6) return "mindestens 6 Felder nötig (" + nodes.size() + ")";
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).next.isEmpty()) return "Feld #" + i + " hat keinen Nachfolger";
            for (int n : nodes.get(i).next) if (n < 0 || n >= nodes.size()) return "Feld #" + i + " zeigt auf ein fehlendes Feld";
        }
        if (start < 0 || start >= nodes.size()) return "kein Startfeld";
        if (freeWalk) return null;
        return null;
    }

    public static CustomBoard load(File f) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        String id = f.getName().replaceFirst("\\.yml$", "");
        CustomBoard b = new CustomBoard(id, y.getString("world", "world"));
        b.display = y.getString("display", id);
        b.color = y.getString("color", b.color);
        Material icon = Material.matchMaterial(y.getString("icon", "FILLED_MAP"));
        if (icon != null) b.icon = icon;
        b.radius = y.getDouble("field-radius", 1.6);
        b.labels = y.getBoolean("labels", true);
        b.start = y.getInt("start", 0);
        b.freeWalk = y.getBoolean("free-walk", false);
        b.events.addAll(y.getStringList("events"));
        b.music = y.getString("music", "");
        b.race = y.getBoolean("race", false);
        b.goal = y.getInt("goal", -1);
        for (Object o : y.getList("teleports", List.of())) {
            if (!(o instanceof List<?> l) || l.size() < 6) continue;
            double[] t = new double[6];
            for (int i = 0; i < 6; i++) t[i] = Double.parseDouble(String.valueOf(l.get(i)));
            b.teleports.add(t);
        }
        List<?> list = y.getList("fields", List.of());
        for (Object o : list) {
            if (!(o instanceof java.util.Map<?, ?> m)) continue;
            FieldType t;
            try {
                t = FieldType.valueOf(String.valueOf(m.get("type")).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                t = FieldType.BLUE;
            }
            Node n = new Node(num(m.get("x")), num(m.get("y")), num(m.get("z")), t);
            if (m.get("next") instanceof List<?> nx) for (Object v : nx) n.next.add(num(v));
            b.nodes.add(n);
        }
        return b;
    }

    private static int num(Object o) {
        return o instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(o).trim());
    }

    public void save(File f) throws IOException {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Brett \"" + display + "\" – angelegt mit /mp board. Felder: Mittelpunkt (Block unter den Füßen +1),",
                "type (START, BLUE, RED, EVENT, SHOP, DUEL, GHOST, DRAGON) und next (Nachfolger, 2 = Abzweigung)."));
        y.set("display", display);
        y.set("color", color);
        y.set("icon", icon.name());
        y.set("world", world);
        y.set("field-radius", radius);
        y.set("labels", labels);
        y.set("start", start);
        y.set("free-walk", freeWalk);
        if (!events.isEmpty()) y.set("events", events);
        if (!music.isBlank()) y.set("music", music);
        if (race) y.set("race", true);
        if (goal >= 0) y.set("goal", goal);
        List<List<Double>> tps = new ArrayList<>();
        for (double[] t : teleports) {
            List<Double> l = new ArrayList<>();
            for (double v : t) l.add(v);
            tps.add(l);
        }
        y.set("teleports", tps);
        List<java.util.Map<String, Object>> list = new ArrayList<>();
        for (Node n : nodes) {
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("x", n.x);
            m.put("y", n.y);
            m.put("z", n.z);
            m.put("type", n.type.name());
            m.put("next", new ArrayList<>(n.next));
            list.add(m);
        }
        y.set("fields", list);
        y.save(f);
    }
}
