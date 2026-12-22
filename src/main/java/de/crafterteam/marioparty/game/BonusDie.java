package de.crafterteam.marioparty.game;

import org.bukkit.Material;

/** Zusatzwürfel im Wettrennen: Belohnung für Platz 1–3 im Minigame (und andere Glücksfälle). */
public enum BonusDie {
    GOLD("<#FDE047>Goldwürfel", 4, 6, Material.GOLD_BLOCK, "die_gold"),
    SILVER("<#E5E7EB>Silberwürfel", 2, 5, Material.IRON_BLOCK, "die_silver"),
    BRONZE("<#F59E0B>Bronzewürfel", 1, 3, Material.COPPER_BLOCK, "die_bronze");

    public final String display, model;
    public final int min, max;
    public final Material material;

    BonusDie(String display, int min, int max, Material material, String model) {
        this.display = display;
        this.min = min;
        this.max = max;
        this.material = material;
        this.model = model;
    }

    public String label() {
        return display + " <dim>(" + min + "–" + max + ")";
    }

    /** Für Platzierung 0/1/2 */
    public static BonusDie forPlace(int place) {
        return switch (place) {
            case 0 -> GOLD;
            case 1 -> SILVER;
            case 2 -> BRONZE;
            default -> null;
        };
    }
}
