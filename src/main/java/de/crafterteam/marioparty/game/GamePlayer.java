package de.crafterteam.marioparty.game;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Spielstand eines Spielers (oder Bots) auf dem Brett. */
public final class GamePlayer {

    public static final int MAX_ITEMS = 3;

    public final UUID id;
    public final String name;
    /** Bot (oder echter Spieler, der gerade offline ist – dann spielt ein Bot für ihn) */
    public boolean bot;
    /** Offline – wartet auf Reconnect */
    public boolean away;
    public PlayerColor color;
    /** Figur eines Bots (Rüstungsständer) */
    ArmorStand body;

    public int field, coins, stars;
    /** Zuletzt besuchtes Feld (freies Laufen: dahin darf man nicht zurück) */
    public int prevField = -1;
    public final List<PartyItem> items = new ArrayList<>();

    /** Für Bonussterne, Erfolge & Quests */
    public int minigameCoins, steps, events, minigameWins, duelsWon, starsBought, shortcuts, dragons, maxCoins;
    /** Für Siegerehrung & Boni */
    public int reds, hiddenBlocks, coinsLost, betsWon;
    /** Wettrennen: Zusatzwürfel für den nächsten Wurf, Zielplatz (0 = noch unterwegs) */
    public final List<BonusDie> bonusDice = new ArrayList<>();
    public int finishPlace, minigamePodiums;
    /** Partner-Modus: Teampartner (oder null) */
    public UUID partner;
    /** Anti-AFK: verpasste Würfe in Folge, AFK = ein Bot spielt, bis man sich bewegt */
    public int afkTurns;
    public boolean afk;
    public int emoteCooldown;
    /** Glücksfeld-Boni */
    public int nextDice;
    public boolean starDiscount;
    /** Wette im laufenden Minigame (Ziel, Einsatz) */
    public UUID betOn;
    public int betAmount;

    // Zug-Modifikatoren (werden pro Zug zurückgesetzt)
    public int diceCount = 1, bonusSteps, fixedRoll;
    public boolean itemUsed;

    public GamePlayer(Player p) {
        this.id = p.getUniqueId();
        this.name = p.getName();
        this.bot = false;
    }

    /** Bot */
    public GamePlayer(String botName) {
        this.id = UUID.randomUUID();
        this.name = botName;
        this.bot = true;
    }

    /** Online-Spieler (null bei Bots oder wenn offline) */
    public Player player() {
        return bot ? null : Bukkit.getPlayer(id);
    }

    /** Spielt noch mit (online bzw. Bot) */
    public boolean present() {
        return bot || player() != null;
    }

    public Entity entity() {
        return bot ? (body != null && body.isValid() ? body : null) : player();
    }

    public Location location() {
        Entity e = entity();
        return e == null ? null : e.getLocation();
    }

    public void teleport(Location l) {
        Entity e = entity();
        if (e != null) e.teleport(l);
    }

    public void resetTurn() {
        diceCount = Math.max(1, nextDice);
        nextDice = 0;
        bonusSteps = 0;
        fixedRoll = 0;
        itemUsed = false;
    }

    /** Farbiger Name für Chat & Menüs */
    public String tagName() {
        return (color == null ? "<txt>" : color.tag()) + name + (bot ? " <dim>[Bot]</dim>" : "");
    }
}
