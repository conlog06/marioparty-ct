package de.crafterteam.marioparty.world;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Location ↔ "welt,x,y,z,yaw,pitch" */
public final class Locs {

    private Locs() {
    }

    public static String format(Location l) {
        return String.format(java.util.Locale.ROOT, "%s,%.2f,%.2f,%.2f,%.1f,%.1f",
                l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    public static Location parse(String s) {
        if (s == null || s.isBlank()) return null;
        String[] p = s.split(",");
        if (p.length < 4) return null;
        World w = Bukkit.getWorld(p[0].trim());
        if (w == null) return null;
        try {
            Location l = new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
            if (p.length >= 6) {
                l.setYaw(Float.parseFloat(p[4]));
                l.setPitch(Float.parseFloat(p[5]));
            }
            return l;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
