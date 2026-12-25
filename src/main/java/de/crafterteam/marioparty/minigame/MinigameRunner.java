package de.crafterteam.marioparty.minigame;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.game.Hud;
import de.crafterteam.marioparty.util.Gui;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.Builder;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ablauf eines Minigames: Vorschau mit „Bereit“-Knopf (Arena wird parallel gebaut) → Teleport → 3-2-1 → Spiel → Ergebnis → zurück.
 * Optional als 2-gegen-2 (Team-Punkte, kein Eigenbeschuss). Liefert die Platzierungen als Gruppen (Gleichstand = eine Gruppe).
 */
public final class MinigameRunner {

    public enum Phase {INTRO, COUNTDOWN, RUNNING, RESULTS, DONE}

    /** Arena-Bereich, der vor und nach jedem Spiel geleert wird */
    private static final int R = 32, DOWN = 22, UP = 34;
    private static final String[] TEAM_NAMES = {"<#EF4444>Team Rot", "<#3B82F6>Team Blau"};
    private static final Color[] TEAM_COLORS = {Color.fromRGB(0xEF4444), Color.fromRGB(0x3B82F6)};

    private final MarioParty plugin;
    private final Game game;
    private final MinigameType type;
    private final Minigame mg;
    private final List<UUID> players = new ArrayList<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Map<UUID, Integer> score = new HashMap<>();
    private final Map<UUID, Integer> teamOf = new HashMap<>();
    private final Set<UUID> ready = new HashSet<>();
    private final boolean duel;
    private final Consumer<List<List<UUID>>> done;
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10);
    private final Location center;

    private UUID solo;
    private Phase phase = Phase.INTRO;
    private boolean built;
    private int ticks, phaseTicks, timeLeft, eliminatedCount;
    private BukkitTask task;
    private List<List<UUID>> result = List.of();

    public MinigameRunner(MarioParty plugin, Game game, MinigameType type, List<Player> list, boolean duel, boolean team,
                          Consumer<List<List<UUID>>> done) {
        this.plugin = plugin;
        this.game = game;
        this.type = type;
        this.duel = duel;
        this.done = done;
        this.center = plugin.world().arenaCenter(game.id());
        for (Player p : list) {
            players.add(p.getUniqueId());
            alive.add(p.getUniqueId());
            score.put(p.getUniqueId(), 0);
        }
        if (team && players.size() >= 4) {
            List<UUID> shuffled = new ArrayList<>(players);
            Collections.shuffle(shuffled, game.random());
            for (int i = 0; i < shuffled.size(); i++) teamOf.put(shuffled.get(i), i % 2);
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

    public boolean teams() {
        return !teamOf.isEmpty();
    }

    /** 1-gegen-3: dieser Spieler spielt allein gegen alle anderen */
    public void oneVsThree(UUID soloId) {
        if (!players.contains(soloId) || players.size() < 3) return;
        solo = soloId;
        teamOf.clear();
        for (UUID u : players) teamOf.put(u, u.equals(soloId) ? 0 : 1);
    }

    /** Partner-Modus: feste Teams vorgeben (Spieler → Team 0/1) */
    public void fixedTeams(Map<UUID, Integer> teams) {
        teamOf.clear();
        for (UUID u : players) teamOf.put(u, teams.getOrDefault(u, 0));
    }

    /** Der Einzelkämpfer im 1-gegen-3 (sonst null) */
    public UUID solo() {
        return solo;
    }

    private String teamName(int t) {
        if (solo != null) return t == 0 ? "<#FDE047>Einzelkämpfer" : "<#3B82F6>Team Trio";
        return TEAM_NAMES[t];
    }

    private String modeTitle() {
        return duel ? "<#E879F9>⚔ " : solo != null ? "<#FDE047>1 gegen 3: " : teams() ? "<acc>2 gegen 2: " : "<acc>";
    }

    /** Gleiches Team (im 2-gegen-2) */
    /** Team-Nummer (0/1) oder -1 ohne Teams */
    public int team(Player p) {
        return teamOf.getOrDefault(p.getUniqueId(), -1);
    }

    public boolean sameTeam(Player a, Player b) {
        Integer ta = teamOf.get(a.getUniqueId()), tb = teamOf.get(b.getUniqueId());
        return ta != null && ta.equals(tb);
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
        for (UUID u : players) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) l.add(p);
        }
        return l;
    }

    public List<Player> alive() {
        List<Player> l = new ArrayList<>();
        for (UUID u : alive) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) l.add(p);
        }
        return l;
    }

    public int score(UUID u) {
        return score.getOrDefault(u, 0);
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
            Msg.title(p, modeTitle() + "<b>" + type.display, "<mut>" + type.tagline, 60);
            plugin.pack().playTo(p, p.getLocation(), "minigame.intro", Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
            Msg.send(p, "<acc><b>" + type.display + "</b> <dim>– <mut>" + type.description);
            if (teams()) {
                StringBuilder mates = new StringBuilder();
                for (Player o : online()) if (o != p && sameTeam(o, p)) mates.append(name(o));
                if (solo != null && solo.equals(p.getUniqueId())) Msg.send(p, "<#FDE047>Du spielst allein gegen alle anderen!");
                else Msg.send(p, "<mut>Du spielst in " + teamName(teamOf.get(p.getUniqueId())) + " <mut>mit " + mates + "<mut>.");
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (phase == Phase.INTRO) for (Player p : online()) preview(p);
        }, 20L);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Vorschau-Menü mit Erklärung und Bereit-Knopf */
    private void preview(Player p) {
        Gui g = new Gui(p, Gui.Texture.MINIGAME, "<acc>" + type.display);
        g.set(11, Items.make(type.icon, null, "<acc><b>" + type.display, "<mut>" + type.tagline, "",
                "<txt>" + type.description, "", "<info>Steuerung: <txt>" + type.controls), null);
        String mode = duel ? "<#E879F9>Duell" : solo != null ? "<#FDE047>1 gegen 3 – " + teamName(teamOf.getOrDefault(p.getUniqueId(), 1))
                : teams() ? "<acc>2 gegen 2 – " + teamName(teamOf.getOrDefault(p.getUniqueId(), 0)) : "<txt>Jeder gegen jeden";
        g.set(13, Items.make(Material.PAPER, null, "<pri><b>Modus", mode, "<mut>Spieler: <txt>" + players.size()), null);
        boolean isReady = ready.contains(p.getUniqueId());
        g.set(15, Items.model(Items.make(isReady ? Material.LIME_DYE : Material.GRAY_DYE, null,
                isReady ? "<ok><b>✔ Bereit" : "<ok><b>Bereit!", "<mut>" + ready.size() + "/" + players.size() + " bereit",
                isReady ? "" : "<dim>» Klicken"), isReady ? "ready" : "not_ready"), pl -> {
            if (ready.add(pl.getUniqueId())) {
                pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
                for (Player o : online()) Msg.bar(o, "<ok>" + ready.size() + "/" + players.size() + " <mut>bereit");
            }
            g.closeSilently(pl);
        });
        if (bettable()) {
            GamePlayer me = game.player(p);
            GamePlayer target = me == null || me.betOn == null ? null : game.players().get(me.betOn);
            int amount = plugin.getConfig().getInt("bets.amount", 5);
            double mult = plugin.getConfig().getDouble("bets.multiplier", 3);
            g.set(22, Items.make(Material.GOLD_INGOT, null, "<coin><b>Wetten",
                    target == null ? "<mut>Setz <coin>" + amount + " ● <mut>auf den Sieger" : "<ok>Deine Wette: " + target.tagName(),
                    "<mut>Gewinnt er, bekommst du <coin>" + (int) Math.round(amount * mult) + " ●",
                    "", target == null ? "<dim>» Klicken" : "<dim>Wette steht"), target != null || me == null ? null : pl -> bet(pl, me, amount));
        }
        g.fill().open(p);
    }

    /** Wetten nur bei Jeder-gegen-jeden mit mind. 3 Spielern, vor dem Start */
    private boolean bettable() {
        return !duel && !teams() && players.size() >= 3 && phase == Phase.INTRO && !game.race()
                && plugin.getConfig().getBoolean("bets.enabled", true) && type != MinigameType.BOSS;
    }

    private void bet(Player p, GamePlayer me, int amount) {
        if (!bettable() || me.betOn != null) return;
        if (me.coins < amount) {
            Msg.send(p, "<bad>Du brauchst " + amount + " Münzen zum Wetten.");
            return;
        }
        List<GamePlayer> options = new ArrayList<>();
        for (UUID u : players) {
            GamePlayer o = game.players().get(u);
            if (o != null) options.add(o);
        }
        game.menus().pickPlayer(p, "Auf wen wettest du?", options, false, target -> {
            if (!bettable() || me.betOn != null || me.coins < amount) return;
            me.coins -= amount;
            me.betOn = target.id;
            me.betAmount = amount;
            Msg.send(p, "<coin>Wette platziert: <txt>" + amount + " ● <mut>auf " + target.tagName() + "<mut>.");
            p.playSound(p.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1f, 1.2f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (phase == Phase.INTRO && p.isOnline()) preview(p);
            }, 2L);
        });
    }

    private void clearBlocks(Builder b) {
        b.fill(world(), cx() - R, floorY() - DOWN, cz() - R, cx() + R, floorY() + UP, cz() + R, Material.AIR);
    }

    private void clearEntities() {
        for (Entity e : world().getNearbyEntities(center, R + 4, DOWN + UP, R + 4))
            if (!(e instanceof Player)) e.remove();
    }

    private boolean allReady() {
        for (Player p : online()) if (!ready.contains(p.getUniqueId())) return false;
        return true;
    }

    private void tick() {
        phaseTicks++;
        switch (phase) {
            case INTRO -> {
                int max = duel ? 160 : 300;
                if (built && (phaseTicks >= max || phaseTicks >= 40 && allReady())) enter();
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
        for (Player p : online()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui) p.closeInventory();
            Hud.reset(p, GameMode.ADVENTURE);
            p.teleport(mg.spawn(players.indexOf(p.getUniqueId()), players.size()));
            mg.prepare(p);
            Integer t = teamOf.get(p.getUniqueId());
            if (t != null && p.getInventory().getChestplate() == null) {
                ItemStack shirt = new ItemStack(Material.LEATHER_CHESTPLATE);
                if (shirt.getItemMeta() instanceof LeatherArmorMeta m) {
                    m.setColor(TEAM_COLORS[t]);
                    shirt.setItemMeta(m);
                }
                p.getInventory().setChestplate(shirt);
            }
            plugin.pack().apply(p);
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
        boolean teamOver = teams() && mg.lastStanding() && aliveTeams() <= 1;
        if (timeLeft <= 0 || mg.finished() || teamOver || alive.isEmpty() && mg.lastStanding()) finish();
    }

    private int aliveTeams() {
        Set<Integer> t = new HashSet<>();
        for (UUID u : alive) t.add(teamOf.getOrDefault(u, -1));
        return t.size();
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
        teamOf.remove(p.getUniqueId());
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
        // Überlebende vor allen Ausgeschiedenen; untereinander zählen ihre Punkte (z. B. Kills)
        if (mg.lastStanding()) for (UUID u : alive) score.put(u, (eliminatedCount + 1) * 10000 + Math.max(0, score.getOrDefault(u, 0)));
        List<List<UUID>> placements = teams() ? teamPlacements() : placements();
        List<UUID> winners = placements.isEmpty() ? List.of() : placements.get(0);
        StringBuilder names = new StringBuilder();
        for (UUID u : winners) {
            Player w = Bukkit.getPlayer(u);
            if (w == null) continue;
            if (!names.isEmpty()) names.append("<mut> & ");
            names.append(name(w));
        }
        boolean tie = winners.size() > 1 && (duel || !teams() && winners.size() == players.size());
        for (Player p : online()) {
            if (tie) Msg.title(p, "<acc><b>Unentschieden!", "", 50);
            else Msg.title(p, names + " <acc><b>gewinn" + (winners.size() > 1 ? "en" : "t") + "!", "<mut>" + type.display, 50);
            plugin.pack().playTo(p, p.getLocation(), winners.contains(p.getUniqueId()) ? "game.win" : "minigame.end",
                    winners.contains(p.getUniqueId()) ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 1f);
        }
        this.result = placements;
    }

    private List<List<UUID>> placements() {
        TreeMap<Integer, List<UUID>> byScore = new TreeMap<>((a, b) -> Integer.compare(b, a));
        for (UUID u : players) byScore.computeIfAbsent(score.getOrDefault(u, 0), k -> new ArrayList<>()).add(u);
        return new ArrayList<>(byScore.values());
    }

    /** Team-Wertung: Last Man Standing = bestes Mitglied, Punkte-Spiele = Summe */
    private List<List<UUID>> teamPlacements() {
        Map<Integer, Integer> teamScore = new HashMap<>();
        Map<Integer, List<UUID>> members = new HashMap<>();
        for (UUID u : players) {
            int t = teamOf.getOrDefault(u, 0);
            int s = score.getOrDefault(u, 0);
            members.computeIfAbsent(t, k -> new ArrayList<>()).add(u);
            teamScore.merge(t, s, (x, y) -> mg.lastStanding() ? Math.max(x, y) : x + y);
        }
        // 1-gegen-3 bei Punkte-Spielen: Durchschnitt pro Spieler, damit der Einzelne eine faire Chance hat
        if (solo != null && !mg.lastStanding())
            for (var e : members.entrySet()) teamScore.put(e.getKey(), teamScore.get(e.getKey()) / Math.max(1, e.getValue().size()));
        List<Integer> order = new ArrayList<>(members.keySet());
        order.sort((a, b) -> Integer.compare(teamScore.get(b), teamScore.get(a)));
        List<List<UUID>> out = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            int t = order.get(i);
            if (i > 0 && teamScore.get(t).equals(teamScore.get(order.get(i - 1)))) out.get(out.size() - 1).addAll(members.get(t));
            else out.add(new ArrayList<>(members.get(t)));
        }
        return out;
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
            GamePlayer gp = game.player(p);
            if (game.board() != null && gp != null) p.teleport(game.standLocation(gp));
            else p.teleport(game.waitingSpawn());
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
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui) p.closeInventory();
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

    /** Während Countdown stillstehen; im Spiel entscheidet das Minigame */
    public boolean frozen(Player p) {
        if (!alive.contains(p.getUniqueId())) return false;
        return phase == Phase.COUNTDOWN || phase == Phase.RUNNING && mg.frozen(p);
    }
}
