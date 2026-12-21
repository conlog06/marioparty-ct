package de.crafterteam.marioparty.game;

import org.bukkit.Color;
import org.bukkit.Material;

/** Spielfiguren: jede Farbe nur einmal pro Spiel. */
public enum PlayerColor {
    ROT("Rot", "#EF4444", Material.RED_WOOL),
    BLAU("Blau", "#3B82F6", Material.BLUE_WOOL),
    GRUEN("Grün", "#22C55E", Material.LIME_WOOL),
    GELB("Gelb", "#FACC15", Material.YELLOW_WOOL),
    LILA("Lila", "#A855F7", Material.PURPLE_WOOL),
    ORANGE("Orange", "#F97316", Material.ORANGE_WOOL),
    PINK("Pink", "#EC4899", Material.PINK_WOOL),
    TUERKIS("Türkis", "#06B6D4", Material.CYAN_WOOL);

    public final String display, hex;
    public final Material wool;

    PlayerColor(String display, String hex, Material wool) {
        this.display = display;
        this.hex = hex;
        this.wool = wool;
    }

    public Color color() {
        return Color.fromRGB(Integer.parseInt(hex.substring(1), 16));
    }

    public net.kyori.adventure.text.format.TextColor textColor() {
        return net.kyori.adventure.text.format.TextColor.fromHexString(hex);
    }

    /** MiniMessage-Farbtag, z. B. &lt;#EF4444&gt; */
    public String tag() {
        return "<" + hex + ">";
    }
}
