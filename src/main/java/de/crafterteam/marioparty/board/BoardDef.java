package de.crafterteam.marioparty.board;

import org.bukkit.Material;

/** Ein wählbares Brett: eingebaut (generiert) oder eigene Map aus dem Brett-Editor. */
public interface BoardDef {

    String id();

    String display();

    /** MiniMessage-Farbtag */
    String color();

    Material icon();

    boolean custom();
}
