package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.board.BoardDef;
import de.crafterteam.marioparty.board.Field;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.minigame.MinigameType;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.util.Sidebar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ein Spiel: Wartebereich → Brett bauen → Runden (Züge aller Spieler, danach ein Minigame) → Ende mit Bonussternen.
 * Mehrere Spiele laufen parallel (siehe {@link GameManager}); Bots füllen leere Plätze auf.
 */
public final class Game {

    private static final String[] BOT_NAMES = {"Pixel", "Blocki", "Kekso", "Würfelino", "Sternchen", "Creepy", "Glitzer", "Turbo"};

    private final MarioParty plugin;
    private final int id;
    private final Hud hud;
    private final Menus menus;
    private final Random random = new Random();

    private GameState state = GameState.WAITING;
    private final Map<UUID, GamePlayer> players = new LinkedHashMap<>();
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private final List<UUID> order = new ArrayList<>();
    private OrderRoll intro;
    private Podium podium;
    private Race race;
    /** Spieler, die während des Spiels rausgeflogen sind (ein Bot spielt für sie weiter) */
    private final Set<UUID> away = new HashSet<>();
    private RoundMods mods = new RoundMods();

    /** Änderungen, die nur für die aktuelle Runde gelten (Brett-Ereignisse) */
    public static final class RoundMods {
        public boolean sale;
        public int blue = 1, red = 1, starDiscount;
    }

    /** Läuft gerade ein Wettrennen (wer zuerst im Ziel ist)? */
    public boolean race() {
        return race != null;
    }

    /** Wettrennen: Felder vom Start bis zum Ziel (0 ohne Wettrennen) */
    public int raceLength() {
        return race == null ? 0 : race.length();
    }

    Race raceInfo() {
        return race;
    }

    /** Wettrennen: Felder bis zum Ziel */
    public int remaining(GamePlayer gp) {
        return race == null ? 0 : race.remaining(gp);
    }

    public RoundMods roundMods() {
        return mods;
    }

    /** Preis eines Items (Ausverkauf: halber Preis) */
    public int price(PartyItem item) {
        return mods.sale ? Math.max(1, item.price / 2) : item.price;
    }

    /** Sternpreis für diesen Spieler */
    public int starCost(GamePlayer gp) {
        int c = Math.max(5, plugin.getConfig().getInt("star-cost", 20) - mods.starDiscount);
        return gp.starDiscount ? c / 2 : c;
    }
    private final Map<UUID, String> boardVotes = new HashMap<>();
    private final Map<UUID, Integer> roundVotes = new HashMap<>();
    private final List<MinigameType> recent = new ArrayList<>();

    private Board board;
    private Turn turn;
    private MinigameRunner minigame;
    private int round, rounds, turnIndex, countdown, ticks;
    private BukkitTask task;

    public Game(MarioParty plugin, int id) {
        this.plugin = plugin;
        this.id = id;
        this.hud = new Hud(plugin, this);
        this.menus = new Menus(plugin, this);
    }

    // ── Zugriff ──────────────────────────────────────────────────

    public int id() {
        return id;
    }

    public MarioParty plugin() {
        return plugin;
    }

    public GameState state() {
        return state;
    }

    public Hud hud() {
        return hud;
    }

    public Menus menus() {
        return menus;
    }

    public Board board() {
        return board;
    }

    public Map<UUID, GamePlayer> players() {
        return players;
    }

    public GamePlayer player(Player p) {
        return players.get(p.getUniqueId());
    }

    public boolean spectating(Player p) {
        return spectators.contains(p.getUniqueId());
    }

    public int humans() {
        int n = 0;
        for (GamePlayer gp : players.values()) if (!gp.bot) n++;
        return n;
    }

    public int round() {
        return round;
    }

    public int rounds() {
        return rounds;
    }

    public int countdown() {
        return countdown;
    }

    public int minPlayers() {
        return Math.max(1, plugin.getConfig().getInt("min-players", 2));
    }

    public int maxPlayers() {
        return Math.min(PlayerColor.values().length, plugin.getConfig().getInt("max-players", 8));
    }

    public boolean joinable() {
        return state.lobby() && players.size() < maxPlayers();
    }

    public Location waitingSpawn() {
        return plugin.world().waitingSpawn(id);
    }

    /** Letzte Runden: blaue/rote Felder doppelt */
    public boolean finalRounds() {
        return race == null && !state.lobby() && rounds > 0 && round > rounds - plugin.getConfig().getInt("final-rounds", 5);
    }

    /** Musik nur auf dem Brett (nicht in Minigames, Start-Animation oder Siegerehrung) */
    public boolean musicTime() {
        return state == GameState.BOARD && minigame == null && board != null && intro == null;
    }

    public OrderRoll intro() {
        return intro;
    }

    public Turn turn() {
        return turn;
    }

    public GamePlayer currentTurnPlayer() {
        return turn == null ? null : turn.player();
    }

    public MinigameRunner minigame() {
        return minigame;
    }

    /** Läuft gerade ein Minigame/Duell mit diesem Spieler? */
    public MinigameRunner runnerOf(Player p) {
        return minigame != null && minigame.contains(p) ? minigame : null;
    }

    /** Mitspieler (ohne Bots, ohne Zuschauer) */
    public List<Player> online() {
        List<Player> l = new ArrayList<>();
        for (GamePlayer gp : players.values()) {
            Player p = gp.player();
            if (p != null) l.add(p);
        }
        return l;
    }

