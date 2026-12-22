package de.crafterteam.marioparty.minigame;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.UUID;

/**
 * Basis für alle Minigames. Die Arena wird bei jedem Start frisch gebaut (Mitte: {@link MinigameRunner#cx()} / floorY / cz).
 * Standard: "Last Man Standing" – wer runterfällt, ist raus; Platzierung nach Ausscheide-Reihenfolge.
 * Punkte-Spiele überschreiben {@link #lastStanding()} und vergeben Punkte über {@link MinigameRunner#addScore}.
 */
public abstract class Minigame {

    protected final MinigameRunner run;

    protected Minigame(MinigameRunner run) {
        this.run = run;
    }

    protected MarioParty plugin() {
        return run.plugin();
    }

    /** Spielzeit in Sekunden */
    public int duration() {
        return 90;
    }

    public boolean lastStanding() {
        return true;
    }

    /** Arena bauen. Boden-Mitte = (cx, y, cz), Spieler stehen auf y+1. */
    public abstract void build(Builder b, World w, int cx, int y, int cz);

    /** Startposition für Spieler i von n */
    public Location spawn(int index, int count) {
        return run.ring(index, count, 6);
    }

    /** Ausrüstung nach dem Teleport */
    public void prepare(Player p) {
    }

    public void start() {
    }

    /** Jeden Tick während des Spiels */
    public void tick(int t) {
    }

    /** Unterhalb dieser Höhe gilt man als runtergefallen */
    public double voidY() {
        return run.floorY() - 6;
    }

    public void onFall(Player p) {
        if (lastStanding()) run.eliminate(p, "ist runtergefallen");
        else p.teleport(spawn(run.indexOf(p), run.size()));
    }

    public boolean finished() {
        if (!lastStanding()) return false;
        return run.alive().size() <= (run.size() > 1 ? 1 : 0);
    }

    /** Darf sich der Spieler gerade nicht bewegen? */
    public boolean frozen(Player p) {
        return false;
    }

    /** Schaden an einem Spieler (auch durch andere Spieler/Mobs). Standard: kein Schaden. */
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
    }

    /** @return true = Abbauen erlaubt */
    public boolean onBreak(Player p, Block b) {
        return false;
    }

    /** @return true = Setzen erlaubt */
    public boolean onPlace(Player p, Block b) {
        return false;
    }

    public void onInteract(Player p, PlayerInteractEvent e) {
    }

    public void onExplode(EntityExplodeEvent e) {
        e.blockList().clear();
    }

    public void onEntityDeath(EntityDeathEvent e) {
    }

    /** Rechtsklick auf eine Entity (z. B. Händler) */
    public void onInteractEntity(Player p, org.bukkit.entity.Entity e) {
    }

    /** Schaden an einem Nicht-Spieler in der Arena (z. B. Boss) */
    public void onEntityDamage(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
    }

    public void onProjectileHit(ProjectileHitEvent e) {
    }

    public void onEliminate(Player p) {
    }

    /** Zusatzzeile in der Actionbar, z. B. Punkte */
    public String status(UUID id) {
        return null;
    }

    /** Kurz vor der Auswertung (letzte Punkte vergeben) */
    public void onFinish() {
    }

    /** Nach dem Spiel: eigene Entities, Effekte … entfernen */
    public void cleanup() {
    }
}
