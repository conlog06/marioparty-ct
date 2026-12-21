package de.crafterteam.marioparty.board;

import org.bukkit.Material;

/**
 * Spielbretter als Raster: '#' = Feld der Hauptrunde, 'S' = Startfeld, 'o' = Abkürzung, '.' = leer.
 * Jedes Rundenfeld hat genau zwei Rundennachbarn. Eine Abkürzung ist eine Kette aus 'o', deren Enden je ein Rundenfeld berühren:
 * am früheren Ende entsteht eine Abzweigung, am späteren mündet sie wieder ein.
 * Ein Rasterfeld = 4 Blöcke (3×3 Feld + 1 Block Weg).
 */
public enum BoardMap implements BoardDef {

    PILZWALD("Pilzwald", "<#4ADE80>", Material.RED_MUSHROOM, Material.GRASS_BLOCK, Material.DIRT, Material.DIRT_PATH, new String[]{
            "S##########",
            "#....o....#",
            "#..#####..#",
            "#..#...#..#",
            "####...####"}),
    WUESTE("Wüstentempel", "<#FBBF24>", Material.CACTUS, Material.SAND, Material.SANDSTONE, Material.SMOOTH_SANDSTONE, new String[]{
            "..S######..",
            "..#..o..#..",
            "###..o..###",
            "#....o....#",
            "###########"}),
    EISGIPFEL("Eisgipfel", "<#7DD3FC>", Material.SNOWBALL, Material.SNOW_BLOCK, Material.PACKED_ICE, Material.POLISHED_DIORITE, new String[]{
            "S####......",
            "#.o.#......",
            "#.o.#####..",
            "#.o.....#..",
            "#.o.#####..",
            "#.o.#......",
            "#####......"}),
    VULKAN("Vulkaninsel", "<#F97316>", Material.MAGMA_BLOCK, Material.BLACKSTONE, Material.BASALT, Material.POLISHED_BLACKSTONE_BRICKS, new String[]{
            "S##########",
            "#....o....#",
            "#....o....#",
            "#....o....#",
            "###########"}),
    GEISTERSCHLOSS("Geisterschloss", "<#C4B5FD>", Material.SOUL_LANTERN, Material.PODZOL, Material.DEEPSLATE, Material.DEEPSLATE_TILES, new String[]{
            ".S########.",
            ".#...o...#.",
            "##...o...##",
            "#....o....#",
            "#....o....#",
            "###########"}),
    STADT("CrafterTeam-Stadt", "<#22D3EE>", Material.DRAGON_HEAD, Material.GRASS_BLOCK, Material.STONE, Material.SMOOTH_STONE, new String[]{
            "S#########",
            "#...o....#",
            "#...o....#",
            "#...o....#",
            "#...o....#",
            "##########"});

    public final String display, color;
    public final Material icon, ground, under, path;
    public final String[] grid;

    BoardMap(String display, String color, Material icon, Material ground, Material under, Material path, String[] grid) {
        this.display = display;
        this.color = color;
        this.icon = icon;
        this.ground = ground;
        this.under = under;
        this.path = path;
        this.grid = grid;
    }

    @Override
    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public String display() {
        return display;
    }

    @Override
    public String color() {
        return color;
    }

    @Override
    public Material icon() {
        return icon;
    }

    @Override
    public boolean custom() {
        return false;
    }

    public int width() {
        return grid[0].length();
    }

    public int height() {
        return grid.length;
    }

    public char at(int x, int y) {
        return y >= 0 && y < grid.length && x >= 0 && x < grid[y].length() ? grid[y].charAt(x) : '.';
    }

    /** Feld der Hauptrunde */
    public boolean loop(int x, int y) {
        char c = at(x, y);
        return c == '#' || c == 'S';
    }

    public boolean shortcut(int x, int y) {
        return at(x, y) == 'o';
    }
}
