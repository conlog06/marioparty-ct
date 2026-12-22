package de.crafterteam.marioparty.profile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Speicher für Profile: lokale JSON-Dateien oder MySQL. Alle Methoden blockierend (asynchron aufrufen). */
public interface ProfileStore {

    Profile load(UUID id) throws Exception;

    void save(UUID id, Profile p) throws Exception;

    /** Bestenliste: [Name, Wert] */
    List<Map.Entry<String, Long>> top(String key, int limit) throws Exception;

    /** Saison-Bestenliste: [UUID, Punkte] für eine bestimmte Saison */
    List<Map.Entry<UUID, Long>> seasonTop(String season, int limit) throws Exception;

    String describe();

    default void close() {
    }
}
