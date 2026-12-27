package de.crafterteam.marioparty.board;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import de.crafterteam.marioparty.world.PartyWorld;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Ein Spielbrett als Graph: Hauptrunde + Abkürzungen (Abzweigungen), Stern und Schilder.
 * Eingebaute Bretter werden bei jedem Spiel frisch gebaut: runde Felder mit Rand, Wege mit Begrenzung (Mauer + unsichtbare Barriere),
 * damit man selbst über das Brett laufen kann. Eigene Bretter liegen auf einer importierten Map (siehe {@link CustomBoard}).
 */
public final class Board {

    public static final String TAG = "marioparty";
    /** Bereich relativ zum Ursprung, der vor dem Bauen geleert wird (passt für alle Bretter) */
    private static final int MIN = -12, MAX_X = 100, MAX_Z = 70;
    /** Rasterabstand eingebauter Bretter: Feld (5×5 rund) + Rand + 1 Block Weg + Rand */
    private static final int S = 8;

    private final MarioParty plugin;
    private final BoardMap map;
    private final CustomBoard custom;
    private final BoardDef def;
    private final Random random;
    private final int ox, oz;
    private World world;
    private int start;
    private final Map<Long, Integer> padCells = new HashMap<>();
    private final List<Field> fields = new ArrayList<>();
    private final List<Entity> entities = new ArrayList<>();
    private int loopSize;
    private int starIndex = -1;
    private ItemDisplay starItem;
    private TextDisplay starText;
    private float starYaw;

    public Board(MarioParty plugin, BoardDef def, long seed, Location origin) {
        this.plugin = plugin;
        this.def = def;
        this.map = def instanceof BoardMap m ? m : null;
        this.custom = def instanceof CustomBoard c ? c : null;
        this.random = new Random(seed);
        this.ox = origin.getBlockX();
        this.oz = origin.getBlockZ();
        if (map != null) {
            world = plugin.world().world();
            layout();
        } else {
            world = plugin.boards().world(custom);
            layoutCustom();
        }
    }

    public BoardDef def() {
        return def;
    }

    public String display() {
        return def.display();
    }

    public String color() {
        return def.color();
    }

    /** Startfeld */
    public int start() {
        return start;
    }

    public World boardWorld() {
        return world;
    }

    /** Feld, auf dem diese Position liegt (oder null) – fürs Selbst-Laufen */
    public Field fieldAt(Location l) {
        if (l.getWorld() != world) return null;
        if (map != null) {
            Integer i = padCells.get(key(l.getBlockX(), l.getBlockZ()));
            if (i == null) return null;
            Field f = fields.get(i);
            return Math.abs(l.getY() - f.y) <= 2.5 ? f : null;
        }
        Field best = null;
        double bestD = custom.radius * custom.radius;
        for (Field f : fields) {
            if (Math.abs(l.getY() - f.y) > 2.5) continue;
            double dx = l.getX() - (f.x + 0.5), dz = l.getZ() - (f.z + 0.5), d = dx * dx + dz * dz;
            if (d <= bestD) {
                bestD = d;
                best = f;
            }
        }
        return best;
    }

