package de.crafterteam.marioparty.board;

import org.bukkit.Material;

/** Feldarten auf dem Spielbrett. */
public enum FieldType {
    START("<white>Start", "Start", Material.WHITE_CONCRETE, Material.QUARTZ_BLOCK),
    BLUE("<#60A5FA>+3", "Blaues Feld", Material.BLUE_CONCRETE, Material.LIGHT_BLUE_CONCRETE),
    RED("<#F87171>-3", "Rotes Feld", Material.RED_CONCRETE, Material.RED_TERRACOTTA),
    EVENT("<#4ADE80>?", "Ereignisfeld", Material.LIME_CONCRETE, Material.GREEN_CONCRETE),
    SHOP("<#FBBF24>Shop", "Shop", Material.ORANGE_CONCRETE, Material.YELLOW_CONCRETE),
    DUEL("<#E879F9>⚔", "Duellfeld", Material.BLACK_CONCRETE, Material.MAGENTA_CONCRETE),
    GHOST("<#C4B5FD>Geist", "Geisterfeld", Material.PURPLE_CONCRETE, Material.WHITE_STAINED_GLASS),
    DRAGON("<#DC2626>Drache", "Drachenfeld", Material.NETHER_BRICKS, Material.CRIMSON_NYLIUM),
    LUCKY("<#F9A8D4>Glück", "Glücksfeld", Material.PINK_CONCRETE, Material.PINK_GLAZED_TERRACOTTA),
    UNLUCKY("<#A78BFA>Pech", "Pechfeld", Material.GRAY_CONCRETE, Material.BLACKSTONE),
    CHANCE("<#FDE047>Chance", "Chance Time", Material.GOLD_BLOCK, Material.YELLOW_GLAZED_TERRACOTTA);

    public final String label, display;
    public final Material outer, inner;

    FieldType(String label, String display, Material outer, Material inner) {
        this.label = label;
        this.display = display;
        this.outer = outer;
        this.inner = inner;
    }
}
