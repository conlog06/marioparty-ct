package de.crafterteam.marioparty.board;

import org.bukkit.Location;

/** Ein Feld: Blockmitte (x/z), Feldart, Nachfolger (1 oder 2 bei einer Abzweigung). */
public final class Field {

    public final int index, x, z;
    public final boolean shortcut;
    public FieldType type;
    final Location center;
    int[] next = new int[0];

    Field(int index, int x, int z, FieldType type, boolean shortcut, Location center) {
        this.index = index;
        this.x = x;
        this.z = z;
        this.type = type;
        this.shortcut = shortcut;
        this.center = center;
    }

    /** Stehposition (Blockmitte, eine Ebene über dem Feld). */
    public Location stand() {
        return center.clone();
    }

    public int[] next() {
        return next;
    }

    public boolean junction() {
        return next.length > 1;
    }
}