    private void layoutCustom() {
        for (int i = 0; i < custom.nodes.size(); i++) {
            CustomBoard.Node n = custom.nodes.get(i);
            fields.add(new Field(i, n.x, n.y, n.z, n.type, false, new Location(world, n.x + 0.5, n.y, n.z + 0.5)));
        }
        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i);
            f.free = custom.freeWalk;
            java.util.Set<Integer> nx = new java.util.LinkedHashSet<>(custom.nodes.get(i).next);
            if (custom.freeWalk) // Verbindungen in beide Richtungen
                for (int j = 0; j < custom.nodes.size(); j++) if (custom.nodes.get(j).next.contains(i)) nx.add(j);
            f.next = nx.stream().mapToInt(Integer::intValue).toArray();
            if (f.next.length == 0) f.next = new int[]{i};
        }
        for (double[] t : custom.teleports)
            teleports.add(new Location[]{new Location(world, t[0], t[1], t[2]), new Location(world, t[3], t[4], t[5])});
        loopSize = fields.size();
        start = custom.start;
    }

    private final List<Location[]> teleports = new ArrayList<>();

    /** Freies Laufen (Verbindungen in beide Richtungen) */
    public boolean free() {
        return custom != null && custom.freeWalk;
    }

    /** Teleporter an dieser Stelle → Ziel (oder null) */
    public Location teleportAt(Location l) {
        for (Location[] t : teleports)
            for (int i = 0; i < 2; i++)
                if (t[i].getWorld() == l.getWorld() && t[i].distanceSquared(l) < 1.6 * 1.6) {
                    Location to = t[1 - i].clone();
                    to.setYaw(l.getYaw());
                    to.setPitch(l.getPitch());
                    return to;
                }
        return null;
    }

    /** Mögliche nächste Felder: gerichtet = next, frei = alle Nachbarn außer dem vorherigen */
    public int[] forward(int field, int prev) {
        int[] n = field(field).next;
        if (!free() || prev < 0) return n;
        int[] f = java.util.Arrays.stream(n).filter(v -> v != prev).toArray();
        return f.length == 0 ? n : f;
    }

    public int size() {
        return fields.size();
    }

    public Field field(int index) {
        if (index >= 0 && index < fields.size()) return fields.get(index);
        return fields.get(Math.floorMod(index, loopSize));
    }

    public List<Field> fields() {
        return fields;
    }

    public int starIndex() {
        return starIndex;
    }

    /** Standard-Nachfolger (Hauptweg) */
    public int next(int index) {
        return field(index).next[0];
    }

    /** Ein Vorgänger (für die Warp-Röhre) */
    public int prev(int index) {
        for (Field f : fields) for (int n : f.next) if (n == index) return f.index;
        return Math.floorMod(index - 1, loopSize);
    }

    /** Ein Feld zurück (Vorgänger, bei freien Brettern ein Nachbar) */
    public int back(int index) {
        int p = prev(index);
        return p >= 0 ? p : index;
    }

    /** n Felder auf dem Hauptweg vorwärts */
    public int advance(int index, int steps) {
        int i = index;
        for (int s = 0; s < steps; s++) i = next(i);
        return i;
    }

    /** Kürzeste Schrittzahl von from nach to (Breitensuche) */
    public int distance(int from, int to) {
        if (from == to) return 0;
        if (to < 0 || to >= fields.size() || from < 0 || from >= fields.size()) return Integer.MAX_VALUE;
        int d = distancesTo(to)[from];
        return d < 0 ? Integer.MAX_VALUE : d;
    }

    // Performance: Abstände zu einem Ziel werden einmal per Rückwärts-Suche berechnet und gemerkt
    private final Map<Integer, int[]> distCache = new HashMap<>();
    private int[][] reverse;
    private int cacheSize = -1;

    private int[] distancesTo(int to) {
        if (cacheSize != fields.size()) {
            distCache.clear();
            reverse = null;
            cacheSize = fields.size();
        }
        int[] cached = distCache.get(to);
        if (cached != null) return cached;
        if (reverse == null) {
            List<List<Integer>> rev = new ArrayList<>();
            for (int i = 0; i < fields.size(); i++) rev.add(new ArrayList<>());
            for (Field f : fields) for (int n : f.next) if (n >= 0 && n < fields.size()) rev.get(n).add(f.index);
            reverse = new int[fields.size()][];
            for (int i = 0; i < fields.size(); i++) reverse[i] = rev.get(i).stream().mapToInt(Integer::intValue).toArray();
        }
        int[] dist = new int[fields.size()];
        Arrays.fill(dist, -1);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        dist[to] = 0;
        q.add(to);
        while (!q.isEmpty()) {
            int c = q.poll();
            for (int p : reverse[c]) {
                if (dist[p] >= 0) continue;
                dist[p] = dist[c] + 1;
                q.add(p);
            }
        }
        distCache.put(to, dist);
        return dist;
    }

    private World world() {
        return world;
    }

    // ── Aufbau ───────────────────────────────────────────────────

    /** Hauptrunde ablaufen, Abkürzungen anhängen, Feldarten verteilen. */
    private void layout() {
        int sx = -1, sy = -1;
        for (int y = 0; y < map.height(); y++)
            for (int x = 0; x < map.width(); x++)
                if (map.at(x, y) == 'S') {
                    sx = x;
                    sy = y;
                }
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        List<int[]> loop = new ArrayList<>();
        int px = Integer.MIN_VALUE, py = Integer.MIN_VALUE, cx = sx, cy = sy;
        loop.add(new int[]{cx, cy});
        for (int guard = 0; guard < 500; guard++) {
            int nx = Integer.MIN_VALUE, ny = 0;
            for (int[] d : dirs) {
                int tx = cx + d[0], ty = cy + d[1];
                if (map.loop(tx, ty) && !(tx == px && ty == py)) {
                    nx = tx;
                    ny = ty;
                    break;
                }
            }
            if (nx == Integer.MIN_VALUE || (nx == sx && ny == sy)) break;
            px = cx;
            py = cy;
            cx = nx;
            cy = ny;
            loop.add(new int[]{cx, cy});
        }
        loopSize = loop.size();
        Map<Long, Integer> loopIndex = new HashMap<>();
        int shop1 = loopSize / 3, shop2 = 2 * loopSize / 3;
        for (int i = 0; i < loopSize; i++) {
            int[] c = loop.get(i);
            loopIndex.put(key(c[0], c[1]), i);
            FieldType t = i == 0 ? FieldType.START : i == shop1 || i == shop2 ? FieldType.SHOP : randomType(false);
            add(c[0], c[1], t, false);
        }
        for (int i = 0; i < loopSize; i++) fields.get(i).next = new int[]{(i + 1) % loopSize};

        // Abkürzungen: zusammenhängende 'o'-Ketten
        Set<Long> seen = new HashSet<>();
        for (int y = 0; y < map.height(); y++)
            for (int x = 0; x < map.width(); x++) {
                if (!map.shortcut(x, y) || seen.contains(key(x, y))) continue;
                List<int[]> chain = new ArrayList<>();
                ArrayDeque<int[]> q = new ArrayDeque<>();
                q.add(new int[]{x, y});
                seen.add(key(x, y));
                while (!q.isEmpty()) {
                    int[] c = q.poll();
                    chain.add(c);
                    for (int[] d : dirs) {
                        int tx = c[0] + d[0], ty = c[1] + d[1];
                        if (map.shortcut(tx, ty) && seen.add(key(tx, ty))) q.add(new int[]{tx, ty});
                    }
                }
                attachShortcut(chain, loopIndex, dirs);
            }
    }

    private void attachShortcut(List<int[]> chain, Map<Long, Integer> loopIndex, int[][] dirs) {
        List<int[]> ends = new ArrayList<>(); // {chainX, chainY, loopIndex}
        for (int[] c : chain)
            for (int[] d : dirs) {
                Integer li = loopIndex.get(key(c[0] + d[0], c[1] + d[1]));
                if (li != null) ends.add(new int[]{c[0], c[1], li});
            }
        if (ends.size() != 2) return;
        ends.sort((a, b) -> Integer.compare(a[2], b[2]));
        int[] from = ends.get(0), to = ends.get(1);
        List<int[]> ordered = new ArrayList<>();
        Set<Long> done = new HashSet<>();
        int[] cur = {from[0], from[1]};
        while (cur != null) {
            ordered.add(cur);
            done.add(key(cur[0], cur[1]));
            int[] nxt = null;
            for (int[] c : chain) {
                if (done.contains(key(c[0], c[1]))) continue;
                if (Math.abs(c[0] - cur[0]) + Math.abs(c[1] - cur[1]) == 1) {
                    nxt = c;
                    break;
                }
            }
            cur = nxt;
        }
        int first = fields.size();
        for (int[] c : ordered) add(c[0], c[1], randomType(true), true);
        for (int i = first; i < fields.size(); i++) fields.get(i).next = new int[]{i + 1 < fields.size() ? i + 1 : to[2]};
        Field junction = fields.get(from[2]);
        junction.next = new int[]{junction.next[0], first};
    }

    private void add(int gx, int gy, FieldType t, boolean shortcut) {
        int bx = ox + gx * S + 3, bz = oz + gy * S + 3;
        fields.add(new Field(fields.size(), bx, PartyWorld.Y + 1, bz, t, shortcut, new Location(world, bx + 0.5, PartyWorld.Y + 1, bz + 0.5)));
    }

    private FieldType randomType(boolean shortcut) {
        int r = random.nextInt(100);
        if (shortcut) return r < 25 ? FieldType.RED : r < 55 ? FieldType.DRAGON : r < 75 ? FieldType.GHOST : FieldType.EVENT;
        return r < 44 ? FieldType.BLUE : r < 58 ? FieldType.RED : r < 68 ? FieldType.EVENT : r < 74 ? FieldType.DUEL
                : r < 79 ? FieldType.GHOST : r < 83 ? FieldType.DRAGON : r < 90 ? FieldType.LUCKY : r < 96 ? FieldType.UNLUCKY : FieldType.CHANCE;
    }

    /** Bereich leeren, Brett bauen, Schilder setzen. done läuft im Hauptthread, wenn alles steht. */
    public void build(Runnable done) {
        if (custom != null) {
            buildCustom(done);
            return;
        }
        World w = world();
        Builder b = plugin.builder();
        int y = PartyWorld.Y;
        for (int cx = (ox + MIN) >> 4; cx <= (ox + MAX_X) >> 4; cx++)
            for (int cz = (oz + MIN) >> 4; cz <= (oz + MAX_Z) >> 4; cz++) w.addPluginChunkTicket(cx, cz, plugin);
        wipeEntities(w, ox, oz);
        b.fill(w, ox + MIN, y - 3, oz + MIN, ox + MAX_X, y + 14, oz + MAX_Z, Material.AIR);

        int x1 = ox - 5, z1 = oz - 5, x2 = ox + (map.width() - 1) * S + 11, z2 = oz + (map.height() - 1) * S + 11;
        Set<Long> path = new HashSet<>();
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                int ex = Math.min(x - x1, x2 - x), ez = Math.min(z - z1, z2 - z);
                if (ex + ez < 3) continue;
                b.set(w, x, y - 2, z, map.under);
                b.set(w, x, y - 1, z, map.under);
                b.set(w, x, y, z, map.ground);
            }
        Material wall = wall(), barrier = Material.BARRIER;
        // Öffnungen jedes Feldes: Richtungen zu Nachfolgern und Vorgängern
        Map<Integer, Set<Long>> openings = new HashMap<>();
        for (Field a : fields)
            for (int n : a.next) {
                Field c = fields.get(n);
                openings.computeIfAbsent(a.index, k -> new HashSet<>()).add(dir(c.x - a.x, c.z - a.z));
                openings.computeIfAbsent(c.index, k -> new HashSet<>()).add(dir(a.x - c.x, a.z - c.z));
            }
        Set<Long> walls = new HashSet<>(), floor = new HashSet<>();
        for (Field f : fields) {
            Set<Long> open = openings.getOrDefault(f.index, Set.of());
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    int d = Math.max(Math.abs(dx), Math.abs(dz));
                    long k = key(f.x + dx, f.z + dz);
                    mark(path, f.x + dx, f.z + dz);
                    if (d <= 2) {
                        boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                        b.set(w, f.x + dx, y, f.z + dz, corner ? pathFloor(f.shortcut) : dx == 0 && dz == 0 ? f.type.inner : f.type.outer);
                        floor.add(k);
                        if (!corner) padCells.put(k, f.index);
                    } else {
                        boolean isOpen = false;
                        for (long o : open) {
                            int ox2 = (int) (o >> 32), oz2 = (int) o;
                            if (ox2 != 0 && dx == 3 * ox2 && Math.abs(dz) <= 1 || oz2 != 0 && dz == 3 * oz2 && Math.abs(dx) <= 1) isOpen = true;
                        }
                        if (isOpen) {
                            b.set(w, f.x + dx, y, f.z + dz, pathFloor(f.shortcut));
                            floor.add(k);
                        } else walls.add(k);
                    }
                }
        }
        // Wege zwischen den Feldern (1 Block zwischen den Rändern), seitlich begrenzt
        for (Field a : fields)
            for (int n : a.next) {
                Field c = fields.get(n);
                boolean sc = a.shortcut || c.shortcut;
                int sx = Integer.signum(c.x - a.x), sz = Integer.signum(c.z - a.z);
                for (int step = 4; step <= S - 4; step++) {
                    int mx = a.x + sx * step, mz = a.z + sz * step;
                    for (int o = -2; o <= 2; o++) {
                        int x = mx + (sx == 0 ? o : 0), z = mz + (sz == 0 ? o : 0);
                        mark(path, x, z);
                        if (Math.abs(o) <= 1) {
                            b.set(w, x, y, z, pathFloor(sc));
                            floor.add(key(x, z));
                        } else walls.add(key(x, z));
                    }
                }
            }
        walls.removeAll(floor);
        for (long k : walls) {
            int x = (int) (k >> 32), z = (int) k;
            b.set(w, x, y + 1, z, wall);
            b.set(w, x, y + 2, z, barrier);
            b.set(w, x, y + 3, z, barrier);
        }
        // Laternen auf den Ecken der Ränder
        for (Field f : fields)
            for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}})
                if (walls.contains(key(f.x + c[0], f.z + c[1]))) b.set(w, f.x + c[0], y + 2, f.z + c[1], lamp());
        decorate(b, w, x1, z1, x2, z2, path);
        b.then(() -> {
            for (Field f : fields) label(f);
            done.run();
        });
    }

    private void buildCustom(Runnable done) {
        World w = world();
        if (w == null) {
            plugin.getLogger().warning("Welt " + custom.world + " für Brett " + custom.id + " nicht gefunden!");
            done.run();
            return;
        }
        for (Field f : fields) {
            w.addPluginChunkTicket(f.x >> 4, f.z >> 4, plugin);
            if (custom.labels) label(f);
        }
        done.run();
    }

    private static long dir(int dx, int dz) {
        return ((long) Integer.signum(dx) << 32) ^ (Integer.signum(dz) & 0xffffffffL);
    }

    private Material wall() {
        return switch (map) {
            case PILZWALD -> Material.STRIPPED_OAK_LOG;
            case WUESTE -> Material.CUT_SANDSTONE;
            case EISGIPFEL -> Material.POLISHED_DIORITE;
            case VULKAN -> Material.POLISHED_BLACKSTONE_BRICKS;
            case GEISTERSCHLOSS -> Material.DEEPSLATE_BRICKS;
            case STADT -> Material.SMOOTH_QUARTZ;
        };
    }

    private Material lamp() {
        return switch (map) {
            case GEISTERSCHLOSS, VULKAN -> Material.SOUL_LANTERN;
            default -> Material.LANTERN;
        };
    }

    private Material pathFloor(boolean shortcut) {
        return shortcut ? shortcutPath() : map.path;
    }

    private Material shortcutPath() {
        return switch (map) {
            case PILZWALD -> Material.MOSSY_COBBLESTONE;
            case WUESTE -> Material.CHISELED_RED_SANDSTONE;
            case EISGIPFEL -> Material.PACKED_ICE;
            case VULKAN -> Material.MAGMA_BLOCK;
            case GEISTERSCHLOSS -> Material.SOUL_SOIL;
            case STADT -> Material.GOLD_BLOCK;
        };
    }

    private static void mark(Set<Long> set, int x, int z) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) set.add(key(x + dx, z + dz));
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private void decorate(Builder b, World w, int x1, int z1, int x2, int z2, Set<Long> path) {
        int y = PartyWorld.Y;
        Set<Long> used = new HashSet<>();
        for (int x = x1 + 2; x <= x2 - 2; x++)
            for (int z = z1 + 2; z <= z2 - 2; z++) {
                if (path.contains(key(x, z)) || used.contains(key(x, z))) continue;
                int r = random.nextInt(1000);
                if (r < 22) {
                    int rad = bigDeco(b, w, x, y, z, path);
                    for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) used.add(key(x + dx, z + dz));
                } else if (r < 150) {
                    small(b, w, x, y, z);
                }
            }
    }

    private void small(Builder b, World w, int x, int y, int z) {
        Material m = switch (map) {
            case PILZWALD -> pick(Material.RED_MUSHROOM, Material.BROWN_MUSHROOM, Material.POPPY, Material.DANDELION,
                    Material.SHORT_GRASS, Material.SHORT_GRASS);
            case WUESTE -> pick(Material.DEAD_BUSH, Material.SHORT_DRY_GRASS);
            case EISGIPFEL -> pick(Material.SWEET_BERRY_BUSH, Material.SNOW, Material.SNOW);
            case VULKAN -> {
                if (random.nextInt(4) == 0) {
                    b.set(w, x, y, z, Material.MAGMA_BLOCK);
                    yield null;
                }
                yield pick(Material.CRIMSON_ROOTS, Material.DEAD_BUSH, Material.NETHER_SPROUTS);
            }
            case GEISTERSCHLOSS -> pick(Material.DEAD_BUSH, Material.COBWEB, Material.BROWN_MUSHROOM, Material.SHORT_GRASS);
            case STADT -> pick(Material.POPPY, Material.CORNFLOWER, Material.OXEYE_DAISY, Material.SHORT_GRASS, Material.SHORT_GRASS);
        };
        if (m != null) b.set(w, x, y + 1, z, m);
    }

    private Material pick(Material... ms) {
        return ms[random.nextInt(ms.length)];
    }

    /** @return belegter Radius */
    private int bigDeco(Builder b, World w, int x, int y, int z, Set<Long> path) {
        switch (map) {
            case PILZWALD -> {
                if (random.nextBoolean()) tree(b, w, x, y, z, Material.OAK_LOG, Material.OAK_LEAVES);
                else mushroom(b, w, x, y, z);
            }
            case WUESTE -> {
                if (random.nextInt(3) > 0) b.fill(w, x, y + 1, z, x, y + 1 + random.nextInt(3), z, Material.CACTUS);
                else {
                    int h = 2 + random.nextInt(3);
                    b.fill(w, x, y + 1, z, x, y + h, z, Material.CUT_SANDSTONE);
                    b.set(w, x, y + h + 1, z, Material.CHISELED_SANDSTONE);
                }
            }
            case EISGIPFEL -> {
                if (random.nextBoolean()) tree(b, w, x, y, z, Material.SPRUCE_LOG, Material.SPRUCE_LEAVES);
                else spike(b, w, x, y, z, Material.PACKED_ICE, Material.BLUE_ICE);
            }
            case VULKAN -> {
                int r = random.nextInt(3);
                if (r == 0) spike(b, w, x, y, z, Material.BASALT, Material.MAGMA_BLOCK);
                else if (r == 1) {
                    for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) b.set(w, x + dx, y, z + dz, Material.LAVA);
                } else b.fill(w, x, y + 1, z, x, y + 2 + random.nextInt(3), z, Material.POLISHED_BASALT);
            }
            case GEISTERSCHLOSS -> {
                int r = random.nextInt(3);
                if (r == 0) {
                    int h = 3 + random.nextInt(3);
                    b.fill(w, x, y + 1, z, x, y + h, z, Material.DARK_OAK_LOG);
                    b.set(w, x + 1, y + h - 1, z, Material.DARK_OAK_LOG);
                    b.set(w, x - 1, y + h, z, Material.DARK_OAK_LOG);
                } else if (r == 1) {
                    b.set(w, x, y + 1, z, Material.COBBLESTONE_WALL);
                    b.set(w, x, y + 2, z, Material.MOSSY_COBBLESTONE_WALL);
                    b.set(w, x, y + 1, z + 1, Material.SKELETON_SKULL);
                } else {
                    b.fill(w, x, y + 1, z, x, y + 2, z, Material.DEEPSLATE_BRICK_WALL);
                    b.set(w, x, y + 3, z, Material.SOUL_LANTERN);
                }
            }
            case STADT -> {
                int r = random.nextInt(4);
                if (r == 0 && clear(path, x, z, 4)) {
                    house(b, w, x, y, z);
                    return 4;
                } else if (r == 1) {
                    b.fill(w, x, y + 1, z, x, y + 3, z, Material.STONE_BRICK_WALL);
                    b.set(w, x, y + 4, z, Material.LANTERN);
                } else if (r == 2) {
                    b.fill(w, x, y + 1, z, x, y + 2, z, Material.QUARTZ_PILLAR);
                    BlockData head = Material.DRAGON_HEAD.createBlockData();
                    if (head instanceof Rotatable rot) rot.setRotation(BlockFace.values()[random.nextInt(4)]);
                    b.set(w, x, y + 3, z, head);
                } else tree(b, w, x, y, z, Material.BIRCH_LOG, Material.BIRCH_LEAVES);
            }
        }
        return 3;
    }

    private static boolean clear(Set<Long> path, int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (path.contains(key(x + dx, z + dz))) return false;
        return true;
    }

    private void house(Builder b, World w, int x, int y, int z) {
        Material[] walls = {Material.WHITE_CONCRETE, Material.BRICKS, Material.LIGHT_BLUE_TERRACOTTA, Material.YELLOW_TERRACOTTA};
        Material wall = walls[random.nextInt(walls.length)];
        b.fill(w, x - 2, y + 1, z - 2, x + 2, y + 3, z + 2, wall);
        b.fill(w, x - 1, y + 1, z - 1, x + 1, y + 3, z + 1, Material.AIR);
        b.set(w, x, y + 1, z - 2, Material.AIR);
        b.set(w, x, y + 2, z - 2, Material.AIR);
        b.set(w, x - 2, y + 2, z, Material.GLASS);
        b.set(w, x + 2, y + 2, z, Material.GLASS);
        BlockData slab = Material.DARK_OAK_SLAB.createBlockData();
        if (slab instanceof Slab s) s.setType(Slab.Type.BOTTOM);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) b.set(w, x + dx, y + 4, z + dz, slab);
        b.fill(w, x - 1, y + 5, z - 1, x + 1, y + 5, z + 1, Material.DARK_OAK_PLANKS);
        b.set(w, x, y + 3, z, Material.GLOWSTONE);
    }

    private void spike(Builder b, World w, int x, int y, int z, Material body, Material top) {
        int h = 3 + random.nextInt(4);
        b.fill(w, x, y + 1, z, x, y + h, z, body);
        b.set(w, x, y + h + 1, z, top);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            b.fill(w, x + d[0], y + 1, z + d[1], x + d[0], y + h / 2, z + d[1], body);
    }

    private void tree(Builder b, World w, int x, int y, int z, Material log, Material leaves) {
        BlockData leaf = leaves.createBlockData();
        if (leaf instanceof Leaves l) l.setPersistent(true);
        int h = 4 + random.nextInt(2);
        for (int ly = y + h - 2; ly <= y + h + 1; ly++) {
            int r = ly >= y + h ? 1 : 2;
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) == r && Math.abs(dz) == r && random.nextBoolean()) continue;
                    b.set(w, x + dx, ly, z + dz, leaf);
                }
        }
        b.fill(w, x, y + 1, z, x, y + h, z, log);
    }

    private void mushroom(Builder b, World w, int x, int y, int z) {
        int h = 3 + random.nextInt(2);
        Material cap = random.nextInt(3) == 0 ? Material.BROWN_MUSHROOM_BLOCK : Material.RED_MUSHROOM_BLOCK;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                if (!(Math.abs(dx) == 2 && Math.abs(dz) == 2)) b.set(w, x + dx, y + h + 1, z + dz, cap);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) b.set(w, x + dx, y + h + 2, z + dz, cap);
        b.fill(w, x, y + 1, z, x, y + h, z, Material.MUSHROOM_STEM);
    }

    // ── Schilder & Stern ─────────────────────────────────────────

    public <T extends Entity> T track(T e) {
        e.addScoreboardTag(TAG);
        entities.add(e);
        return e;
    }

    /** Flach liegende Beschriftung auf dem Feld (von oben lesbar). Abzweigungen bekommen einen Hinweis. */
    private void label(Field f) {
        Location at = new Location(world(), f.x + 0.5, f.y + 0.02, f.z + 0.5, 0f, -90f);
        track(world().spawn(at, TextDisplay.class, t -> {
            t.text(Msg.mm("<b>" + f.type.label));
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setTransformation(new Transformation(new Vector3f(0, -0.28f, 0), new AxisAngle4f(), new Vector3f(2.2f), new AxisAngle4f()));
        }));
        if (f.junction() && !free()) {
            track(world().spawn(f.stand().add(0, 2.6, 0), TextDisplay.class, t -> {
                t.text(Msg.mm("<acc><b>⇄ Abzweigung"));
                t.setBillboard(Display.Billboard.CENTER);
                t.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            }));
        }
    }

    /** Stern auf ein neues zufälliges Feld setzen (nicht Start, Shop, Abzweigung oder avoid). */
    public void placeStar(Set<Integer> avoid) {
        List<Integer> options = new ArrayList<>();
        for (Field f : fields) {
            if (f.type == FieldType.START || f.index == start || f.type == FieldType.SHOP || f.junction() || f.index == starIndex
                    || avoid.contains(f.index)) continue;
            options.add(f.index);
        }
        if (options.isEmpty()) return;
        starIndex = options.get(random.nextInt(options.size()));
        Field f = field(starIndex);
        Location top = f.stand().add(0, 2.4, 0);
        if (starItem == null || !starItem.isValid()) {
            starItem = track(world().spawn(top, ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(Material.NETHER_STAR));
                d.setBillboard(Display.Billboard.FIXED);
                d.setTeleportDuration(2);
                d.setGlowing(true);
                d.setGlowColorOverride(Color.fromRGB(0xFDE047));
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.6f), new AxisAngle4f()));
            }));
            starText = track(world().spawn(top.clone().add(0, 1.1, 0), TextDisplay.class, t -> {
                t.setBillboard(Display.Billboard.CENTER);
                t.setShadowed(true);
                t.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            }));
        } else {
            starItem.teleport(top);
            starText.teleport(top.clone().add(0, 1.1, 0));
        }
        starText.text(Msg.mm("<star><b>★ Stern</b>\n<coin>" + plugin.getConfig().getInt("star-cost", 20) + " Münzen"));
    }

    /** Stern drehen + Lichtsäule (jeden 2. Tick aufrufen). */
    public void tick(int t) {
        if (starItem == null || !starItem.isValid() || starIndex < 0) return;
        starYaw = (starYaw + 9) % 360;
        Location l = starItem.getLocation();
        l.setYaw(starYaw);
        l.setY(field(starIndex).stand().getY() + 2.4 + Math.sin(t / 8.0) * 0.15);
        starItem.teleport(l);
        if (t % 10 == 0) world().spawnParticle(Particle.END_ROD, field(starIndex).stand().add(0, 1.5, 0), 6, 0.3, 1.2, 0.3, 0.01);
    }

    /** Schilder/Stern entfernen, Chunk-Tickets freigeben (Blöcke bleiben bis zum nächsten Aufbau). */
    public void clear() {
        for (Entity e : entities) if (e.isValid()) e.remove();
        entities.clear();
        World w = world();
        if (w == null) return;
        if (custom != null) {
            for (Field f : fields) w.removePluginChunkTicket(f.x >> 4, f.z >> 4, plugin);
            return;
        }
        wipeEntities(w, ox, oz);
        for (int cx = (ox + MIN) >> 4; cx <= (ox + MAX_X) >> 4; cx++)
            for (int cz = (oz + MIN) >> 4; cz <= (oz + MAX_Z) >> 4; cz++) w.removePluginChunkTicket(cx, cz, plugin);
    }

    /** Alle Party-Entities im Brett-Bereich eines Spiels entfernen – auch Reste nach einem Absturz. */
    public static void wipeEntities(World w, int ox, int oz) {
        for (int cx = (ox + MIN) >> 4; cx <= (ox + MAX_X) >> 4; cx++)
            for (int cz = (oz + MIN) >> 4; cz <= (oz + MAX_Z) >> 4; cz++)
                for (Entity e : w.getChunkAt(cx, cz).getEntities())
                    if (e.getScoreboardTags().contains(TAG)) e.remove();
    }
}
