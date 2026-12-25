package de.crafterteam.marioparty.minigame;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.minigame.games.Archery;
import de.crafterteam.marioparty.minigame.games.BedWarsMini;
import de.crafterteam.marioparty.minigame.games.BossFight;
import de.crafterteam.marioparty.minigame.games.Lasertag;
import de.crafterteam.marioparty.minigame.games.MemoryBuild;
import de.crafterteam.marioparty.minigame.games.OneInTheQuiver;
import de.crafterteam.marioparty.minigame.games.Paintball;
import de.crafterteam.marioparty.minigame.games.ColorRush;
import de.crafterteam.marioparty.minigame.games.CookieClicker;
import de.crafterteam.marioparty.minigame.games.ElytraRace;
import de.crafterteam.marioparty.minigame.games.HideAndSeekMini;
import de.crafterteam.marioparty.minigame.games.HotPotato;
import de.crafterteam.marioparty.minigame.games.MissileRain;
import de.crafterteam.marioparty.minigame.games.MusicalChairs;
import de.crafterteam.marioparty.minigame.games.Parkour;
import de.crafterteam.marioparty.minigame.games.Reaction;
import de.crafterteam.marioparty.minigame.games.SpeedBuild;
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

/** Alle Minigames. duel = auch 1-gegen-1 auf dem Duellfeld, team = auch als 2-gegen-2 spielbar. */
public enum MinigameType {

    // ── Klassische Party-Games ───────────────────────────────────
    SPLEEF("spleef", "Spleef", "Grab den Boden weg!", Material.DIAMOND_SHOVEL, 2, true, true, Spleef::new,
            "Mit der Schaufel Schnee abbauen, Schneebälle werfen – wer runterfällt, ist raus.",
            "Linksklick: Schnee abbauen · Rechtsklick: Schneeball werfen"),
    TNTRUN("tntrun", "TNT-Run", "Bleib in Bewegung!", Material.TNT, 2, false, true, TntRun::new,
            "Der Boden verschwindet unter deinen Füßen. Drei Ebenen – wer ganz unten durchfällt, ist raus.",
            "Einfach laufen und springen – nie stehen bleiben!"),
    SUMO("sumo", "Sumo", "Schubs alle runter!", Material.STICK, 2, true, true, Sumo::new,
            "Mit dem Rückstoß-Stock alle anderen von der Plattform schubsen. Die Plattform schrumpft.",
            "Linksklick: schubsen"),
    HOTPOTATO("hotpotato", "Heiße Kartoffel", "Gib sie weiter!", Material.BAKED_POTATO, 2, true, false, HotPotato::new,
            "Wer die TNT-Kartoffel hat, gibt sie per Schlag oder Wurf weiter. Die Zündschnur wird immer kürzer, die Explosion schubst alle weg.",
            "Linksklick: weitergeben · Schneeball: Kartoffel werfen · Power-ups einsammeln"),
    PARKOUR("parkour", "Parkour-Rennen", "Wer ist zuerst oben?", Material.FEATHER, 1, false, false, Parkour::new,
            "Spring über den Parcours zum Goldblock. Schleim katapultiert dich nach oben, Glas bröckelt weg, Smaragde sind Checkpoints.",
            "Springen! Runterfallen = zurück zum Checkpoint"),
    COLORRUSH("colorrush", "Farbenrausch", "Stell dich auf die richtige Farbe!", Material.LIME_WOOL, 2, false, true, ColorRush::new,
            "Eine Farbe wird angesagt – alle anderen Felder verschwinden. Immer schneller, mit Farbtäuschung und Doppelfarben.",
            "Der NAME zählt, nicht die Schriftfarbe · Power-ups einsammeln"),
    ARCHERY("archery", "Bogenschießen", "Triff die Zielscheiben!", Material.BOW, 1, true, true, Archery::new,
            "Wandernde Zielscheiben (+1, Gold +3) und aufsteigende Ballons (+5, Gold +10). Ab 3 Treffern in Folge zählt alles doppelt.",
            "Bogen spannen und loslassen · unendlich Pfeile"),
    ELYTRA("elytra", "Elytra-Rennen", "Flieg durch die Ringe!", Material.ELYTRA, 1, false, false, ElytraRace::new,
            "Spring vom Turm und gleite durch die Ringe bis ins Ziel. Goldene Ringe geben Boost und eine Rakete.",
            "Im Fall Leertaste: gleiten · Rechtsklick Rakete: Boost"),
    CHAIRS("chairs", "Reise nach Jerusalem", "Schnapp dir einen Platz!", Material.OAK_STAIRS, 3, false, false, MusicalChairs::new,
            "Lauf im Kreis, solange die Musik spielt. Stoppt sie, stell dich auf ein Goldfeld – einer bleibt übrig. Vorsicht vor Fake-Stopps!",
            "Bei Stille: auf ein freies Goldfeld · Stock: andere wegschubsen"),
    REACTION("reaction", "Reaktionstest", "Wer ist am schnellsten?", Material.REDSTONE_LAMP, 1, true, true, Reaction::new,
            "Grün = sofort klicken, Blau = Falle (nicht klicken!), Farbe = passende Wolle halten und klicken. 10 Runden.",
            "Klicken · Wolle in der Hotbar wählen"),

