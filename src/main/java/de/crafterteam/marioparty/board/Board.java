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
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Ein gebautes Spielbrett: Felder in Laufreihenfolge, Stern-Position, Schilder und Deko.
 * Wird bei jedem Spiel frisch an derselben Stelle gebaut (vorher wird der Bereich geleert).
 */
public final class Board {

    public static final String TAG = "marioparty";
    /** Bereich, der vor dem Bauen geleert wird (passt für alle Bretter) */
    private static final int MIN_X = -12, MAX_X = 58, MIN_Z = -12, MAX_Z = 42;

    private final MarioParty plugin;
    private final BoardMap map;
    private final Random random;
    private final List<Field> fields = new ArrayList<>();
    private final List<Entity> entities = new ArrayList<>();
    private int starIndex = -1;
    private ItemDisplay starItem;
    private TextDisplay starText;
    private float starYaw;

    public Board(MarioParty plugin, BoardMap map, long seed) {
        this.plugin = plugin;
        this.map = map;
        this.random = new Random(seed);
        layout();
    }

    public BoardMap map() {
        return map;
    }

    public int size() {
        return fields.size();
    }

    public Field field(int index) {
        int n = fields.size();
        return fields.get(((index % n) + n) % n);
    }

    public List<Field> fields() {
        return fields;
    }

    public int starIndex() {
        return starIndex;
    }

    private World world() {
        return plugin.world().world();
    }

    // ── Aufbau ───────────────────────────────────────────────────

