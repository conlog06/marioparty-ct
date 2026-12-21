package de.crafterteam.marioparty.game;

import org.bukkit.Material;

/** Items aus dem Shop (max. 3 pro Spieler, eins pro Zug vor dem Würfeln). */
public enum PartyItem {
    DOUBLE_DICE("Doppelwürfel", 8, Material.QUARTZ_BLOCK, "item_dice2", "Du würfelst mit zwei Würfeln."),
    TRIPLE_DICE("Dreifachwürfel", 15, Material.CHISELED_QUARTZ_BLOCK, "item_dice3", "Du würfelst mit drei Würfeln."),
    MUSHROOM("Turbopilz", 6, Material.RED_MUSHROOM, "item_mushroom", "+3 Felder zu deinem Wurf."),
    GOLDEN_DICE("Goldener Würfel", 18, Material.GOLD_BLOCK, "item_golden_dice", "Du bestimmst deine Augenzahl selbst."),
    THIEF_GLOVE("Diebeshandschuh", 12, Material.LEATHER, "item_glove", "Stiehl einem Mitspieler bis zu 10 Münzen."),
    WARP_PIPE("Warp-Röhre", 20, Material.LIME_SHULKER_BOX, "item_pipe", "Bringt dich direkt vor den Stern.");

    public final String display, model, description;
    public final int price;
    public final Material material;

    PartyItem(String display, int price, Material material, String model, String description) {
        this.display = display;
        this.price = price;
        this.material = material;
        this.model = model;
        this.description = description;
    }

    public static int cheapest() {
        int min = Integer.MAX_VALUE;
        for (PartyItem i : values()) min = Math.min(min, i.price);
        return min;
    }
}
