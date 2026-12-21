package de.crafterteam.marioparty.minigame.games;

import de.crafterteam.marioparty.minigame.Minigame;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Reise nach Jerusalem: Musik läuft → Stille → auf ein Goldfeld stellen. Wer keins hat, fliegt raus. */
public final class MusicalChairs extends Minigame {

    private static final Sound[] NOTES = {Sound.BLOCK_NOTE_BLOCK_HARP, Sound.BLOCK_NOTE_BLOCK_BELL, Sound.BLOCK_NOTE_BLOCK_FLUTE,
            Sound.BLOCK_NOTE_BLOCK_XYLOPHONE};
    private final List<Block> chairs = new ArrayList<>();
    private final Map<Block, UUID> claims = new HashMap<>();
    private boolean music;
    private int phaseEnd;

    public MusicalChairs(MinigameRunner run) {
        super(run);
    }

    @Override
    public int duration() {
        return 150;
    }

    @Override
    public void build(Builder b, World w, int cx, int y, int cz) {
        b.disk(w, cx, y, cz, 9.5, Material.WHITE_CONCRETE);
        b.disk(w, cx, y, cz, 2.5, Material.PINK_CONCRETE);
        for (int i = 0; i < 360; i += 6) {
            double a = Math.toRadians(i);
            b.set(w, cx + (int) Math.round(Math.cos(a) * 10), y + 1, cz + (int) Math.round(Math.sin(a) * 10), Material.WHITE_STAINED_GLASS_PANE);
        }
    }

    @Override
    public Location spawn(int index, int count) {
        return run.ring(index, count, 7);
    }

    @Override
    public void start() {
        startMusic(1);
    }

    private void startMusic(int t) {
        music = true;
        removeChairs();
        phaseEnd = t + 100 + run.game().random().nextInt(140);
        for (Player p : run.alive()) Msg.title(p, "<ok>♪ ♫ ♪", "<mut>Lauf im Kreis!", 20);
    }

    private void removeChairs() {
        for (Block b : chairs) b.setType(Material.WHITE_CONCRETE, false);
        chairs.clear();
        claims.clear();
    }

    private void stopMusic(int t) {
        music = false;
        int n = Math.max(1, run.alive().size() - 1);
        double offset = run.game().random().nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double a = offset + Math.PI * 2 * i / n;
            double r = 4 + run.game().random().nextDouble() * 4;
            Block b = run.world().getBlockAt(run.cx() + (int) Math.round(Math.cos(a) * r), run.floorY(), run.cz() + (int) Math.round(Math.sin(a) * r));
            if (chairs.contains(b)) continue;
            b.setType(Material.GOLD_BLOCK, false);
            chairs.add(b);
        }
        phaseEnd = t + 60;
        for (Player p : run.alive()) {
            Msg.title(p, "<bad><b>STOPP!", "<acc>Schnell auf ein Goldfeld!", 30);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        }
    }

    @Override
    public void tick(int t) {
        if (music) {
            if (t % 4 == 0) {
                Sound s = NOTES[(t / 32) % NOTES.length];
                float pitch = (float) Math.pow(2, ((t * 7) % 12 - 6) / 12.0);
                for (Player p : run.online()) p.playSound(p.getLocation(), s, 0.6f, pitch);
            }
            if (t >= phaseEnd) stopMusic(t);
            return;
        }
        for (Player p : run.alive()) {
            Block below = p.getLocation().add(0, -0.2, 0).getBlock();
            if (below.getType() != Material.GOLD_BLOCK || !chairs.contains(below)) continue;
            if (claims.containsValue(p.getUniqueId()) || claims.containsKey(below)) continue;
            claims.put(below, p.getUniqueId());
            below.setType(Material.EMERALD_BLOCK, false);
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
        }
        if (t >= phaseEnd) {
            for (Player p : run.alive()) if (!claims.containsValue(p.getUniqueId())) run.eliminate(p, "hat keinen Platz bekommen");
            if (run.alive().size() > 1) startMusic(t);
        }
    }
}