    /** Mitspieler + Zuschauer – für Nachrichten, Seitenleiste, Titel */
    public List<Player> audience() {
        List<Player> l = online();
        for (UUID u : spectators) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) l.add(p);
        }
        return l;
    }

    public void broadcast(String text) {
        Msg.broadcast(audience(), text);
    }

    /** Platzierung: Sterne, dann Münzen */
    public List<GamePlayer> ranking() {
        List<GamePlayer> l = new ArrayList<>(players.values());
        if (partners()) {
            // Teams nach Gesamtwert, Partner direkt hintereinander
            Comparator<GamePlayer> single = race != null
                    ? Comparator.comparingInt((GamePlayer g) -> g.finishPlace == 0 ? Integer.MAX_VALUE : g.finishPlace).thenComparingInt(g -> race.remaining(g))
                    : Comparator.comparingInt((GamePlayer g) -> -g.stars).thenComparingInt(g -> -g.coins);
            Comparator<GamePlayer> team = race != null
                    ? Comparator.comparingInt((GamePlayer g) -> Math.min(teamFinish(g), teamFinish(partnerOf(g)))).thenComparingInt(g -> Math.min(race.remaining(g), partnerOf(g) == null ? 999 : race.remaining(partnerOf(g))))
                    : Comparator.comparingInt((GamePlayer g) -> -(g.stars + (partnerOf(g) == null ? 0 : partnerOf(g).stars)))
                    .thenComparingInt(g -> -(g.coins + (partnerOf(g) == null ? 0 : partnerOf(g).coins)));
            l.sort(team.thenComparing(g -> (g.partner == null ? g.id : (g.id.compareTo(g.partner) < 0 ? g.id : g.partner)).toString()).thenComparing(single));
            return l;
        }
        if (race != null) {
            l.sort(Comparator.comparingInt((GamePlayer g) -> g.finishPlace == 0 ? Integer.MAX_VALUE : g.finishPlace)
                    .thenComparingInt(g -> race.remaining(g)).thenComparingInt(g -> -g.minigameWins));
            return l;
        }
        l.sort(Comparator.comparingInt((GamePlayer g) -> -g.stars).thenComparingInt(g -> -g.coins));
        return l;
    }

    public Random random() {
        return random;
    }

    // ── Lebenszyklus ─────────────────────────────────────────────

    public void init() {
        plugin.world().buildWaitingArea(id);
        Location o = plugin.world().boardOrigin(id);
        Board.wipeEntities(o.getWorld(), o.getBlockX(), o.getBlockZ());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(lobbyBar);
        if (hint != null) hint.remove();
        if (intro != null) intro.cancel();
        if (podium != null) podium.clear();
        if (task != null) task.cancel();
        if (turn != null) turn.abort();
        if (minigame != null) minigame.abort();
        if (board != null) board.clear();
        removeBots();
    }

    private void tick() {
        ticks++;
        if (board != null && (state == GameState.BOARD || state == GameState.ENDING) && ticks % 2 == 0) board.tick(ticks);
        if (turn != null) turn.tick();
        if (intro != null) intro.tick();
        if (ticks % 20 == 0) {
            if (intro != null) intro.second();
            second();
        }
    }

    private boolean canStart() {
        int humans = humans();
        if (humans >= minPlayers()) return true;
        return humans >= 1 && plugin.getConfig().getBoolean("bots.enabled", true) && plugin.getConfig().getBoolean("bots.solo-start", true);
    }

    private void second() {
        switch (state) {
            case WAITING -> {
                if (canStart()) {
                    state = GameState.COUNTDOWN;
                    countdown = humans() >= minPlayers() ? plugin.getConfig().getInt("countdown", 45)
                            : plugin.getConfig().getInt("bots.solo-countdown", 30);
                }
            }
            case COUNTDOWN -> {
                if (!canStart()) {
                    state = GameState.WAITING;
                    broadcast("<bad>Zu wenige Spieler – Countdown abgebrochen.");
                    for (Player p : online()) p.setLevel(0);
                    break;
                }
                int full = plugin.getConfig().getInt("countdown-full", 10);
                if (players.size() >= maxPlayers() && countdown > full) countdown = full;
                countdown--;
                for (Player p : online()) {
                    p.setLevel(countdown);
                    if (countdown <= 5 || countdown == 10 || countdown == 30) {
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, countdown <= 5 ? 1.4f : 1f);
                        if (countdown <= 5 && countdown > 0) Msg.title(p, "<acc><b>" + countdown, "<mut>Das Spiel startet …", 20);
                    }
                }
                if (countdown <= 0) startGame();
            }
            case BOARD -> {
                if (turn != null) turn.second();
            }
            default -> {
            }
        }
        lobbyExtras();
        hud.sidebarAll();
    }

    // ── Join / Quit ──────────────────────────────────────────────

    void join(Player p) {
        spectators.remove(p.getUniqueId());
        GamePlayer gp = new GamePlayer(p);
        gp.color = freeColor(plugin.profiles().favoriteColor(p.getUniqueId()));
        players.put(p.getUniqueId(), gp);
        Hud.reset(p, GameMode.ADVENTURE);
        p.teleport(waitingSpawn());
        hud.waitingHotbar(p, gp);
        hud.dress(p, gp);
        broadcast(gp.tagName() + " <mut>ist beigetreten <dim>(" + humans() + "/" + maxPlayers() + ")");
        if (p.hasPermission("marioparty.vipstart") && state == GameState.COUNTDOWN && countdown > 10) countdown = 10;
        Msg.title(p, Msg.LOGO, "<mut>Würfeln · Sterne sammeln · Minigames", 50);
        if (plugin.games().all().size() > 1) Msg.send(p, "<mut>Du bist in <txt>Spiel #" + (id + 1) + "<mut>. Wechseln: <txt>/mp join <nr>");
        hud.sidebarAll();
        plugin.tab().update(p);
    }

    void spectate(Player p) {
        players.remove(p.getUniqueId());
        spectators.add(p.getUniqueId());
        Hud.reset(p, GameMode.SPECTATOR);
        Location at = board != null ? board.field(board.start()).stand().add(8, 14, 6) : waitingSpawn();
        p.teleport(at);
        Msg.send(p, "<mut>Spiel <txt>#" + (id + 1) + "<mut> läuft schon – du schaust zu. Die Kamera folgt dem Spieler am Zug "
                + "<dim>(Shift = frei fliegen)<mut>.");
        GamePlayer cur = currentTurnPlayer();
        if (cur != null && cur.entity() != null) p.setSpectatorTarget(cur.entity());
        hud.sidebar(p);
    }

    /** Kamera der Zuschauer auf den Spieler am Zug */
    void cameraFollow(GamePlayer gp) {
        Entity target = gp.entity();
        if (target == null) return;
        for (UUID u : spectators) {
            Player s = Bukkit.getPlayer(u);
            if (s != null && s.getGameMode() == GameMode.SPECTATOR && plugin.profiles().cameraFollow(u)) s.setSpectatorTarget(target);
        }
    }

    private boolean leaving;

    /** Freiwillig verlassen (Spielwechsel) – kein Reconnect-Platzhalter */
    public void leave(Player p) {
        leaving = true;
        try {
            handleQuit(p);
        } finally {
            leaving = false;
        }
    }

    public void handleQuit(Player p) {
        if (spectators.remove(p.getUniqueId())) {
            Sidebar.remove(p);
            return;
        }
        GamePlayer existing = players.get(p.getUniqueId());
        if (existing != null && !leaving && !state.lobby() && state != GameState.ENDING && state != GameState.BUILDING && board != null
                && plugin.getConfig().getBoolean("reconnect.enabled", true) && humans() > 1) {
            goAway(p, existing);
            return;
        }
        GamePlayer gp = players.remove(p.getUniqueId());
        p.hideBossBar(lobbyBar);
        if (state.lobby()) mgVotes.remove(p.getUniqueId());
        boardVotes.remove(p.getUniqueId());
        roundVotes.remove(p.getUniqueId());
        if (gp == null) return;
        Sidebar.remove(p);
        if (intro != null) intro.remove(gp.id);
        int idx = order.indexOf(gp.id);
        order.remove(gp.id);
        if (idx >= 0 && idx < turnIndex) turnIndex--;
        if (state.lobby()) {
            broadcast(gp.tagName() + " <mut>hat das Spiel verlassen <dim>(" + humans() + "/" + maxPlayers() + ")");
            return;
        }
        broadcast(gp.tagName() + " <mut>hat das Spiel verlassen.");
        if (minigame != null) minigame.quit(p);
        if (state == GameState.ENDING) return;
        boolean onlyBots = humans() == 0;
        if (onlyBots || players.size() < Math.min(2, minPlayers())) {
            broadcast("<bad>Zu wenige Spieler – das Spiel endet.");
            if (turn != null) {
                turn.abort();
                turn = null;
            }
            if (minigame != null) minigame.abort();
            minigame = null;
            if (onlyBots) reset();
            else endGame();
            return;
        }
        if (turn != null && turn.player() == gp) {
            turn.abort();
            turn = null;
            nextTurnLater(20);
        }
    }

    // ── Reconnect ────────────────────────────────────────────────

    /** Spieler fliegt raus: ein Bot spielt für ihn weiter, bis er zurückkommt */
    private void goAway(Player p, GamePlayer gp) {
        Sidebar.remove(p);
        if (minigame != null) minigame.quit(p);
        gp.bot = true;
        gp.away = true;
        gp.betOn = null;
        away.add(gp.id);
        if (gp.body == null || !gp.body.isValid()) spawnBotBody(gp);
        broadcast(gp.tagName() + " <mut>hat die Verbindung verloren – <txt>ein Bot spielt weiter<mut>, bis er zurück ist.");
        if (turn != null && turn.player() == gp) {
            turn.abort();
            turn = null;
            nextTurnLater(20);
        }
        hud.sidebarAll();
    }

    public boolean isAway(java.util.UUID id) {
        return away.contains(id);
    }

    /** Zurück ins laufende Spiel */
    public boolean rejoin(Player p) {
        GamePlayer gp = players.get(p.getUniqueId());
        if (gp == null || !away.remove(p.getUniqueId())) return false;
        gp.bot = false;
        gp.away = false;
        if (gp.body != null) gp.body.remove();
        gp.body = null;
        Hud.reset(p, GameMode.ADVENTURE);
        hud.dress(p, gp);
        if (board != null) {
            p.teleport(state == GameState.ENDING ? board.field(board.start()).stand().add(0, plugin.getConfig().getInt("podium.height", 24) + 1, 8)
                    : standLocation(gp));
            if (state == GameState.BOARD) hud.boardHotbar(p, gp);
        } else p.teleport(waitingSpawn());
        Msg.title(p, "<ok><b>Willkommen zurück!", "<mut>Du spielst wieder selbst.", 50);
        broadcast(gp.tagName() + " <mut>ist wieder da und übernimmt vom Bot.");
        if (state == GameState.MINIGAME) Msg.send(p, "<mut>Das laufende Minigame schaust du aus – danach geht's normal weiter.");
        plugin.music().play(this, p);
        hud.sidebarAll();
        plugin.tab().update(p);
        return true;
    }

    // ── Wartebereich ─────────────────────────────────────────────

    public PlayerColor freeColor(PlayerColor wanted) {
        Set<PlayerColor> used = new HashSet<>();
        for (GamePlayer gp : players.values()) if (gp.color != null) used.add(gp.color);
        if (wanted != null && !used.contains(wanted)) return wanted;
        for (PlayerColor c : PlayerColor.values()) if (!used.contains(c)) return c;
        return PlayerColor.ROT;
    }

    public void voteBoard(Player p, BoardDef map) {
        boardVotes.put(p.getUniqueId(), map.id());
        Msg.send(p, "<mut>Du stimmst für " + map.color() + map.display() + "<mut>.");
        hud.sidebarAll();
    }

    public void voteRounds(Player p, int n) {
        roundVotes.put(p.getUniqueId(), n);
        Msg.send(p, "<mut>Du stimmst für <txt>" + n + " Runden<mut>.");
        hud.sidebarAll();
    }

    public int votes(BoardDef m) {
        int n = 0;
        for (String v : boardVotes.values()) if (v.equals(m.id())) n++;
        return n;
    }

    public int votes(int r) {
        int n = 0;
        for (int v : roundVotes.values()) if (v == r) n++;
        return n;
    }

    public BoardDef leadingBoard() {
        List<BoardDef> choices = plugin.boards().choices(id);
        BoardDef best = choices.get(0);
        for (BoardDef m : choices) if (votes(m) > votes(best)) best = m;
        return best;
    }

    // ── Partner-Modus ────────────────────────────────────────────

    private boolean partnerMode;
    private final Set<UUID> partnerVotes = new HashSet<>();

    public boolean partners() {
        return partnerMode;
    }

    public GamePlayer partnerOf(GamePlayer g) {
        return g == null || g.partner == null ? null : players.get(g.partner);
    }

    private int teamFinish(GamePlayer g) {
        return g == null || g.finishPlace == 0 ? Integer.MAX_VALUE : g.finishPlace;
    }

    public int partnerVotes() {
        return partnerVotes.size();
    }

    public boolean partnerVoted(Player p) {
        return partnerVotes.contains(p.getUniqueId());
    }

    public void togglePartnerVote(Player p) {
        if (!partnerVotes.remove(p.getUniqueId())) partnerVotes.add(p.getUniqueId());
    }

    /** Beim Start: bei Mehrheit (oder immer per Config) Zweierteams bilden */
    private void setupPartners() {
        var c = plugin.getConfig();
        partnerMode = false;
        for (GamePlayer gp : players.values()) gp.partner = null;
        boolean wanted = c.getBoolean("partner-mode.always", false)
                || c.getBoolean("partner-mode.enabled", true) && humans() > 0 && partnerVotes.size() * 2 > humans();
        partnerVotes.clear();
        if (!wanted || players.size() < 4 || players.size() % 2 != 0) return;
        List<GamePlayer> list = new ArrayList<>(players.values());
        Collections.shuffle(list, random);
        // echte Spieler zuerst mit echten Spielern
        list.sort(Comparator.comparing((GamePlayer g) -> g.bot));
        StringBuilder sb = new StringBuilder("<#E879F9><b>Partner-Modus!</b> <mut>Teams:");
        for (int i = 0; i + 1 < list.size(); i += 2) {
            GamePlayer a = list.get(i), b = list.get(i + 1);
            a.partner = b.id;
            b.partner = a.id;
            sb.append("\n <dim>• ").append(a.tagName()).append(" <dim>& ").append(b.tagName());
        }
        partnerMode = true;
        broadcast(sb.toString());
    }

    // ── Anti-AFK ─────────────────────────────────────────────────

    /** Nach zu vielen verpassten Würfen: Bot übernimmt, bis der Spieler sich bewegt */
    void markAfk(GamePlayer gp) {
        Player p = gp.player();
        if (p == null || gp.afk || !plugin.getConfig().getBoolean("anti-afk.enabled", true)) return;
        gp.afk = true;
        gp.bot = true;
        p.setGameMode(GameMode.SPECTATOR);
        spawnBotBody(gp);
        Msg.title(p, "<bad><b>AFK", "<mut>Ein Bot spielt für dich – beweg dich, um zurückzukommen", 80);
        broadcast(gp.tagName() + " <mut>ist AFK – <txt>ein Bot übernimmt<mut>.");
        hud.sidebarAll();
    }

    /** AFK-Spieler bewegt sich → übernimmt wieder */
    public boolean wakeAfk(Player p) {
        GamePlayer gp = players.get(p.getUniqueId());
        if (gp == null || !gp.afk) return false;
        if (turn != null && turn.player() == gp) return false; // erst nach dem Bot-Zug
        gp.afk = false;
        gp.bot = false;
        gp.afkTurns = 0;
        if (gp.body != null) gp.body.remove();
        gp.body = null;
        Hud.reset(p, GameMode.ADVENTURE);
        hud.dress(p, gp);
        if (board != null && state != GameState.ENDING) {
            p.teleport(standLocation(gp));
            if (state == GameState.BOARD) hud.boardHotbar(p, gp);
        }
        Msg.title(p, "<ok><b>Willkommen zurück!", "", 30);
        broadcast(gp.tagName() + " <mut>ist wieder da.");
        hud.sidebarAll();
        return true;
    }

    // ── Emotes ───────────────────────────────────────────────────

    public static final String[] EMOTES = {"<acc>GG!", "<#FDE047>😂", "<bad>😡", "<#60A5FA>😢", "<ok>👍", "<#E879F9>❤", "<txt>Glück gehabt!", "<#F97316>Na warte!"};

    public void emote(Player p, int i) {
        GamePlayer gp = player(p);
        if (gp == null || i < 0 || i >= EMOTES.length) return;
        if (gp.emoteCooldown > ticks) {
            Msg.bar(p, "<mut>Kurz warten …");
            return;
        }
        gp.emoteCooldown = ticks + 80;
        Location at = gp.location();
        if (at == null) return;
        var d = at.getWorld().spawn(at.clone().add(0, 3.3, 0), org.bukkit.entity.TextDisplay.class, t -> {
            t.text(Msg.mm(EMOTES[i]));
            t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            t.setBackgroundColor(org.bukkit.Color.fromARGB(120, 0, 0, 0));
            t.setPersistent(false);
            t.addScoreboardTag(de.crafterteam.marioparty.board.Board.TAG);
            t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                    new org.joml.Vector3f(1.8f), new org.joml.AxisAngle4f()));
        });
        Bukkit.getScheduler().runTaskLater(plugin, d::remove, 60L);
        for (Player o : audience()) o.playSound(at, Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.6f);
    }

    public boolean leadingIsRace() {
        return Race.enabledFor(plugin, leadingBoard());
    }

    /** Feldanzahl des führenden Bretts (für das Scoreboard) */
    public String leadingFields() {
        BoardDef b = leadingBoard();
        var cb = b.custom() ? plugin.boards().custom(b.id()) : null;
        if (cb != null) return String.valueOf(cb.nodes.size());
        if (b instanceof de.crafterteam.marioparty.board.BoardMap m) {
            int n = 0;
            for (String row : m.grid) for (char ch : row.toCharArray()) if (ch == '#' || ch == 'S' || ch == 'o') n++;
            return String.valueOf(n);
        }
        return "?";
    }

    // ── Minispielabstimmung ──────────────────────────────────────

    private final Map<UUID, Set<MinigameType>> mgVotes = new HashMap<>();

    public int mgVotes(MinigameType t) {
        int n = 0;
        for (Set<MinigameType> s : mgVotes.values()) if (s.contains(t)) n++;
        return n;
    }

    public boolean mgVoted(Player p, MinigameType t) {
        return mgVotes.getOrDefault(p.getUniqueId(), Set.of()).contains(t);
    }

    /** Stimme an/aus. @return false, wenn schon das Maximum vergeben ist */
    public boolean toggleMgVote(Player p, MinigameType t) {
        Set<MinigameType> s = mgVotes.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());
        if (s.remove(t)) return true;
        if (s.size() >= plugin.getConfig().getInt("minigame-vote.max-votes", 3)) return false;
        s.add(t);
        return true;
    }

    /** Die meistgewählten Minigames (für die Auswahl im Spiel) */
    public List<MinigameType> topMinigames() {
        List<MinigameType> l = new ArrayList<>();
        for (MinigameType t : MinigameType.values()) if (t != MinigameType.BOSS && mgVotes(t) > 0) l.add(t);
        l.sort((a, b) -> Integer.compare(mgVotes(b), mgVotes(a)));
        return l.subList(0, Math.min(plugin.getConfig().getInt("minigame-vote.pool", 5), l.size()));
    }

    // ── Hinweis-Hologramm & Countdown-Leiste im Wartebereich ─────

    private org.bukkit.entity.TextDisplay hint;
    private int hintIndex;
    private final net.kyori.adventure.bossbar.BossBar lobbyBar = net.kyori.adventure.bossbar.BossBar.bossBar(Msg.mm(""), 1f,
            net.kyori.adventure.bossbar.BossBar.Color.PURPLE, net.kyori.adventure.bossbar.BossBar.Overlay.PROGRESS);

    private void lobbyExtras() {
        List<Player> on = online();
        if (state.lobby()) {
            String text;
            float prog;
            if (state == GameState.COUNTDOWN) {
                int m = countdown / 60, s = countdown % 60;
                text = "<txt>Das Spiel startet in " + (m > 0 ? m + (m == 1 ? " Minute " : " Minuten ") : "") + s + (s == 1 ? " Sekunde" : " Sekunden");
                prog = Math.max(0f, Math.min(1f, countdown / (float) Math.max(1, plugin.getConfig().getInt("countdown", 45))));
            } else {
                text = "<txt>Warte auf Spieler <dim>(" + humans() + "/" + minPlayers() + ")";
                prog = Math.min(1f, humans() / (float) Math.max(1, minPlayers()));
            }
            lobbyBar.name(Msg.mm(text));
            lobbyBar.progress(prog);
            for (Player p : on) p.showBossBar(lobbyBar);
        } else for (Player p : on) p.hideBossBar(lobbyBar);
        // Hinweis-Text (wechselt alle 8 Sekunden)
        if (!plugin.getConfig().getBoolean("lobby-hints.enabled", true)) return;
        List<String> hints = plugin.getConfig().getStringList("lobby-hints.lines");
        if (hints.isEmpty()) return;
        Location base = waitingSpawn();
        if (base == null || base.getWorld() == null) return;
        // Teilen sich mehrere Spiele denselben Wartebereich, zeigt nur das erste den Hinweis (sonst überlappen die Texte)
        for (Game other : plugin.games().all()) {
            if (other == this) break;
            Location ob = other.waitingSpawn();
            if (ob != null && ob.getWorld() == base.getWorld() && ob.distanceSquared(base) < 25) {
                if (hint != null) hint.remove();
                hint = null;
                return;
            }
        }
        boolean fresh = hint == null || !hint.isValid();
        if (fresh) {
            Location at = base.clone().add(base.getDirection().setY(0).normalize().multiply(plugin.getConfig().getDouble("lobby-hints.distance", 6)))
                    .add(0, plugin.getConfig().getDouble("lobby-hints.height", 3), 0);
            // alte Hinweis-Texte (z. B. nach /mp reload) entfernen
            String tag = "mp_hint_" + id;
            for (var en : at.getWorld().getNearbyEntities(at, 4, 4, 4))
                if (en.getScoreboardTags().stream().anyMatch(s -> s.startsWith("mp_hint_"))) en.remove();
            hint = at.getWorld().spawn(at, org.bukkit.entity.TextDisplay.class, t -> {
                t.addScoreboardTag(tag);
                t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                t.setPersistent(false);
                t.setShadowed(true);
                t.setLineWidth(260);
                t.setBackgroundColor(org.bukkit.Color.fromARGB(90, 0, 0, 0));
                t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                        new org.joml.Vector3f(1.6f), new org.joml.AxisAngle4f()));
            });
        }
        if (fresh || ticks % 160 < 20) {
            hint.text(Msg.mm("<#FDE047><b>HINWEIS</b>\n<txt>" + hints.get(hintIndex++ % hints.size())));
        }
    }

    public int leadingRounds() {
        int best = plugin.getConfig().getInt("default-rounds", 10);
        for (int r : plugin.getConfig().getIntegerList("rounds-options")) if (votes(r) > votes(best)) best = r;
        return best;
    }

    /** Admin: sofort starten */
    public boolean forceStart() {
        if (!state.lobby() || humans() == 0) return false;
        startGame();
        return true;
    }

    // ── Bots ─────────────────────────────────────────────────────

    private void addBots() {
        if (!plugin.getConfig().getBoolean("bots.enabled", true)) return;
        int target = Math.min(maxPlayers(), Math.max(plugin.getConfig().getInt("bots.fill-to", 4), Math.min(2, maxPlayers())));
        List<String> names = new ArrayList<>(plugin.getConfig().getStringList("bots.names"));
        if (names.isEmpty()) names.addAll(List.of(BOT_NAMES));
        Collections.shuffle(names, random);
        int i = 0;
        while (players.size() < target) {
            GamePlayer bot = new GamePlayer(names.get(i++ % names.size()));
            bot.color = freeColor(null);
            players.put(bot.id, bot);
        }
    }

    private void spawnBotBody(GamePlayer bot) {
        Location at = standLocation(bot);
        bot.body = board.track(at.getWorld().spawn(at, ArmorStand.class, a -> {
            a.setBasePlate(false);
            a.setArms(true);
            a.setInvulnerable(true);
            a.setGravity(false);
            a.setPersistent(false);
            a.customName(Msg.mm(bot.color.tag() + "<b>" + bot.name + (bot.away ? " <dim>[offline]" : " <dim>[Bot]")));
            a.setCustomNameVisible(true);
            for (EquipmentSlot slot : EquipmentSlot.values()) a.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
            a.getEquipment().setHelmet(dyed(Material.LEATHER_HELMET, bot.color));
            a.getEquipment().setChestplate(dyed(Material.LEATHER_CHESTPLATE, bot.color));
            a.getEquipment().setLeggings(dyed(Material.LEATHER_LEGGINGS, bot.color));
            a.getEquipment().setBoots(dyed(Material.LEATHER_BOOTS, bot.color));
        }));
    }

    private static ItemStack dyed(Material m, PlayerColor c) {
        ItemStack it = new ItemStack(m);
        if (it.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(c.color());
            it.setItemMeta(meta);
        }
        return it;
    }

    private void removeBots() {
        players.values().removeIf(gp -> {
            if (!gp.bot) return false;
            if (gp.body != null) gp.body.remove();
            return true;
        });
    }

    // ── Spielstart ───────────────────────────────────────────────

    private List<MinigameType> votedPool = List.of();

    private void startGame() {
        state = GameState.BUILDING;
        setupPartners();
        votedPool = new ArrayList<>(topMinigames());
        if (!votedPool.isEmpty()) {
            StringBuilder sb = new StringBuilder("<acc>Gewählte Minigames: ");
            for (int i = 0; i < votedPool.size(); i++) sb.append(i == 0 ? "<txt>" : "<dim>, <txt>").append(votedPool.get(i).display);
            broadcast(sb.toString());
        }
        BoardDef map = leadingBoard();
        if (boardVotes.isEmpty()) {
            List<BoardDef> choices = plugin.boards().choices(id);
            map = choices.get(random.nextInt(choices.size()));
        }
        plugin.boards().lock(map, id);
        for (Player p : online()) p.hideBossBar(lobbyBar);
        rounds = Race.enabledFor(plugin, map) ? Math.max(30, plugin.getConfig().getInt("race.max-rounds", 60)) : leadingRounds();
        round = 0;
        addBots();
        board = new Board(plugin, map, random.nextLong(), plugin.world().boardOrigin(id));
        for (Player p : online()) {
            p.setLevel(0);
            Msg.title(p, map.color() + "<b>" + map.display(), "<mut>Das Brett wird aufgebaut …", 60);
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
        }
        board.build(this::beginBoard);
    }

    private void beginBoard() {
        if (state != GameState.BUILDING) return;
        state = GameState.BOARD;
        order.clear();
        int start = plugin.getConfig().getInt("start-coins", 10);
        for (GamePlayer gp : players.values()) {
            gp.field = board.start();
            gp.prevField = -1;
            gp.coins = start;
            gp.stars = 0;
            Player p = gp.player();
            if (p != null) Hud.reset(p, GameMode.ADVENTURE);
        }
        int s0 = board.start();
        race = null;
        if (Race.enabledFor(plugin, board.def())) {
            race = new Race(plugin, this);
            race.setup();
            for (GamePlayer gp : players.values()) {
                gp.finishPlace = 0;
                gp.bonusDice.clear();
            }
        } else board.placeStar(Set.of(s0, board.next(s0), board.advance(s0, 2), board.advance(s0, 3)));
        hud.sidebarAll();
        if (!plugin.getConfig().getBoolean("order-roll", true)) {
            List<UUID> shuffled = new ArrayList<>(players.keySet());
            Collections.shuffle(shuffled, random);
            for (UUID u : shuffled) {
                GamePlayer gp = players.get(u);
                if (gp.bot) spawnBotBody(gp);
                else if (gp.player() != null) {
                    gp.player().teleport(standLocation(gp));
                    hud.boardHotbar(gp.player(), gp);
                }
            }
            boardReady(shuffled);
            return;
        }
        intro = new OrderRoll(plugin, this, () -> {
            List<UUID> o = new ArrayList<>(intro.order());
            intro = null;
            boardReady(o);
        });
        intro.start();
    }

    /** Bot erscheint auf dem Brett (für die Start-Animation) */
    void spawnBodyOnBoard(GamePlayer gp) {
        if (gp.body == null || !gp.body.isValid()) spawnBotBody(gp);
    }

    private void boardReady(List<UUID> rolled) {
        if (state != GameState.BOARD) return;
        order.clear();
        for (UUID u : rolled) if (players.containsKey(u)) order.add(u);
        for (UUID u : players.keySet()) if (!order.contains(u)) order.add(u);
        for (GamePlayer gp : players.values()) {
            if (gp.bot) spawnBodyOnBoard(gp);
            else if (gp.player() != null && (gp.player().getWorld() != board.field(gp.field).stand().getWorld()
                    || gp.player().getLocation().distanceSquared(board.field(gp.field).stand()) > 20 * 20)) {
                gp.player().teleport(standLocation(gp));
                hud.boardHotbar(gp.player(), gp);
            }
        }
        if (!plugin.getConfig().getBoolean("order-roll", true)) {
            StringBuilder sb = new StringBuilder("<mut>Reihenfolge: ");
            for (int i = 0; i < order.size(); i++)
                sb.append(i == 0 ? "" : "<dim>, ").append(players.get(order.get(i)).tagName());
            broadcast(sb.toString());
        }
        if (race != null)
            broadcast("<mut>Das Ziel ist <txt>" + race.length() + " Felder<mut> entfernt. Wer zuerst dort ist, gewinnt!");
        else broadcast("<mut>Spielt <txt>" + rounds + " Runden<mut>. Wer am Ende die meisten <star>★ Sterne<mut> hat, gewinnt!");
        for (Player p : audience()) {
            Msg.title(p, Msg.LOGO, board.color() + board.display() + " <dim>· <txt>"
                    + (race != null ? race.length() + " Felder bis zum Ziel" : rounds + " Runden"), 60);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
        }
        Bukkit.getScheduler().runTaskLater(plugin, this::startRound, 80L);
        hud.sidebarAll();
    }

    /** Stehposition: mehrere Spieler auf einem Feld leicht versetzt */
    public Location standLocation(GamePlayer gp) {
        Field f = board.field(gp.field);
        int same = 0, mine = 0;
        for (GamePlayer o : players.values()) {
            if (o.field != gp.field) continue;
            if (o == gp) mine = same;
            same++;
        }
        Location l = f.stand();
        if (same > 1) {
            double a = Math.PI * 2 * mine / same;
            l.add(Math.cos(a) * 0.8, 0, Math.sin(a) * 0.8);
        }
        Field next = board.field(board.next(gp.field));
        l.setDirection(next.stand().toVector().subtract(f.stand().toVector()));
        l.setPitch(gp.bot ? 0 : 10);
        return l;
    }

    // ── Runden & Züge ────────────────────────────────────────────

    private void startRound() {
        if (state != GameState.BOARD) return;
        round++;
        if (round > rounds || race != null && race.over()) {
            endGame();
            return;
        }
        turnIndex = 0;
        mods = new RoundMods();
        boolean finale = race == null && round == rounds - plugin.getConfig().getInt("final-rounds", 5) + 1 && rounds > 5;
        for (Player p : audience()) {
            if (finale) {
                Msg.title(p, "<bad><b>ENDSPURT!", "<mut>Blaue & rote Felder zählen jetzt doppelt", 60);
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.6f);
            } else if (race != null) {
                GamePlayer lead = ranking().isEmpty() ? null : ranking().get(0);
                Msg.title(p, "<acc><b>Alle würfeln!", lead == null ? "" : "<mut>Vorne: " + lead.tagName() + " <dim>· <txt>noch "
                        + race.remaining(lead) + " Felder", 40);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
            } else {
                Msg.title(p, "<acc><b>Runde " + round, "<mut>von " + rounds, 40);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (state != GameState.BOARD) return;
            if (!Specials.boardEvent(plugin, this, () -> nextTurnLater(10))) nextTurnLater(10);
        }, 45L);
    }

    private void nextTurnLater(long delay) {
        Bukkit.getScheduler().runTaskLater(plugin, this::nextTurn, delay);
    }

    private void nextTurn() {
        if (state != GameState.BOARD || turn != null) return;
        if (race != null && race.over()) {
            endGame();
            return;
        }
        while (turnIndex < order.size()) {
            GamePlayer gp = players.get(order.get(turnIndex++));
            if (gp == null || !gp.present() || gp.finishPlace > 0) continue;
            turn = new Turn(plugin, this, gp);
            turn.start();
            return;
        }
        startMinigame();
    }

    /** Vom Zug aufgerufen, wenn er fertig ist. */
    void turnFinished() {
        turn = null;
        hud.sidebarAll();
        nextTurnLater(30);
    }

    // ── Münzen & Sterne ──────────────────────────────────────────

    /** Münzen ändern (nie unter 0). @return tatsächliche Änderung */
    public int addCoins(GamePlayer gp, int delta) {
        int before = gp.coins;
        gp.coins = Math.max(0, gp.coins + delta);
        gp.maxCoins = Math.max(gp.maxCoins, gp.coins);
        int diff = gp.coins - before;
        Location at = gp.location();
        Player p = gp.player();
        if (at != null && diff != 0 && state == GameState.BOARD && (p == null || runnerOf(p) == null)) {
            hud.floating(at.clone().add(0, 2.3, 0), (diff > 0 ? "<coin><b>+" : "<bad><b>") + diff + " ●", 30);
            for (Player o : audience())
                plugin.pack().playTo(o, at, diff > 0 ? "coin.gain" : "coin.lose",
                        diff > 0 ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.ENTITY_ITEM_BREAK, 0.7f, 1.2f);
        }
        hud.sidebarAll();
        return diff;
    }

    public void giveStar(GamePlayer gp, String why) {
        gp.stars++;
        for (Player o : audience()) {
            Msg.title(o, "<star><b>★ Stern!", gp.tagName() + " <mut>" + why, 50);
            plugin.pack().playTo(o, o.getLocation(), "star.get", Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1f);
        }
        Location at = gp.location();
        if (at != null) plugin.cosmetics().celebrate(gp, at);
        hud.sidebarAll();
    }

    public void firework(Location at, Color color) {
        at.getWorld().spawn(at.clone().add(0, 1, 0), Firework.class, f -> {
            FireworkMeta m = f.getFireworkMeta();
            m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR).withColor(color, Color.YELLOW).withFlicker().build());
            m.setPower(0);
            f.setFireworkMeta(m);
            f.addScoreboardTag(Board.TAG);
        });
    }

    /** Spieler auf ein Feld setzen (Teleport + alle anderen auf dem Feld neu verteilen). */
    public void placeOn(GamePlayer gp, int field) {
        int target = field >= 0 && field < board.size() ? field : Math.floorMod(field, board.size());
        if (target != gp.field) gp.prevField = -1;
        gp.field = target;
        for (GamePlayer o : players.values()) {
            if (o.field != gp.field) continue;
            Player p = o.player();
            if (p != null && runnerOf(p) != null) continue;
            if (turn != null && turn.player() == o && o != gp) continue;
            o.teleport(standLocation(o));
        }
    }

    // ── Minigames ────────────────────────────────────────────────

    private void startMinigame() {
        List<Player> list = online();
        var c = plugin.getConfig();
        boolean finale = round == rounds && c.getBoolean("boss-finale.enabled", true) && !list.isEmpty()
                && !c.getStringList("disabled-minigames").contains("boss");
        double r = random.nextDouble();
        boolean team = !finale && list.size() == 4 && r < (partners() ? c.getDouble("partner-mode.team-chance", 0.6) : c.getDouble("team-chance", 0.3));
        boolean ovt = !finale && !team && list.size() == 4 && r < c.getDouble("team-chance", 0.3) + c.getDouble("one-vs-three-chance", 0.2);
        MinigameType type = finale ? MinigameType.BOSS : ovt ? MinigameType.pickOneVsThree(plugin, recent, random)
                : MinigameType.pickPreferred(plugin, list.size(), team, recent, random, votedPool,
                c.getDouble("minigame-vote.pool-chance", 0.75));
        if (type == null && (team || ovt)) {
            team = false;
            ovt = false;
            type = MinigameType.pick(plugin, list.size(), false, false, recent, random);
        }
        if (type == null || list.isEmpty()) {
            if (!list.isEmpty()) broadcast("<mut>Kein passendes Minigame – weiter geht's!");
            startRoundLater();
            return;
        }
        recent.add(type);
        while (recent.size() > Math.min(5, MinigameType.values().length - 2)) recent.remove(0);
        state = GameState.MINIGAME;
        MinigameType t = type;
        boolean oneVsThree = ovt;
        minigame = new MinigameRunner(plugin, this, type, list, false, team, placements -> afterMinigame(t, placements));
        if (oneVsThree) {
            // der Letzte (oder ein Zufälliger) spielt allein
            List<GamePlayer> rank = ranking();
            UUID soloId = null;
            for (int i = rank.size() - 1; i >= 0 && soloId == null; i--) if (!rank.get(i).bot) soloId = rank.get(i).id;
            if (random.nextBoolean()) soloId = list.get(random.nextInt(list.size())).getUniqueId();
            minigame.oneVsThree(soloId);
        }
        if (partners() && team && !oneVsThree) {
            Map<UUID, Integer> teams = new HashMap<>();
            int teamNo = 0;
            for (Player p : list) {
                GamePlayer gp = player(p);
                if (gp == null || teams.containsKey(gp.id)) continue;
                teams.put(gp.id, teamNo);
                if (gp.partner != null) teams.put(gp.partner, teamNo);
                teamNo = 1 - teamNo;
            }
            minigame.fixedTeams(teams);
        }
        MinigameRunner run = minigame;
        roulette(type, () -> {
            if (minigame == run) run.start();
        });
    }

    /** Minigame-Roulette: Namen laufen durch und bleiben beim gewählten stehen */
    private void roulette(MinigameType chosen, Runnable then) {
        if (!plugin.getConfig().getBoolean("minigame-roulette", true) || chosen == MinigameType.BOSS) {
            then.run();
            return;
        }
        List<MinigameType> pool = new ArrayList<>();
        for (MinigameType t : MinigameType.values()) if (t != MinigameType.BOSS) pool.add(t);
        int steps = 18;
        long at = 0;
        for (int i = 0; i < steps; i++) {
            boolean last = i == steps - 1;
            MinigameType show = last ? chosen : pool.get(random.nextInt(pool.size()));
            at += i < 10 ? 2 : i < 14 ? 4 : 7;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player o : audience()) {
                    Msg.title(o, "<acc><b>Minigame-Roulette", (last ? "<ok><b>» " : "<txt>") + show.display + (last ? " «" : ""), last ? 30 : 8);
                    plugin.pack().playTo(o, o.getLocation(), last ? "minigame.pick" : "event.spin",
                            last ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, last ? 2f : 1.4f);
                }
            }, at);
        }
        Bukkit.getScheduler().runTaskLater(plugin, then, at + 30);
    }

    /** /mp test: Minigame direkt im Wartebereich starten */
    public boolean testMinigame(MinigameType type, List<Player> list) {
        if (minigame != null || !state.lobby()) return false;
        GameState before = state;
        minigame = new MinigameRunner(plugin, this, type, list, false, false, placements -> {
            minigame = null;
            state = before;
            for (Player p : list) {
                if (!p.isOnline()) continue;
                GamePlayer gp = player(p);
                Hud.reset(p, GameMode.ADVENTURE);
                p.teleport(waitingSpawn());
                hud.waitingHotbar(p, gp);
                hud.dress(p, gp);
            }
        });
        state = GameState.MINIGAME;
        minigame.start();
        return true;
    }

    private void afterMinigame(MinigameType type, List<List<UUID>> humanPlacements) {
        minigame = null;
        if (state == GameState.ENDING) return;
        state = GameState.BOARD;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (List<UUID> group : humanPlacements)
                for (UUID u : group) {
                    Player p = Bukkit.getPlayer(u);
                    if (p != null && player(p) != null) plugin.ratings().ask(p, type);
                }
        }, 60L);
        // Bots ohne echte Teilnahme zufällig einsortieren
        List<List<UUID>> placements = new ArrayList<>(humanPlacements);
        for (GamePlayer gp : players.values())
            if (gp.bot) placements.add(random.nextInt(placements.size() + 1), new ArrayList<>(List.of(gp.id)));
        if (race != null) {
            race.minigameRewards(placements);
            for (GamePlayer gp : players.values()) {
                gp.betOn = null;
                if (!placements.isEmpty() && placements.get(0).contains(gp.id)) gp.minigameWins++;
                Player p = gp.player();
                if (p == null) continue;
                Hud.reset(p, GameMode.ADVENTURE);
                p.teleport(standLocation(gp));
                hud.boardHotbar(p, gp);
            }
            hud.sidebarAll();
            startRoundLater();
            return;
        }
        List<Integer> rewards = plugin.getConfig().getIntegerList("minigame-rewards");
        int place = 0;
        StringBuilder sb = new StringBuilder("<acc><b>" + type.display + "</b> <dim>– Ergebnis");
        for (List<UUID> group : placements) {
            int reward = place < rewards.size() ? rewards.get(place) : 0;
            for (UUID u : group) {
                GamePlayer gp = players.get(u);
                if (gp == null) continue;
                gp.coins += reward;
                gp.maxCoins = Math.max(gp.maxCoins, gp.coins);
                gp.minigameCoins += reward;
                if (place == 0) gp.minigameWins++;
                sb.append("\n <dim>").append(place + 1).append(". ").append(gp.tagName()).append(" <coin>+").append(reward).append(" ●");
            }
            place += group.size();
        }
        broadcast(sb.toString());
        settleBets(placements.isEmpty() ? List.of() : placements.get(0));
        for (GamePlayer gp : players.values()) {
            Player p = gp.player();
            if (p == null) continue;
            Hud.reset(p, GameMode.ADVENTURE);
            p.teleport(standLocation(gp));
            hud.boardHotbar(p, gp);
        }
        hud.sidebarAll();
        startRoundLater();
    }

    /** Wetten auswerten: richtig getippt → Einsatz × Multiplikator */
    private void settleBets(List<UUID> winners) {
        double mult = plugin.getConfig().getDouble("bets.multiplier", 3);
        for (GamePlayer gp : players.values()) {
            if (gp.betOn == null) continue;
            GamePlayer target = players.get(gp.betOn);
            if (winners.contains(gp.betOn) && winners.size() < players.size()) {
                int win = (int) Math.round(gp.betAmount * mult);
                gp.coins += win;
                gp.betsWon++;
                broadcast("<coin>Wette! " + gp.tagName() + " <mut>hat richtig auf " + (target == null ? "?" : target.tagName())
                        + " <mut>gesetzt: <coin>+" + win + " ●");
            } else {
                Player p = gp.player();
                if (p != null) Msg.send(p, "<mut>Deine Wette ist leider nicht aufgegangen.");
            }
            gp.betOn = null;
            gp.betAmount = 0;
        }
    }

    private void startRoundLater() {
        state = GameState.BOARD;
        Bukkit.getScheduler().runTaskLater(plugin, this::startRound, 60L);
    }

    /** Duell zweier Spieler (Duellfeld). Mit Bot: Münzwurf statt Minigame. done läuft danach im Hauptthread. */
    public void duel(GamePlayer a, GamePlayer b, Runnable done) {
        int stake = race != null ? 0 : Math.min(plugin.getConfig().getInt("duel-stake", 10), Math.min(a.coins, b.coins));
        a.coins -= stake;
        b.coins -= stake;
        int pot = stake * 2 + (stake == 0 ? 5 : 0);
        Player pa = a.player(), pb = b.player();
        MinigameType type = pa != null && pb != null ? MinigameType.pick(plugin, 2, true, false, recent, random) : null;
        broadcast("<#E879F9><b>⚔ Duell!</b> " + a.tagName() + " <mut>gegen " + b.tagName()
                + (race != null ? " <dim>· <mut>Preis: " + BonusDie.GOLD.display : " <dim>· <mut>Pott: <coin>" + pot + " ●")
                + "<dim> · <txt>" + (type == null ? "Münzwurf" : type.display));
        Consumer<GamePlayer> finish = winner -> {
            if (race != null) {
                if (winner != null) {
                    winner.duelsWon++;
                    race.giveDie(winner, BonusDie.GOLD);
                } else broadcast("<mut>Unentschieden – kein Preis.");
                hud.sidebarAll();
                Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
                return;
            }
            if (winner != null) {
                winner.duelsWon++;
                addCoins(winner, pot);
                broadcast(winner.tagName() + " <mut>gewinnt das Duell und bekommt <coin>" + pot + " ●<mut>!");
            } else {
                a.coins += stake;
                b.coins += stake;
                broadcast("<mut>Unentschieden – beide bekommen ihren Einsatz zurück.");
            }
            hud.sidebarAll();
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
        };
        if (type == null) {
            // Münzwurf mit kleiner Animation
            GamePlayer w = random.nextBoolean() ? a : b;
            for (int i = 0; i < 10; i++) {
                GamePlayer show = i == 9 ? w : (i % 2 == 0 ? a : b);
                boolean last = i == 9;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    for (Player o : audience()) {
                        Msg.title(o, "<#E879F9><b>⚔ Münzwurf", (last ? "<acc><b>" : "") + show.tagName(), last ? 40 : 6);
                        o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, last ? 2f : 1.2f);
                    }
                }, i * 4L + (i > 6 ? (i - 6) * 4L : 0));
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> finish.accept(w), 70L);
            return;
        }
        minigame = new MinigameRunner(plugin, this, type, List.of(pa, pb), true, false, placements -> {
            minigame = null;
            List<UUID> winners = placements.isEmpty() ? List.of() : placements.get(0);
            for (GamePlayer gp : List.of(a, b)) {
                Player p = gp.player();
                if (p == null) continue;
                Hud.reset(p, GameMode.ADVENTURE);
                p.teleport(standLocation(gp));
                hud.boardHotbar(p, gp);
            }
            finish.accept(winners.size() == 1 ? players.get(winners.get(0)) : null);
        });
        minigame.start();
    }

    // ── Spielende ────────────────────────────────────────────────

    private void endGame() {
        if (state == GameState.ENDING) return;
        state = GameState.ENDING;
        if (turn != null) {
            turn.abort();
            turn = null;
        }
        for (Player p : audience()) Msg.title(p, "<acc><b>Spielende!", race != null ? "<mut>Auf zur Siegerehrung …" : "<mut>Zeit für die Bonussterne …", 60);
        List<Runnable> steps = new ArrayList<>();
        if (race == null && plugin.getConfig().getBoolean("bonus-stars", true) && players.size() > 1) {
            steps.add(() -> bonus("Minigame-Star", "die meisten Münzen in Minigames", g -> g.minigameCoins));
            steps.add(() -> bonus("Lauf-Star", "die meisten gelaufenen Felder", g -> g.steps));
            steps.add(() -> bonus("Glückspilz-Star", "die meisten Ereignisfelder", g -> g.events));
        }
        steps.add(this::announceWinner);
        long delay = 80;
        for (Runnable r : steps) {
            Bukkit.getScheduler().runTaskLater(plugin, r, delay);
            delay += 80;
        }
        Bukkit.getScheduler().runTaskLater(plugin, this::reset, delay + 260);
    }

    private interface Metric {
        int of(GamePlayer g);
    }

    private void bonus(String name, String why, Metric m) {
        int best = 0;
        for (GamePlayer g : players.values()) best = Math.max(best, m.of(g));
        if (best <= 0) return;
        for (GamePlayer g : players.values()) {
            if (m.of(g) != best) continue;
            g.stars++;
            for (Player o : audience()) {
                Msg.title(o, "<star><b>★ " + name, g.tagName() + " <mut>– " + why, 60);
                plugin.pack().playTo(o, o.getLocation(), "star.get", Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
            }
            broadcast("<star>★ " + name + " <mut>geht an " + g.tagName() + " <dim>(" + why + ")");
        }
        hud.sidebarAll();
    }

    private void announceWinner() {
        List<GamePlayer> rank = ranking();
        if (rank.isEmpty() || board == null) return;
        GamePlayer winner = rank.get(0);
        StringBuilder sb = new StringBuilder("<acc><b>Endstand</b>");
        int place = 0;
        for (GamePlayer g : rank) {
            place++;
            sb.append("\n <dim>").append(place).append(". ").append(g.tagName());
            if (race != null) sb.append(g.finishPlace > 0 ? " <acc>🏁 im Ziel" : " <mut>noch " + race.remaining(g) + " Felder");
            else sb.append(" <star>★").append(g.stars).append(" <coin>●").append(g.coins);
        }
        broadcast(sb.toString());
        plugin.music().stop(this);
        podium = new Podium(plugin, this);
        podium.show(rank);
        rewards(rank);
        // Turnier-System: Endplatzierung, Sterne als Ziel
        if (de.crafterteam.marioparty.util.TurnierHook.active()) {
            de.crafterteam.marioparty.util.TurnierHook.Result report = de.crafterteam.marioparty.util.TurnierHook.result("minecraftparty");
            int position = 0;
            GamePlayer prev = null;
            for (GamePlayer g : rank) {
                // Partner teilen sich den Platz ihres Teams
                if (!(prev != null && g.partner != null && g.partner.equals(prev.id))) position++;
                prev = g;
                if (g.bot && !g.away) continue;
                report.add(g.id, g.name, position, g.minigameWins, race != null ? (g.finishPlace > 0 ? 1 : 0) : g.stars);
            }
            report.send();
        }
        plugin.integrations().gameFinished(this, rank);
    }

    private void rewards(List<GamePlayer> rank) {
        var c = plugin.getConfig();
        int place = 0;
        for (GamePlayer g : rank) {
            place++;
            if (g.bot && !g.away) continue;
            int coins = switch (place) {
                case 1 -> c.getInt("rewards.coins.place-1", 100);
                case 2 -> c.getInt("rewards.coins.place-2", 60);
                case 3 -> c.getInt("rewards.coins.place-3", 40);
                default -> c.getInt("rewards.coins.participation", 20);
            } + g.stars * c.getInt("rewards.coins.per-star", 10);
            plugin.network().addCoins(g.id, coins, "Minecraft Party");
            if (!g.away) plugin.progression().gameFinished(g, place, players.size());
            plugin.seasons().addGame(g, place, players.size());
            plugin.lobby().addStats(g.id, g.name, place == 1 ? 1 : 0, g.stars, g.minigameWins, 1);
            Player p = g.player();
            if (p != null) Msg.send(p, "<mut>Belohnung: <coin>+" + coins + " Coins");
        }
    }

    /** Zurück in den Wartebereich – nächste Runde kann direkt starten. */
    public void reset() {
        race = null;
        if (podium != null) podium.clear();
        podium = null;
        away.clear();
        plugin.music().stop(this);
        if (intro != null) intro.cancel();
        intro = null;
        if (turn != null) turn.abort();
        turn = null;
        if (minigame != null) minigame.abort();
        minigame = null;
        removeBots();
        if (board != null) board.clear();
        board = null;
        plugin.boards().unlock(id);
        state = GameState.WAITING;
        round = 0;
        turnIndex = 0;
        order.clear();
        boardVotes.clear();
        roundVotes.clear();
        mgVotes.clear();
        List<Player> all = new ArrayList<>(online());
        for (UUID u : spectators) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) all.add(p);
        }
        players.clear();
        spectators.clear();
        for (Player p : all) {
            if (de.crafterteam.marioparty.util.TurnierHook.shared()) {
                // gemeinsamer Server: nach dem Spiel zurück in die Turnier-Lobby statt in die nächste Runde
                p.hideBossBar(lobbyBar);
                plugin.games().release(p);
                continue;
            }
            if (joinable()) join(p);
            else spectate(p);
        }
    }

    /** Admin: Spiel abbrechen */
    public void stop() {
        if (state.lobby()) return;
        broadcast("<bad>Das Spiel wurde von einem Admin beendet.");
        reset();
    }

    void withRandomOther(GamePlayer self, Consumer<GamePlayer> c) {
        List<GamePlayer> others = new ArrayList<>();
        for (GamePlayer g : players.values()) if (g != self && g.present()) others.add(g);
        if (!others.isEmpty()) c.accept(others.get(random.nextInt(others.size())));
    }
}
