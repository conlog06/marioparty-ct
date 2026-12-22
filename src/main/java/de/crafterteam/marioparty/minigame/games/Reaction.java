package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Reaktionstest mit drei Rundenarten:
 * <ul>
 *   <li><b>Grün</b>: sofort klicken (+3/+2/+1)</li>
 *   <li><b>Falle</b>: die Lampe wird blau – wer klickt, verliert 2 Punkte</li>
 *   <li><b>Farbe</b>: die Lampe zeigt eine Farbe – die passende Wolle in die Hand nehmen und klicken (falsch = -1)</li>
 * </ul>
 */
public final class Reaction extends Minigame {

    private enum Kind {GREEN, TRAP, COLOR}

    private static final int ROUNDS = 10;
    private static final Material[] COLORS = {Material.RED_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE};
    private static final Material[] WOOL = {Material.RED_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL, Material.LIGHT_BLUE_WOOL};
    private static final String[] NAMES = {"<#EF4444>Rot", "<#FACC15>Gelb", "<#84CC16>Grün", "<#38BDF8>Blau"};

    private int round, activeAt = -1, waitUntil, nextAt = 60, color, place;
    private Kind kind = Kind.GREEN;
    private final Set<UUID> clicked = new HashSet<>();

    public Reaction(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 90;
    }

    @Override
    public boolean lastStanding() {
        return false;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, 8.5, Material.POLISHED_ANDESITE);
        b.fill(w, cx - 2, y + 1, cz - 2, cx + 2, y + 5, cz + 2, Material.GRAY_CONCRETE);
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 6.5);
    }

    @Override
    public void prepare(Player p) {
        for (int i = 0; i < 4; i++) p.getInventory().setItem(i, Items.make(WOOL[i], "mg", NAMES[i] + " <dim>(für Farbrunden)"));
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
    public void start() {
        clicked.clear();
        round = 1;
        lamp(Material.GRAY_CONCRETE);
        for (Player p : run.online())
            Msg.send(p, "<acc>Grün <mut>= sofort klicken · <#38BDF8>Blau <mut>= NICHT klicken · <txt>Farbe <mut>= passende Wolle halten und klicken");
    }

    @Override
    public void tick(int t) {
        if (round > ROUNDS) return;
        if (activeAt < 0 && t >= nextAt) {
            activeAt = t;
            clicked.clear();
            place = 0;
            int r = run.game().random().nextInt(100);
            kind = round <= 2 ? Kind.GREEN : r < 50 ? Kind.GREEN : r < 75 ? Kind.TRAP : Kind.COLOR;
            switch (kind) {
                case GREEN -> lamp(Material.LIME_CONCRETE);
                case TRAP -> lamp(Material.BLUE_CONCRETE);
                case COLOR -> {
                    color = run.game().random().nextInt(COLORS.length);
                    lamp(COLORS[color]);
                    for (Player p : run.online()) Msg.title(p, "", NAMES[color] + "<txt>!", 15);
                }
            }
            for (Player p : run.online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, kind == Kind.TRAP ? 0.6f : 2f);
            waitUntil = t + (kind == Kind.TRAP ? 35 : 50);
        } else if (activeAt >= 0 && (t >= waitUntil || kind != Kind.TRAP && clicked.size() >= run.size())) {
            activeAt = -1;
            round++;
            lamp(Material.GRAY_CONCRETE);
            nextAt = t + 30 + run.game().random().nextInt(60);
            if (round > ROUNDS) for (Player p : run.online()) Msg.title(p, "<acc>Fertig!", "", 20);
            else for (Player p : run.online()) Msg.bar(p, "<mut>Warten … <dim>(Runde " + round + "/" + ROUNDS + ")");
        }
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        e.setCancelled(true);
        if (!run.running() || e.getHand() == EquipmentSlot.OFF_HAND || round > ROUNDS) return;
        if (activeAt < 0) {
            if (clicked.add(p.getUniqueId())) {
                run.addScore(p, -1);
                Msg.bar(p, "<bad>Zu früh! -1");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            }
            return;
        }
        if (!clicked.add(p.getUniqueId())) return;
        if (kind == Kind.TRAP) {
            run.addScore(p, -2);
            Msg.bar(p, "<bad>Falle! Blau heißt NICHT klicken. -2");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
            return;
        }
        if (kind == Kind.COLOR) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType() != WOOL[color]) {
                run.addScore(p, -1);
                Msg.bar(p, "<bad>Falsche Farbe! -1");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
        }
        int pts = Math.max(1, 4 - place);
        place++;
        run.addScore(p, pts);
        Msg.bar(p, "<ok>" + place + ". Platz <txt>(" + ((run.elapsedTicks() - activeAt) * 50) + " ms) <ok>+" + pts);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
    }

    @Override
    public boolean finished() {
        return round > ROUNDS;
    }

    @Override
    public String status(UUID id) {
        return "<acc>⚡ <txt><b>" + run.score(id) + "</b> <mut>Punkte <dim>· Runde " + Math.min(round, ROUNDS) + "/" + ROUNDS;
    }
}
