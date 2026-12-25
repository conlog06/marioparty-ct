package de.crafterteam.marioparty.board;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapPalette;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

/** Brett-Vorschau als Karte in der Hand: Felder als farbige Punkte, Start grün. */
public final class MapPreview {

    private final MarioParty plugin;
    private final Map<String, MapView> views = new HashMap<>();

    public MapPreview(MarioParty plugin) {
        this.plugin = plugin;
    }

    public ItemStack item(BoardDef def, String lore) {
        ItemStack it = Items.make(Material.FILLED_MAP, "preview", def.color() + "<b>Vorschau: " + def.display(), lore, "", "<dim>In die Hand nehmen zum Ansehen");
        MapView view = view(def);
        if (view != null) it.editMeta(MapMeta.class, m -> m.setMapView(view));
        return it;
    }

    private MapView view(BoardDef def) {
        MapView v = views.get(def.id());
        if (v != null) return v;
        if (Bukkit.getWorlds().isEmpty()) return null;
        v = Bukkit.createMap(Bukkit.getWorlds().get(0));
        for (MapRenderer r : v.getRenderers()) v.removeRenderer(r);
        v.setTrackingPosition(false);
        v.setUnlimitedTracking(false);
        v.addRenderer(new Renderer(def));
        views.put(def.id(), v);
        return v;
    }

    private final class Renderer extends MapRenderer {
        private final BoardDef def;
        private boolean done;

        Renderer(BoardDef def) {
            super(false);
            this.def = def;
        }

        @SuppressWarnings("deprecation")
        @Override
        public void render(MapView map, MapCanvas canvas, Player player) {
            if (done) return;
            done = true;
            byte bg = MapPalette.matchColor(new Color(28, 30, 38));
            for (int x = 0; x < 128; x++) for (int y = 0; y < 128; y++) canvas.setPixel(x, y, bg);
            if (def instanceof BoardMap m) {
                int w = m.width(), h = m.height();
                double s = Math.min(120.0 / Math.max(1, w), 120.0 / Math.max(1, h));
                int ox = (int) ((128 - w * s) / 2), oy = (int) ((128 - h * s) / 2);
                byte path = MapPalette.matchColor(new Color(90, 140, 255)), sc = MapPalette.matchColor(new Color(255, 200, 60)),
                        start = MapPalette.matchColor(new Color(80, 220, 110));
                for (int x = 0; x < w; x++)
                    for (int y = 0; y < h; y++) {
                        char c = m.at(x, y);
                        if (c == '.' || c == ' ') continue;
                        byte col = c == 'S' ? start : c == 'o' ? sc : path;
                        fill(canvas, ox + (int) (x * s), oy + (int) (y * s), Math.max(2, (int) s - 1), col);
                    }
                return;
            }
            CustomBoard cb = plugin.boards().custom(def.id());
            if (cb == null || cb.nodes.isEmpty()) return;
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (CustomBoard.Node n : cb.nodes) {
                minX = Math.min(minX, n.x);
                maxX = Math.max(maxX, n.x);
                minZ = Math.min(minZ, n.z);
                maxZ = Math.max(maxZ, n.z);
            }
            double s = Math.min(118.0 / Math.max(1, maxX - minX), 118.0 / Math.max(1, maxZ - minZ));
            byte line = MapPalette.matchColor(new Color(70, 70, 85));
            for (CustomBoard.Node n : cb.nodes)
                for (int j : n.next) {
                    if (j < 0 || j >= cb.nodes.size()) continue;
                    CustomBoard.Node o = cb.nodes.get(j);
                    int x0 = 5 + (int) ((n.x - minX) * s), y0 = 5 + (int) ((n.z - minZ) * s), x1 = 5 + (int) ((o.x - minX) * s), y1 = 5 + (int) ((o.z - minZ) * s);
                    int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
                    for (int i = 0; i <= steps; i++) {
                        int px = x0 + (steps == 0 ? 0 : (x1 - x0) * i / steps), py = y0 + (steps == 0 ? 0 : (y1 - y0) * i / steps);
                        if (px >= 0 && px < 128 && py >= 0 && py < 128) canvas.setPixel(px, py, line);
                    }
                }
            for (int i = 0; i < cb.nodes.size(); i++) {
                CustomBoard.Node n = cb.nodes.get(i);
                Color c = i == cb.start ? new Color(80, 220, 110) : i == cb.goal ? new Color(255, 255, 255) : color(n.type);
                fill(canvas, 4 + (int) ((n.x - minX) * s), 4 + (int) ((n.z - minZ) * s), i == cb.start ? 4 : 3, MapPalette.matchColor(c));
            }
        }
    }

    private static Color color(FieldType t) {
        return switch (t) {
            case RED -> new Color(230, 60, 60);
            case EVENT -> new Color(90, 220, 90);
            case DUEL -> new Color(240, 140, 40);
            case LUCKY -> new Color(250, 150, 200);
            case UNLUCKY -> new Color(150, 80, 210);
            case CHANCE -> new Color(250, 220, 80);
            case GHOST -> new Color(200, 180, 250);
            case DRAGON -> new Color(150, 30, 30);
            case SHOP -> new Color(60, 200, 200);
            default -> new Color(90, 140, 255);
        };
    }

    @SuppressWarnings("deprecation")
    private static void fill(MapCanvas c, int x, int y, int size, byte col) {
        for (int dx = 0; dx < size; dx++)
            for (int dy = 0; dy < size; dy++)
                if (x + dx >= 0 && x + dx < 128 && y + dy >= 0 && y + dy < 128) c.setPixel(x + dx, y + dy, col);
    }
}
