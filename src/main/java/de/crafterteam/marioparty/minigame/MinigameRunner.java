package de.crafterteam.marioparty.minigame;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.game.Hud;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ablauf eines Minigames: Vorstellung (Arena wird parallel gebaut) → Teleport → 3-2-1 → Spiel → Ergebnis → zurück.
 * Liefert die Platzierungen als Gruppen (Gleichstand = eine Gruppe).
 */
public final class MinigameRunner {

    public enum Phase {INTRO, COUNTDOWN, RUNNING, RESULTS, DONE}

    /** Arena-Bereich, der vor und nach jedem Spiel geleert wird */
    private static final int R = 32, DOWN = 22, UP = 30;

    private final MarioParty plugin;
    private final Game game;
    private final MinigameType type;
    private final Minigame mg;
    private final List<UUID> players = new ArrayList<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Map<UUID, Integer> score = new HashMap<>();
    private final boolean duel;
    private final Consumer<List<List<UUID>>> done;
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10);

    private Phase phase = Phase.INTRO;
    private final Location center;
    private boolean built;
    private int ticks, phaseTicks, timeLeft, eliminatedCount;
    private BukkitTask task;

    public MinigameRunner(MarioParty plugin, Game game, MinigameType type, List<Player> list, boolean duel,
                          Consumer<List<List<UUID>>> done) {
        this.plugin = plugin;
        this.game = game;
        this.type = type;
        this.duel = duel;
        this.done = done;
        this.center = plugin.world().arenaCenter();
        for (Player p : list) {
            players.add(p.getUniqueId());
            alive.add(p.getUniqueId());
            score.put(p.getUniqueId(), 0);
        }
        this.mg = type.create(this);
    }

    // ── Zugriff für Minigames ────────────────────────────────────

    public MarioParty plugin() {
        return plugin;
    }

    public Game game() {
        return game;
    }

    public MinigameType type() {
        return type;
    }

    public Minigame minigame() {
        return mg;
    }

    public Phase phase() {
        return phase;
    }

    public boolean running() {
        return phase == Phase.RUNNING;
    }

    public boolean duel() {
        return duel;
    }

    public World world() {
        return center.getWorld();
    }

    public int cx() {
        return center.getBlockX();
    }

    public int cz() {
        return center.getBlockZ();
    }

    /** Blockhöhe des Arenabodens */
    public int floorY() {
        return center.getBlockY() - 1;
    }

    public Location center() {
        return center.clone();
    }

    public int size() {
        return players.size();
    }

    public int secondsLeft() {
        return timeLeft;
    }

    public int elapsedTicks() {
        return ticks;
    }

    public boolean contains(Player p) {
        return phase != Phase.DONE && players.contains(p.getUniqueId());
    }

    public boolean isAlive(Player p) {
        return alive.contains(p.getUniqueId());
    }

    public int indexOf(Player p) {
        return Math.max(0, players.indexOf(p.getUniqueId()));
    }

    public List<Player> online() {
        List<Player> l = new ArrayList<>();
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) l.add(p);
        }
        return l;
    }

    public List<Player> alive() {
        List<Player> l = new ArrayList<>();
        for (UUID id : alive) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) l.add(p);
        }
        return l;
    }

    public int score(UUID id) {
        return score.getOrDefault(id, 0);
    }

    public void addScore(Player p, int n) {
        score.merge(p.getUniqueId(), n, Integer::sum);
    }

    public void setScore(Player p, int n) {
        score.put(p.getUniqueId(), n);
    }

    public String name(Player p) {
        GamePlayer gp = game.player(p);
        return gp != null ? gp.tagName() : "<txt>" + p.getName();
    }

    /** Position im Kreis um die Mitte, Blick zur Mitte */
    public Location ring(int i, int n, double radius) {
        double a = Math.PI * 2 * i / Math.max(1, n);
        Location l = center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
        l.setDirection(center.toVector().subtract(l.toVector()).setY(0));
        return l;
    }

    // ── Ablauf ───────────────────────────────────────────────────

    public void start() {
        World w = world();
        for (int x = (cx() - R) >> 4; x <= (cx() + R) >> 4; x++)
            for (int z = (cz() - R) >> 4; z <= (cz() + R) >> 4; z++) w.addPluginChunkTicket(x, z, plugin);
        clearEntities();
        Builder b = plugin.builder();
        clearBlocks(b);
        mg.build(b, w, cx(), floorY(), cz());
        b.then(() -> built = true);

        for (Player p : online()) {
            Msg.title(p, (duel ? "<#E879F9>⚔ " : "<acc>") + "<b>" + type.display, "<mut>" + type.tagline, 90);
            plugin.pack().playTo(p, p.getLocation(), "minigame.intro", Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
            Msg.send(p, "<acc><b>" + type.display + "</b> <dim>– <mut>" + type.description);
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void clearBlocks(Builder b) {
        b.fill(world(), cx() - R, floorY() - DOWN, cz() - R, cx() + R, floorY() + UP, cz() + R, Material.AIR);
    }

    private void clearEntities() {
        for (Entity e : world().getNearbyEntities(center, R + 4, DOWN + UP, R + 4))
            if (!(e instanceof Player)) e.remove();
    }

    private void tick() {
        phaseTicks++;
        switch (phase) {
            case INTRO -> {
                if (phaseTicks >= 100 && built) enter();
            }
            case COUNTDOWN -> {
                if (phaseTicks % 20 == 0) {
                    int n = 3 - phaseTicks / 20 + 1;
                    for (Player p : online()) {
                        if (n > 0) {
                            Msg.title(p, "<acc><b>" + n, "<mut>" + type.display, 20);
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
                        }
                    }
                }
                if (phaseTicks >= 80) begin();
            }
            case RUNNING -> runTick();
            case RESULTS -> {
                if (phaseTicks >= 70) close();
            }
            default -> {
            }
        }
    }

    private void enter() {
        phase = Phase.COUNTDOWN;
        phaseTicks = 0;
        List<Player> list = online();
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            Hud.reset(p, GameMode.ADVENTURE);
            p.teleport(mg.spawn(players.indexOf(p.getUniqueId()), players.size()));
            mg.prepare(p);
            p.showBossBar(bar);
        }
        bar.name(Msg.mm("<acc><b>" + type.display));
        bar.progress(1f);
    }

    private void begin() {
        phase = Phase.RUNNING;
        phaseTicks = 0;
        timeLeft = mg.duration();
        for (Player p : online()) {
            Msg.title(p, "<ok><b>LOS!", "", 15);
            plugin.pack().playTo(p, p.getLocation(), "minigame.go", Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.6f);
        }
        mg.start();
    }

    private void runTick() {
        ticks++;
        mg.tick(ticks);
        if (phase != Phase.RUNNING) return;
        if (ticks % 2 == 0) {
            for (Player p : alive()) {
                if (p.getLocation().getY() < mg.voidY()) mg.onFall(p);
                if (phase != Phase.RUNNING) return;
            }
        }
        if (ticks % 10 == 0) {
            for (Player p : online()) {
                String s = mg.status(p.getUniqueId());
                if (s != null) Msg.bar(p, s);
            }
        }
        if (ticks % 20 == 0) {
            timeLeft--;
            bar.name(Msg.mm("<acc><b>" + type.display + " <dim>· <txt>" + Msg.time(timeLeft)
                    + (mg.lastStanding() ? " <dim>· <mut>" + alive.size() + " übrig" : "")));
            bar.progress(Math.max(0f, Math.min(1f, timeLeft / (float) mg.duration())));
            if (timeLeft <= 5 && timeLeft > 0) for (Player p : online()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.5f);
        }
        if (timeLeft <= 0 || mg.finished() || alive.isEmpty() && mg.lastStanding()) finish();
    }

    /** Spieler scheidet aus (Last Man Standing): Zuschauer über der Arena */
    public void eliminate(Player p, String why) {
        if (!alive.remove(p.getUniqueId())) return;
        if (mg.lastStanding()) score.put(p.getUniqueId(), eliminatedCount++);
        mg.onEliminate(p);
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        Location at = center.clone().add(0, 12, 0);
        at.setPitch(70);
        p.teleport(at);
        p.setVelocity(new Vector());
        Msg.title(p, "<bad><b>Ausgeschieden!", "<mut>" + why, 40);
        for (Player o : online()) {
            Msg.send(o, name(p) + " <mut>" + why + ". <dim>(" + alive.size() + " übrig)");
            o.playSound(o.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.6f, 0.8f);
        }
        world().spawnParticle(Particle.CLOUD, p.getLocation(), 20, 0.3, 0.3, 0.3, 0.05);
    }

    public void quit(Player p) {
        alive.remove(p.getUniqueId());
        players.remove(p.getUniqueId());
        score.remove(p.getUniqueId());
        p.hideBossBar(bar);
        if (players.isEmpty() && phase != Phase.DONE) abort();
    }

    /** Spiel vorbei: Platzierungen berechnen und anzeigen */
    public void finish() {
        if (phase != Phase.RUNNING) return;
        phase = Phase.RESULTS;
        phaseTicks = 0;
        try {
            mg.onFinish();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Minigame-Auswertung fehlgeschlagen: " + e);
        }
        if (mg.lastStanding()) for (UUID id : alive) score.put(id, eliminatedCount + 1);
        List<List<UUID>> placements = placements();
        List<UUID> winners = placements.isEmpty() ? List.of() : placements.get(0);
        StringBuilder names = new StringBuilder();
        for (UUID id : winners) {
            Player w = Bukkit.getPlayer(id);
            if (w == null) continue;
            if (!names.isEmpty()) names.append("<mut> & ");
            names.append(name(w));
        }
        boolean tie = winners.size() > 1 && duel;
        for (Player p : online()) {
            if (tie) Msg.title(p, "<acc><b>Unentschieden!", "", 50);
            else Msg.title(p, names + " <acc><b>gewinnt!", "<mut>" + type.display, 50);
            plugin.pack().playTo(p, p.getLocation(), winners.contains(p.getUniqueId()) ? "game.win" : "minigame.end",
                    winners.contains(p.getUniqueId()) ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 1f);
        }
        this.result = placements;
    }

    private List<List<UUID>> result = List.of();

    private List<List<UUID>> placements() {
        TreeMap<Integer, List<UUID>> byScore = new TreeMap<>((a, b) -> Integer.compare(b, a));
        for (UUID id : players) byScore.computeIfAbsent(score.getOrDefault(id, 0), k -> new ArrayList<>()).add(id);
        return new ArrayList<>(byScore.values());
    }

    private void close() {
        phase = Phase.DONE;
        teardown();
        done.accept(result);
    }

    /** Sofort beenden ohne Ergebnis (Server-Stopp, Spiel abgebrochen) */
    public void abort() {
        if (phase == Phase.DONE) return;
        phase = Phase.DONE;
        teardown();
        for (Player p : online()) {
            Hud.reset(p, GameMode.ADVENTURE);
            if (game.board() != null) {
                GamePlayer gp = game.player(p);
                if (gp != null) p.teleport(game.standLocation(gp));
            } else p.teleport(plugin.world().waitingSpawn());
        }
    }

    private void teardown() {
        if (task != null) task.cancel();
        try {
            mg.cleanup();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Minigame-Cleanup fehlgeschlagen: " + e);
        }
        for (Player p : online()) {
            p.hideBossBar(bar);
            Hud.reset(p, GameMode.ADVENTURE);
        }
        clearEntities();
        clearBlocks(plugin.builder());
        World w = world();
        plugin.builder().then(() -> {
            for (int x = (cx() - R) >> 4; x <= (cx() + R) >> 4; x++)
                for (int z = (cz() - R) >> 4; z <= (cz() + R) >> 4; z++) w.removePluginChunkTicket(x, z, plugin);
        });
    }

    /** Während Countdown/Ergebnis stillstehen; im Spiel entscheidet das Minigame */
    public boolean frozen(Player p) {
        if (!alive.contains(p.getUniqueId())) return false;
        return phase == Phase.COUNTDOWN || phase == Phase.RUNNING && mg.frozen(p);
    }
}