    // ── Mini-Versionen der CrafterTeam-Modi ──────────────────────
    COOKIES("cookies", "Keksklicker", "Klick so schnell du kannst!", Material.COOKIE, 1, true, true, CookieClicker::new,
            "Wie Cookie Clicker: Kekse backen, Cursor, Omas und Fabriken kaufen. Goldkeks = 7× Keksrausch. Gewertet werden alle gebackenen Kekse.",
            "Keks: klicken · Upgrade auswählen und klicken zum Kaufen"),
    ZOMBIES("zombies", "Zombie-Ansturm", "Überlebe die Horde!", Material.ZOMBIE_HEAD, 1, false, true, ZombieRush::new,
            "Mini-Zombies: Wellen aus Zombies, Babyzombies und Skeletten. Ab 10 Punkten Eisen-, ab 25 Diamantschwert. Tod kostet Punkte.",
            "Linksklick: angreifen"),
    HIDEANDSEEK("hideandseek", "Versteckspiel", "Werde zum Block!", Material.BOOKSHELF, 2, false, false, HideAndSeekMini::new,
            "Mini-HideAndSeek: Hider werden zu Blöcken, spotten für Punkte und wechseln ihren Block. Der Sucher hat ein Sonar.",
            "Hider: Rakete = spotten, Pinsel = Block wechseln · Sucher: Schwert & Sonar"),
    MISSILES("missiles", "Raketenregen", "Weich den Raketen aus!", Material.FIREWORK_ROCKET, 2, true, true, MissileRain::new,
            "Mini-MissileWars: TNT-Raketen von der Seite und von oben (rote Warnung!), später auch Splitterraketen – wer runterfällt, ist raus.",
            "Ausweichen!"),
    BEDWARS("bedwars", "Mini-BedWars", "Zerstör die Betten!", Material.RED_BED, 2, true, false, BedWarsMini::new,
            "Inseln mit Spawnern, Händler, Bettschutz, Diamanten in der Mitte. Ohne Bett gibt es kein Comeback.",
            "Rechtsklick Händler · Wolle bauen · Betten abbauen"),
    SPEEDBUILD("speedbuild", "Schnell-Bau", "Bau es nach!", Material.BRICKS, 1, true, false, SpeedBuild::new,
            "Mini-WorldEvolution: 4 Runden, immer größer – zum Schluss mit zwei Ebenen. Wer nicht fertig wird, punktet mit Genauigkeit.",
            "Blöcke aus der Hotbar setzen · Linksklick: abbauen"),

    PAINTBALL("paintball", "Paintball", "Färb die Arena ein!", Material.LIME_DYE, 2, true, true, Paintball::new,
            "Farbkugeln färben Boden und Wände in deiner Farbe. Treffer auf Gegner geben Bonus. Am Ende zählt die eingefärbte Fläche.",
            "Rechtsklick: schießen"),
    LASERTAG("lasertag", "Lasertag", "Triff sie alle!", Material.IRON_HORSE_ARMOR, 2, true, false, Lasertag::new,
            "Treffe so viele Spieler wie möglich mit deinem Laserblaster. Ab 3 Treffern in Folge zählt jeder doppelt.",
            "Rechtsklick: Laser"),
    QUIVER("quiver", "Einer im Köcher", "Ein Pfeil, ein Treffer!", Material.BOW, 2, true, false, OneInTheQuiver::new,
            "Ein Pfeiltreffer ist tödlich, jeder Kill gibt einen neuen Pfeil. Nahkampf mit dem Schwert. Die meisten Kills gewinnen.",
            "Bogen & Schwert · Respawn nach 2 Sekunden"),
    MEMORY("memory", "Blitzmerker", "Merk es dir!", Material.ENDER_EYE, 1, true, false, MemoryBuild::new,
            "Merk dir das Bauwerk und bau es nach, sobald es verschwindet. Mit dem roten Knopf stoppst du die Zeit.",
            "Blöcke setzen · Roter Farbstoff: fertig"),