    /** Reihenfolge der Felder aus dem Raster ablaufen und Feldarten verteilen. */
    private void layout() {
        int sx = -1, sy = -1;
        for (int y = 0; y < map.height(); y++)
            for (int x = 0; x < map.width(); x++)
                if (map.grid[y].charAt(x) == 'S') {
                    sx = x;
                    sy = y;
                }
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        List<int[]> path = new ArrayList<>();
        int px = Integer.MIN_VALUE, py = Integer.MIN_VALUE, cx = sx, cy = sy;
        path.add(new int[]{cx, cy});
        for (int guard = 0; guard < 500; guard++) {
            int nx = Integer.MIN_VALUE, ny = 0;
            for (int[] d : dirs) {
                int tx = cx + d[0], ty = cy + d[1];
                if (map.cell(tx, ty) && !(tx == px && ty == py)) {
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
            path.add(new int[]{cx, cy});
        }
        int n = path.size();
        int shop1 = n / 3, shop2 = 2 * n / 3;
        for (int i = 0; i < n; i++) {
            int bx = path.get(i)[0] * 4 + 1, bz = path.get(i)[1] * 4 + 1;
            FieldType t;
            if (i == 0) t = FieldType.START;
            else if (i == shop1 || i == shop2) t = FieldType.SHOP;
            else {
                int r = random.nextInt(100);
                t = r < 55 ? FieldType.BLUE : r < 75 ? FieldType.RED : r < 90 ? FieldType.EVENT : FieldType.DUEL;
            }
            Location c = new Location(null, bx + 0.5, PartyWorld.Y + 1, bz + 0.5);
            fields.add(new Field(i, bx, bz, t, c));
        }
    }

    /** Bereich leeren, Brett bauen, Schilder setzen. done läuft im Hauptthread, wenn alles steht. */
    public void build(Runnable done) {
        World w = world();
        Builder b = plugin.builder();
        int y = PartyWorld.Y;
        for (Field f : fields) f.center.setWorld(w);
        for (int cx = MIN_X >> 4; cx <= MAX_X >> 4; cx++)
            for (int cz = MIN_Z >> 4; cz <= MAX_Z >> 4; cz++) w.addPluginChunkTicket(cx, cz, plugin);
        wipeEntities(w);
        b.fill(w, MIN_X, y - 3, MIN_Z, MAX_X, y + 14, MAX_Z, Material.AIR);

        int x1 = -6, z1 = -6, x2 = (map.width() - 1) * 4 + 8, z2 = (map.height() - 1) * 4 + 8;
        Set<Long> path = new HashSet<>();
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                // abgerundete Ecken
                int ex = Math.min(x - x1, x2 - x), ez = Math.min(z - z1, z2 - z);
                if (ex + ez < 3) continue;
                b.set(w, x, y - 2, z, map.under);
                b.set(w, x, y - 1, z, map.under);
                b.set(w, x, y, z, map.ground);
            }
        // Wege zwischen den Feldern
        for (int i = 0; i < fields.size(); i++) {
            Field a = fields.get(i), c = field(i + 1);
            int mx = (a.x + c.x) / 2, mz = (a.z + c.z) / 2;
            boolean alongX = a.z == c.z;
            for (int o = -1; o <= 1; o++) {
                int x = alongX ? mx : mx + o, z = alongX ? mz + o : mz;
                b.set(w, x, y, z, map.path);
                mark(path, x, z);
            }
        }
        // Felder
        for (Field f : fields) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    b.set(w, f.x + dx, y, f.z + dz, dx == 0 && dz == 0 ? f.type.inner : f.type.outer);
                    mark(path, f.x + dx, f.z + dz);
                }
        }
        decorate(b, w, x1, z1, x2, z2, path);
        b.then(() -> {
            for (Field f : fields) label(f);
            done.run();
        });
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
                    bigDeco(b, w, x, y, z);
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) used.add(key(x + dx, z + dz));
                } else if (r < 160) {
                    b.set(w, x, y + 1, z, smallDeco());
                }
            }
    }

    private Material smallDeco() {
        return switch (map) {
            case PILZWALD -> switch (random.nextInt(6)) {
                case 0 -> Material.RED_MUSHROOM;
                case 1 -> Material.BROWN_MUSHROOM;
                case 2 -> Material.POPPY;
                case 3 -> Material.DANDELION;
                default -> Material.SHORT_GRASS;
            };
            case WUESTE -> random.nextBoolean() ? Material.DEAD_BUSH : Material.SHORT_DRY_GRASS;
            case EISGIPFEL -> random.nextInt(3) == 0 ? Material.SWEET_BERRY_BUSH : Material.SNOW;
        };
    }

    private void bigDeco(Builder b, World w, int x, int y, int z) {
        switch (map) {
            case PILZWALD -> {
                if (random.nextBoolean()) tree(b, w, x, y, z, Material.OAK_LOG, Material.OAK_LEAVES);
                else mushroom(b, w, x, y, z);
            }
            case WUESTE -> {
                if (random.nextInt(3) > 0) {
                    int h = 1 + random.nextInt(3);
                    b.fill(w, x, y + 1, z, x, y + h, z, Material.CACTUS);
                } else {
                    int h = 2 + random.nextInt(3);
                    b.fill(w, x, y + 1, z, x, y + h, z, Material.CUT_SANDSTONE);
                    b.set(w, x, y + h + 1, z, Material.CHISELED_SANDSTONE);
                }
            }
            case EISGIPFEL -> {
                if (random.nextBoolean()) tree(b, w, x, y, z, Material.SPRUCE_LOG, Material.SPRUCE_LEAVES);
                else {
                    int h = 3 + random.nextInt(4);
                    b.fill(w, x, y + 1, z, x, y + h, z, Material.PACKED_ICE);
                    b.set(w, x, y + h + 1, z, Material.BLUE_ICE);
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                        b.fill(w, x + d[0], y + 1, z + d[1], x + d[0], y + h / 2, z + d[1], Material.PACKED_ICE);
                }
            }
        }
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

    private <T extends Entity> T track(T e) {
        e.addScoreboardTag(TAG);
        entities.add(e);
        return e;
    }

    /** Flach liegende Beschriftung auf dem Feld (von oben lesbar). */
    private void label(Field f) {
        Location at = new Location(world(), f.x + 0.5, PartyWorld.Y + 1.02, f.z + 0.5, 0f, -90f);
        track(world().spawn(at, TextDisplay.class, t -> {
            t.text(Msg.mm("<b>" + f.type.label));
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setTransformation(new Transformation(new Vector3f(0, -0.28f, 0), new AxisAngle4f(), new Vector3f(2.2f), new AxisAngle4f()));
        }));
    }

    /** Stern auf ein neues zufälliges Feld setzen (nicht Start, nicht Shop, nicht auf avoid). */
    public void placeStar(Set<Integer> avoid) {
        List<Integer> options = new ArrayList<>();
        for (Field f : fields) {
            if (f.type == FieldType.START || f.type == FieldType.SHOP || f.index == starIndex || avoid.contains(f.index)) continue;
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
        if (t % 10 == 0) {
            Location base = field(starIndex).stand();
            world().spawnParticle(Particle.END_ROD, base.clone().add(0, 1.5, 0), 6, 0.3, 1.2, 0.3, 0.01);
        }
    }

    /** Schilder/Stern entfernen, Chunk-Tickets freigeben (Blöcke bleiben bis zum nächsten Aufbau). */
    public void clear() {
        for (Entity e : entities) if (e.isValid()) e.remove();
        entities.clear();
        World w = world();
        if (w == null) return;
        wipeEntities(w);
        w.removePluginChunkTickets(plugin);
    }

    /** Alle Party-Entities (Schilder, Würfel …) im Brett-Bereich entfernen – auch Reste nach einem Absturz. */
    public static void wipeEntities(World w) {
        for (int cx = MIN_X >> 4; cx <= MAX_X >> 4; cx++)
            for (int cz = MIN_Z >> 4; cz <= MAX_Z >> 4; cz++)
                for (Entity e : w.getChunkAt(cx, cz).getEntities())
                    if (e.getScoreboardTags().contains(TAG)) e.remove();
    }
}
