package de.crafterteam.marioparty.board;

import org.bukkit.Location;

/** Ein Feld: Mittelpunkt (Block, auf dem man steht), Feldart, Nachfolger (1 oder 2 bei einer Abzweigung). */
public final class Field {

    public final int index, x, y, z;
    public final boolean shortcut;
    public FieldType type;
    final Location center;
    int[] next = new int[0];
    /** Freies Laufen: next enthält alle Nachbarn */
    boolean free;

    Field(int index, int x, int y, int z, FieldType type, boolean shortcut, Location center) {
        this.index = index;
        this.x = x;
        this.y = y;
        this.z = z;
        this.type = type;
        this.shortcut = shortcut;
        this.center = center;
    }

    /** Stehposition (Blockmitte, Füße). */
    public Location stand() {
        return center.clone();
    }

    public int[] next() {
        return next;
    }

    public boolean junction() {
        return next.length > (free ? 2 : 1);
    }
}