    // ── Finale ───────────────────────────────────────────────────
    BOSS("boss", "Boss-Finale", "Alle gegen den Riesen-Ravager!", Material.RAVAGER_SPAWN_EGG, 1, false, false, BossFight::new,
            "Das große Finale: Gemeinsam gegen den Boss. Wer am meisten Schaden macht, gewinnt – der letzte Treffer gibt Bonus.",
            "Schwert & Bogen · Schockwelle ausweichen!");

    /** Minigames, die auch als 1-gegen-3 laufen (der Einzelne ist allein im Team) */
    public boolean oneVsThree() {
        return this == HIDEANDSEEK || team && this != BOSS;
    }

    public final String id, display, tagline, description, controls;
    public final Material icon;
    public final int minPlayers;
    public final boolean duel, team;
    private final Function<MinigameRunner, Minigame> factory;

    MinigameType(String id, String display, String tagline, Material icon, int minPlayers, boolean duel, boolean team,
                 Function<MinigameRunner, Minigame> factory, String description, String controls) {
        this.id = id;
        this.display = display;
        this.tagline = tagline;
        this.icon = icon;
        this.minPlayers = minPlayers;
        this.duel = duel;
        this.team = team;
        this.factory = factory;
        this.description = description;
        this.controls = controls;
    }

    Minigame create(MinigameRunner run) {
        return factory.apply(run);
    }

    public static MinigameType byId(String id) {
        for (MinigameType t : values()) if (t.id.equalsIgnoreCase(id) || t.name().equalsIgnoreCase(id)) return t;
        return null;
    }

    /** Mit Wahrscheinlichkeit chance aus den gewählten Minigames, sonst wie pick() */
    public static MinigameType pickPreferred(MarioParty plugin, int players, boolean team, List<MinigameType> recent, Random random,
                                             List<MinigameType> pool, double chance) {
        if (!pool.isEmpty() && random.nextDouble() < chance) {
            List<MinigameType> ok = new ArrayList<>();
            for (MinigameType t : pool) if (players >= t.minPlayers && (!team || t.team)) ok.add(t);
            List<MinigameType> fresh = new ArrayList<>(ok);
            fresh.removeAll(recent);
            List<MinigameType> from = fresh.isEmpty() ? ok : fresh;
            if (!from.isEmpty()) return from.get(random.nextInt(from.size()));
        }
        return pick(plugin, players, false, team, recent, random);
    }

    /** Für 1-gegen-3 */
    public static MinigameType pickOneVsThree(MarioParty plugin, List<MinigameType> recent, Random random) {
        List<String> disabled = new ArrayList<>();
        for (String s : plugin.getConfig().getStringList("disabled-minigames")) disabled.add(s.toLowerCase(Locale.ROOT));
        List<MinigameType> options = new ArrayList<>();
        for (MinigameType t : values()) if (t.oneVsThree() && !disabled.contains(t.id)) options.add(t);
        if (options.isEmpty()) return null;
        List<MinigameType> fresh = new ArrayList<>(options);
        fresh.removeAll(recent);
        List<MinigameType> from = fresh.isEmpty() ? options : fresh;
        return from.get(random.nextInt(from.size()));
    }

    /** Zufälliges passendes Minigame, kürzlich gespielte möglichst vermeiden */
    public static MinigameType pick(MarioParty plugin, int players, boolean duel, boolean team, List<MinigameType> recent, Random random) {
        List<String> disabled = new ArrayList<>();
        for (String s : plugin.getConfig().getStringList("disabled-minigames")) disabled.add(s.toLowerCase(Locale.ROOT));
        List<MinigameType> options = new ArrayList<>();
        for (MinigameType t : values()) {
            if (t == BOSS || disabled.contains(t.id) || players < t.minPlayers || duel && !t.duel || team && !t.team) continue;
            options.add(t);
        }
        if (options.isEmpty()) return null;
        List<MinigameType> fresh = new ArrayList<>(options);
        fresh.removeAll(recent);
        List<MinigameType> from = fresh.isEmpty() ? options : fresh;
        return plugin.ratings() != null ? plugin.ratings().pick(from, random) : from.get(random.nextInt(from.size()));
    }
}
