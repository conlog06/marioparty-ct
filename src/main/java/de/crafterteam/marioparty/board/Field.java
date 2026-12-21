package de.crafterteam.marioparty.board;

import org.bukkit.Location;

/** Ein Feld: Position in der Runde, Blockmitte (x/z), Feldart. */
public final class Field {

    public final int index, x, z;
    public FieldType type;
    final Location center;

    Field(int index, int x, int z, FieldType type, Location center) {
        this.index = index;
        this.x = x;
        this.z = z;
        this.type = type;
        this.center = center;
    }

    /** Stehposition (Blockmitte, eine Ebene über dem Feld). */
    public Location stand() {
        return center.clone();
    }
}
