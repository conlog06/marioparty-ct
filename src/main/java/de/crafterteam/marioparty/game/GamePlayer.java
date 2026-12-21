package de.crafterteam.marioparty.game;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Spielstand eines Spielers auf dem Brett. */
public final class GamePlayer {

    public static final int MAX_ITEMS = 3;

    public final UUID id;
    public final String name;
    public PlayerColor color;

    public int field, coins, stars;
    public final List<PartyItem> items = new ArrayList<>();

    /** Für Bonussterne & Statistik */
    public int minigameCoins, steps, events, minigameWins;

    // Zug-Modifikatoren (werden pro Zug zurückgesetzt)
    public int diceCount = 1, bonusSteps, fixedRoll;
    public boolean itemUsed;

    public GamePlayer(Player p) {
        this.id = p.getUniqueId();
        this.name = p.getName();
    }

    public Player player() {
        return Bukkit.getPlayer(id);
    }

    public void resetTurn() {
        diceCount = 1;
        bonusSteps = 0;
        fixedRoll = 0;
        itemUsed = false;
    }

    /** Farbiger Name für Chat & Menüs */
    public String tagName() {
        return (color == null ? "<txt>" : color.tag()) + name;
    }
}
