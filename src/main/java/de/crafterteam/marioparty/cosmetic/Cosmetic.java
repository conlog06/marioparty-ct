package de.crafterteam.marioparty.cosmetic;

import org.bukkit.Material;

/**
 * Kosmetik – nur Optik, nie ein Vorteil. Bezahlt mit dem Lobby-Guthaben (oder lokal).
 * Hüte: Basis-Item ist ein Vanilla-Item (für Spieler ohne Pack), das Pack ersetzt es per custom_model_data durch ein 3D-Modell.
 */
public enum Cosmetic {
    // Hüte
    PARTY_HAT(Type.HAT, "Partyhut", 300, Material.RED_CANDLE, "Bunter Kegel mit Bommel"),
    CROWN(Type.HAT, "Krone", 1500, Material.GOLD_NUGGET, "Für die Sternenkönige"),
    TOP_HAT(Type.HAT, "Zylinder", 800, Material.BLACK_DYE, "Sehr elegant"),
    PROPELLER(Type.HAT, "Propellermütze", 600, Material.TRIPWIRE_HOOK, "Dreht sich (fast)"),
    CHEF(Type.HAT, "Kochmütze", 500, Material.WHITE_CANDLE, "Für Keksklicker-Profis"),
    MUSHROOM_CAP(Type.HAT, "Pilzkappe", 700, Material.RED_MUSHROOM, "Rot mit weißen Punkten"),
    // Laufspuren
    TRAIL_HEARTS(Type.TRAIL, "Herzspur", 250, Material.PINK_DYE, "Herzen bei jedem Schritt"),
    TRAIL_NOTES(Type.TRAIL, "Notenspur", 250, Material.NOTE_BLOCK, "Musik liegt in der Luft"),
    TRAIL_FLAMES(Type.TRAIL, "Flammenspur", 400, Material.BLAZE_POWDER, "Heiße Sohlen"),
    TRAIL_SPARKS(Type.TRAIL, "Funkenspur", 400, Material.GLOWSTONE_DUST, "Elektrisierend"),
    TRAIL_RAINBOW(Type.TRAIL, "Regenbogenspur", 900, Material.PRISMARINE_CRYSTALS, "Alle Farben"),
    TRAIL_CLOUDS(Type.TRAIL, "Wolkenspur", 300, Material.WHITE_WOOL, "Wie auf Wolken"),
    // Würfel
    DICE_GOLD(Type.DICE, "Goldwürfel", 600, Material.GOLD_BLOCK, "Glänzender Würfelblock"),
    DICE_FIRE(Type.DICE, "Feuerwürfel", 600, Material.MAGMA_BLOCK, "Mit Flammen"),
    DICE_ICE(Type.DICE, "Eiswürfel", 600, Material.PACKED_ICE, "Kühl bleiben"),
    DICE_RAINBOW(Type.DICE, "Regenbogenwürfel", 1200, Material.WHITE_STAINED_GLASS, "Bunte Zahlen"),
    // Siegestänze (Stern & Sieg)
    DANCE_TOTEM(Type.DANCE, "Totem-Wirbel", 500, Material.TOTEM_OF_UNDYING, "Goldener Wirbel"),
    DANCE_CONFETTI(Type.DANCE, "Konfetti", 400, Material.PAPER, "Buntes Konfetti & Noten"),
    DANCE_LIGHTNING(Type.DANCE, "Donnerschlag", 900, Material.LIGHTNING_ROD, "Blitz ohne Schaden"),
    DANCE_HEARTS(Type.DANCE, "Herzregen", 400, Material.RED_DYE, "Ganz viel Liebe");

    public enum Type {
        HAT("Hüte"), TRAIL("Laufspuren"), DICE("Würfel"), DANCE("Siegestänze");

        public final String display;

        Type(String display) {
            this.display = display;
        }
    }

    public final Type type;
    public final String display, description;
    public final int price;
    public final Material material;

    Cosmetic(Type type, String display, int price, Material material, String description) {
        this.type = type;
        this.display = display;
        this.price = price;
        this.material = material;
        this.description = description;
    }

    /** custom_model_data-String bzw. Modellname im Pack */
    public String model() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Cosmetic byId(String id) {
        for (Cosmetic c : values()) if (c.name().equalsIgnoreCase(id) || c.model().equalsIgnoreCase(id)) return c;
        return null;
    }
}
