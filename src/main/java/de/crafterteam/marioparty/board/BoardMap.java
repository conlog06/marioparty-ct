package de.crafterteam.marioparty.board;

import org.bukkit.Material;

/**
 * Spielbretter als Raster: '#' = Feld, 'S' = Startfeld, '.' = leer. Jedes Feld hat genau zwei Nachbarn (eine Runde).
 * Ein Rasterfeld = 4 Blöcke (3×3 Feld + 1 Block Weg).
 */
public enum BoardMap {

    PILZWALD("Pilzwald", "<#4ADE80>", Material.RED_MUSHROOM, Material.GRASS_BLOCK, Material.DIRT, Material.DIRT_PATH, new String[]{
            "S##########",
            "#.........#",
            "#..#####..#",
            "#..#...#..#",
            "####...####"}),
    WUESTE("Wüstentempel", "<#FBBF24>", Material.CACTUS, Material.SAND, Material.SANDSTONE, Material.SMOOTH_SANDSTONE, new String[]{
            "..S######..",
            "..#.....#..",
            "###.....###",
            "#.........#",
            "###########"}),
    EISGIPFEL("Eisgipfel", "<#7DD3FC>", Material.SNOWBALL, Material.SNOW_BLOCK, Material.PACKED_ICE, Material.POLISHED_DIORITE, new String[]{
            "S####......",
            "#...#......",
            "#...#####..",
            "#.......#..",
            "#...#####..",
            "#...#......",
            "#####......"});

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

    public int width() {
        return grid[0].length();
    }

    public int height() {
        return grid.length;
    }

    public boolean cell(int x, int y) {
        return y >= 0 && y < grid.length && x >= 0 && x < grid[y].length() && grid[y].charAt(x) != '.';
    }
}
