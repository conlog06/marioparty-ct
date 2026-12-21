package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Reaktionstest: 8 Runden. Wird die Lampe grün, zählt der schnellste Klick (+3, +2, +1). Zu früh = -1. */
public final class Reaction extends Minigame {

    private static final int ROUNDS = 8;
    private int round, greenAt = -1, waitUntil, nextAt = 60;
    private final Set<UUID> clicked = new HashSet<>();
    private int place;

    public Reaction(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 60;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, 8.5, Material.POLISHED_ANDESITE);
        b.fill(w, cx - 2, y + 1, cz - 2, cx + 2, y + 5, cz + 2, Material.RED_CONCRETE);
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 6.5);
    }

    @Override
    public boolean frozen(Player p) {
        return true;
    }

    private void lamp(Material m) {
        int y = run.floorY();
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++)
                for (int h = 1; h <= 5; h++) run.world().getBlockAt(run.cx() + x, y + h, run.cz() + z).setType(m, false);
    }

    @Override
    public void tick(int t) {
        if (round > ROUNDS) return;
        if (greenAt < 0 && t >= nextAt) {
            // grün werden lassen
            greenAt = t;
            clicked.clear();
            place = 0;
            lamp(Material.LIME_CONCRETE);
            for (Player p : run.online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 2f);
            waitUntil = t + 40;
        } else if (greenAt >= 0 && (t >= waitUntil || clicked.size() >= run.size())) {
            greenAt = -1;
            round++;
            lamp(Material.RED_CONCRETE);
            nextAt = t + 30 + run.game().random().nextInt(70);
            if (round > ROUNDS) for (Player p : run.online()) Msg.title(p, "<acc>Fertig!", "", 20);
            else for (Player p : run.online()) Msg.bar(p, "<bad>Warten … <dim>(Runde " + round + "/" + ROUNDS + ")");
        }
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        e.setCancelled(true);
        if (!run.running() || e.getHand() == EquipmentSlot.OFF_HAND || round > ROUNDS) return;
        if (greenAt < 0) {
            if (clicked.add(p.getUniqueId())) {
                run.addScore(p, -1);
                Msg.bar(p, "<bad>Zu früh! -1");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            }
            return;
        }
        if (!clicked.add(p.getUniqueId())) return;
        int pts = Math.max(0, 3 - place);
        place++;
        run.addScore(p, pts);
        Msg.bar(p, "<ok>" + place + ". Platz <txt>(" + ((run.elapsedTicks() - greenAt) * 50) + " ms) <ok>+" + pts);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
    }

    @Override
    public boolean finished() {
        return round > ROUNDS;
    }

    @Override
    public void start() {
        // falsche Klicks der Vorrunde zurücksetzen
        clicked.clear();
        round = 1;
    }

    @Override
    public String status(UUID id) {
        return "<acc>⚡ <txt><b>" + run.score(id) + "</b> <mut>Punkte";
    }
}
