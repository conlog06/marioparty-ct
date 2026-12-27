package de.crafterteam.marioparty.profile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Dauerhafte Spielerdaten (als JSON gespeichert – Datei oder MySQL). */
public final class Profile {

    public String name = "";
    /** Laden fehlgeschlagen: nur Standardwerte – darf nie gespeichert werden (sonst wäre das echte Profil weg) */
    public transient volatile boolean incomplete;
    /** Spieler ist weg, Profil wird nach dem Speichern aus dem Speicher entfernt */
    public transient volatile boolean leaving;
    public long xp, wallet;
    public int wins, games, stars, minigameWins, duelsWon, starsBought, events, steps, shortcuts, dragons, maxCoins;
    public Set<String> achievements = new HashSet<>();
    public Set<String> cosmetics = new HashSet<>();
    /** Kosmetik-Typ → gewählte ID */
    public Map<String, String> selected = new HashMap<>();
    public String favoriteColor;
    public boolean cameraFollow = true;
    public boolean music = true;
    /** Saison (Monat, z. B. 2026-12) und Punkte darin */
    public String seasonKey = "";
    public int seasonPoints;
    public long questDay;
    public List<QuestState> quests = new ArrayList<>();

    public static final class QuestState {
        public String id;
        public int progress;
        public boolean done;

        public QuestState() {
        }

        public QuestState(String id) {
            this.id = id;
        }
    }

    /** Wert für Bestenlisten */
    public long stat(String key) {
        return switch (key) {
            case "wins" -> wins;
            case "games" -> games;
            case "stars" -> stars;
            case "minigame-wins" -> minigameWins;
            case "xp" -> xp;
            case "duels" -> duelsWon;
            case "season" -> seasonPoints;
            default -> 0;
        };
    }
}
