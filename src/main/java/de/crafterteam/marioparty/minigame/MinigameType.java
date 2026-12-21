package de.crafterteam.marioparty.minigame;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.minigame.games.ColorRush;
import de.crafterteam.marioparty.minigame.games.CookieClicker;
import de.crafterteam.marioparty.minigame.games.HideAndSeekMini;
import de.crafterteam.marioparty.minigame.games.HotPotato;
import de.crafterteam.marioparty.minigame.games.MissileRain;
import de.crafterteam.marioparty.minigame.games.Parkour;
import de.crafterteam.marioparty.minigame.games.Spleef;
import de.crafterteam.marioparty.minigame.games.Sumo;
import de.crafterteam.marioparty.minigame.games.TntRun;
import de.crafterteam.marioparty.minigame.games.ZombieRush;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Function;

/** Alle Minigames. duel = auch als 1-gegen-1 auf dem Duellfeld spielbar. */
public enum MinigameType {

    // ── Klassische Party-Games ───────────────────────────────────
    SPLEEF("spleef", "Spleef", "Grab den Boden weg!", Material.DIAMOND_SHOVEL, 2, true, Spleef::new,
            "Mit der Schaufel Schnee abbauen, Schneebälle werfen – wer runterfällt, ist raus."),
    TNTRUN("tntrun", "TNT-Run", "Bleib in Bewegung!", Material.TNT, 2, false, TntRun::new,
            "Der Boden verschwindet unter deinen Füßen. Drei Ebenen – wer ganz unten durchfällt, ist raus."),
    SUMO("sumo", "Sumo", "Schubs alle runter!", Material.STICK, 2, true, Sumo::new,
            "Mit dem Rückstoß-Stock alle anderen von der Plattform schubsen."),
    HOTPOTATO("hotpotato", "Heiße Kartoffel", "Gib sie weiter!", Material.BAKED_POTATO, 2, true, HotPotato::new,
            "Wer die TNT-Kartoffel hat, gibt sie per Schlag weiter. Explodiert sie bei dir, bist du raus."),
    PARKOUR("parkour", "Parkour-Rennen", "Wer ist zuerst oben?", Material.FEATHER, 1, false, Parkour::new,
            "Spring über den Parcours zum Goldblock. Smaragde sind Checkpoints."),
    COLORRUSH("colorrush", "Farbenrausch", "Stell dich auf die richtige Farbe!", Material.LIME_WOOL, 2, false, ColorRush::new,
            "Eine Farbe wird angesagt – alle anderen Felder verschwinden. Immer schneller!"),

    // ── Mini-Versionen der CrafterTeam-Modi ──────────────────────
    COOKIES("cookies", "Keksklicker", "Klick so schnell du kannst!", Material.COOKIE, 1, true, CookieClicker::new,
            "Mini-Cookies: 15 Sekunden lang so oft klicken wie möglich. Goldkekse geben Bonus!"),
    ZOMBIES("zombies", "Zombie-Ansturm", "Überlebe die Horde!", Material.ZOMBIE_HEAD, 1, false, ZombieRush::new,
            "Mini-Zombies: Besiege so viele Zombies wie möglich. Stirbst du, verlierst du Punkte."),
    HIDEANDSEEK("hideandseek", "Versteckspiel", "Werde zum Block!", Material.BOOKSHELF, 2, false, HideAndSeekMini::new,
            "Mini-HideAndSeek: Hider werden zu Blöcken, der Sucher hat 60 Sekunden."),
    MISSILES("missiles", "Raketenregen", "Weich den Raketen aus!", Material.FIREWORK_ROCKET, 2, true, MissileRain::new,
            "Mini-MissileWars: TNT-Raketen schlagen in die Plattform ein – wer runterfällt, ist raus.");

    public final String id, display, tagline, description;
    public final Material icon;
    public final int minPlayers;
    public final boolean duel;
    private final Function<MinigameRunner, Minigame> factory;

    MinigameType(String id, String display, String tagline, Material icon, int minPlayers, boolean duel,
                 Function<MinigameRunner, Minigame> factory, String description) {
        this.id = id;
        this.display = display;
        this.tagline = tagline;
        this.icon = icon;
        this.minPlayers = minPlayers;
        this.duel = duel;
        this.factory = factory;
        this.description = description;
    }

    Minigame create(MinigameRunner run) {
        return factory.apply(run);
    }

    public static MinigameType byId(String id) {
        for (MinigameType t : values()) if (t.id.equalsIgnoreCase(id) || t.name().equalsIgnoreCase(id)) return t;
        return null;
    }

    /** Zufälliges passendes Minigame, kürzlich gespielte möglichst vermeiden */
    public static MinigameType pick(MarioParty plugin, int players, boolean duel, List<MinigameType> recent, Random random) {
        List<String> disabled = new ArrayList<>();
        for (String s : plugin.getConfig().getStringList("disabled-minigames")) disabled.add(s.toLowerCase(Locale.ROOT));
        List<MinigameType> options = new ArrayList<>();
        for (MinigameType t : values()) {
            if (disabled.contains(t.id) || players < t.minPlayers || duel && !t.duel) continue;
            options.add(t);
        }
        if (options.isEmpty()) return null;
        List<MinigameType> fresh = new ArrayList<>(options);
        fresh.removeAll(recent);
        List<MinigameType> from = fresh.isEmpty() ? options : fresh;
        return from.get(random.nextInt(from.size()));
    }
}
