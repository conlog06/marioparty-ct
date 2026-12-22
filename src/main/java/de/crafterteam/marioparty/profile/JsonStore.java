package de.crafterteam.marioparty.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** plugins/MarioParty/players/&lt;uuid&gt;.json – Bestenlisten aus einem Index im Speicher. */
public final class JsonStore implements ProfileStore {

    private final File dir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Map<UUID, Profile> index = new ConcurrentHashMap<>();

    public JsonStore(File dataFolder) {
        this.dir = new File(dataFolder, "players");
        dir.mkdirs();
        File[] files = dir.listFiles((d, n) -> n.endsWith(".json"));
        if (files != null) for (File f : files) {
            try {
                UUID id = UUID.fromString(f.getName().substring(0, f.getName().length() - 5));
                Profile p = gson.fromJson(Files.readString(f.toPath(), StandardCharsets.UTF_8), Profile.class);
                if (p != null) index.put(id, p);
            } catch (Exception ignored) {
                // kaputte Datei überspringen
            }
        }
    }

    @Override
    public Profile load(UUID id) throws Exception {
        Profile cached = index.get(id);
        if (cached != null) return cached;
        File f = new File(dir, id + ".json");
        if (!f.isFile()) return new Profile();
        Profile p = gson.fromJson(Files.readString(f.toPath(), StandardCharsets.UTF_8), Profile.class);
        return p == null ? new Profile() : p;
    }

    @Override
    public synchronized void save(UUID id, Profile p) throws Exception {
        String json = gson.toJson(p);
        File tmp = new File(dir, id + ".json.tmp");
        Files.writeString(tmp.toPath(), json, StandardCharsets.UTF_8);
        Files.move(tmp.toPath(), new File(dir, id + ".json").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        index.put(id, p);
    }

    @Override
    public List<Map.Entry<String, Long>> top(String key, int limit) {
        List<Map.Entry<String, Long>> l = new ArrayList<>();
        String season = de.crafterteam.marioparty.profile.Seasons.current();
        for (Profile p : index.values()) {
            if ("season".equals(key) && !season.equals(p.seasonKey)) continue;
            l.add(Map.entry(p.name == null ? "?" : p.name, p.stat(key)));
        }
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(limit, l.size()));
    }

    @Override
    public List<Map.Entry<UUID, Long>> seasonTop(String season, int limit) {
        List<Map.Entry<UUID, Long>> l = new ArrayList<>();
        for (Map.Entry<UUID, Profile> e : index.entrySet())
            if (season.equals(e.getValue().seasonKey) && e.getValue().seasonPoints > 0) l.add(Map.entry(e.getKey(), (long) e.getValue().seasonPoints));
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(limit, l.size()));
    }

    @Override
    public String describe() {
        return "Dateien (plugins/MarioParty/players)";
    }
}
