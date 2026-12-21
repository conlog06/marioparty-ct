package de.crafterteam.marioparty.board;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.world.PartyWorld;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.World;
import org.bukkit.WorldCreator;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Alle wählbaren Bretter: die eingebauten und eigene Maps aus plugins/MarioParty/boards/. */
public final class BoardRegistry {

    private final MarioParty plugin;
    private final File dir;
    private final Map<String, CustomBoard> custom = new LinkedHashMap<>();
    /** Brett-ID → Spiel-ID, das es gerade benutzt (eigene Maps gibt es nur einmal) */
    private final Map<String, Integer> inUse = new HashMap<>();

    public BoardRegistry(MarioParty plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "boards");
    }

    public void load() {
        custom.clear();
        dir.mkdirs();
        File[] files = dir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null) return;
        for (File f : files) {
            try {
                CustomBoard b = CustomBoard.load(f);
                custom.put(b.id, b);
                String problem = b.problem();
                if (problem != null) plugin.getLogger().warning("Brett " + b.id + " noch nicht spielbar: " + problem);
            } catch (Exception e) {
                plugin.getLogger().warning("Brett " + f.getName() + " nicht lesbar: " + e.getMessage());
            }
        }
        if (!custom.isEmpty()) plugin.getLogger().info(custom.size() + " eigene Bretter geladen.");
    }

    public CustomBoard custom(String id) {
        return custom.get(id.toLowerCase(Locale.ROOT));
    }

    public Map<String, CustomBoard> customs() {
        return custom;
    }

    public void save(CustomBoard b) throws IOException {
        dir.mkdirs();
        b.save(new File(dir, b.id + ".yml"));
        custom.put(b.id, b);
    }

    public boolean delete(String id) {
        CustomBoard b = custom.remove(id.toLowerCase(Locale.ROOT));
        return b != null && new File(dir, b.id + ".yml").delete();
    }

    /** Für die Abstimmung: eingebaute + spielbare eigene Bretter, die gerade frei sind */
    public List<BoardDef> choices(int gameId) {
        List<BoardDef> l = new ArrayList<>();
        if (plugin.getConfig().getBoolean("builtin-boards", true)) l.addAll(List.of(BoardMap.values()));
        for (CustomBoard b : custom.values()) {
            Integer user = inUse.get(b.id);
            if (b.problem() == null && (user == null || user == gameId) && Bukkit.getWorldContainer().toPath().resolve(b.world).toFile().isDirectory())
                l.add(b);
        }
        if (l.isEmpty()) l.addAll(List.of(BoardMap.values()));
        return l;
    }

    public BoardDef byId(String id) {
        for (BoardMap m : BoardMap.values()) if (m.id().equalsIgnoreCase(id)) return m;
        return custom(id);
    }

    public void lock(BoardDef def, int game) {
        if (def.custom()) inUse.put(def.id(), game);
    }

    public void unlock(int game) {
        inUse.values().removeIf(v -> v == game);
    }

    /** Welt einer eigenen Map laden (Ordner im Server-Verzeichnis) */
    public World world(CustomBoard b) {
        World w = Bukkit.getWorld(b.world);
        if (w == null) w = new WorldCreator(b.world).createWorld();
        if (w != null) {
            w.setDifficulty(Difficulty.NORMAL);
            w.setTime(6000);
            w.setStorm(false);
        }
        return w;
    }

    /** Welten, in denen das Plugin schützt (Party-Welt + Welten eigener Bretter) */
    public boolean partyWorld(World w) {
        if (w == null) return false;
        if (PartyWorld.NAME.equals(w.getName())) return true;
        for (CustomBoard b : custom.values()) if (b.world.equals(w.getName())) return true;
        return false;
    }
}
