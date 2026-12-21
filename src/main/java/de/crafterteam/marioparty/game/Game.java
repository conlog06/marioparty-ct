package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.board.Board;
import de.crafterteam.marioparty.board.BoardMap;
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
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ein Spiel pro Server: Wartebereich → Brett bauen → Runden (Züge aller Spieler, danach ein Minigame) → Ende mit Bonussternen.
 */
public final class Game {

    private final MarioParty plugin;
    private final Hud hud;
    private final Menus menus;
    private final Random random = new Random();

    private GameState state = GameState.WAITING;
    private final Map<UUID, GamePlayer> players = new LinkedHashMap<>();
    private final List<UUID> order = new ArrayList<>();
    private final Map<UUID, BoardMap> boardVotes = new HashMap<>();
    private final Map<UUID, Integer> roundVotes = new HashMap<>();
    private final List<MinigameType> recent = new ArrayList<>();

    private Board board;
    private Turn turn;
    private MinigameRunner minigame;
    private int round, rounds, turnIndex, countdown, ticks;
    private BukkitTask task;

    public Game(MarioParty plugin) {
        this.plugin = plugin;
        this.hud = new Hud(plugin, this);
        this.menus = new Menus(plugin, this);
    }

    // ── Zugriff ──────────────────────────────────────────────────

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

    /** Letzte Runden: blaue/rote Felder doppelt */
    public boolean finalRounds() {
        return state != GameState.WAITING && rounds > 0 && round > rounds - plugin.getConfig().getInt("final-rounds", 5);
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

    public List<Player> online() {
        List<Player> l = new ArrayList<>();
        for (GamePlayer gp : players.values()) {
            Player p = gp.player();
            if (p != null) l.add(p);
        }
        return l;
    }

    /** Platzierung: Sterne, dann Münzen */
    public List<GamePlayer> ranking() {
        List<GamePlayer> l = new ArrayList<>(players.values());
        l.sort(Comparator.comparingInt((GamePlayer g) -> -g.stars).thenComparingInt(g -> -g.coins));
        return l;
    }

    // ── Lebenszyklus ─────────────────────────────────────────────

    public void init() {
        Board.wipeEntities(plugin.world().world());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        if (turn != null) turn.abort();
        if (minigame != null) minigame.abort();
        if (board != null) board.clear();
        plugin.builder().flush();
    }

    private void tick() {
        ticks++;
        if (board != null && (state == GameState.BOARD || state == GameState.ENDING) && ticks % 2 == 0) board.tick(ticks);
        if (ticks % 20 == 0) second();
    }

    private void second() {
        switch (state) {
            case WAITING -> {
                if (players.size() >= minPlayers()) {
                    state = GameState.COUNTDOWN;
                    countdown = plugin.getConfig().getInt("countdown", 45);
                }
            }
            case COUNTDOWN -> {
                if (players.size() < minPlayers()) {
                    state = GameState.WAITING;
                    Msg.broadcast(online(), "<bad>Zu wenige Spieler – Countdown abgebrochen.");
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
        hud.sidebarAll();
    }

    // ── Join / Quit ──────────────────────────────────────────────

    public void handleJoin(Player p) {
        plugin.pack().send(p);
        if (joinable()) join(p);
        else spectate(p);
    }

    private void join(Player p) {
        GamePlayer gp = new GamePlayer(p);
        gp.color = freeColor(null);
        players.put(p.getUniqueId(), gp);
        Hud.reset(p, GameMode.ADVENTURE);
        p.teleport(plugin.world().waitingSpawn());
        hud.waitingHotbar(p, gp);
        hud.dress(p, gp.color);
        Msg.broadcast(online(), gp.tagName() + " <mut>ist beigetreten <dim>(" + players.size() + "/" + maxPlayers() + ")");
        if (p.hasPermission("marioparty.vipstart") && state == GameState.COUNTDOWN && countdown > 10) countdown = 10;
        Msg.title(p, Msg.LOGO, "<mut>Würfeln · Sterne sammeln · Minigames", 50);
        hud.sidebarAll();
        plugin.tab().update(p);
    }

    private void spectate(Player p) {
        Hud.reset(p, GameMode.SPECTATOR);
        Location at = board != null ? board.field(0).stand().add(8, 14, 6) : plugin.world().waitingSpawn();
        p.teleport(at);
        Msg.send(p, "<mut>Das Spiel läuft schon – du schaust zu. Nächste Runde bist du dabei!");
        hud.sidebar(p);
    }

    public void handleQuit(Player p) {
        Sidebar.remove(p);
        GamePlayer gp = players.remove(p.getUniqueId());
        boardVotes.remove(p.getUniqueId());
        roundVotes.remove(p.getUniqueId());
        if (gp == null) return;
        int idx = order.indexOf(gp.id);
        order.remove(gp.id);
        if (idx >= 0 && idx < turnIndex) turnIndex--;
        if (state.lobby()) {
            Msg.broadcast(online(), gp.tagName() + " <mut>hat das Spiel verlassen <dim>(" + players.size() + "/" + maxPlayers() + ")");
            return;
        }
        Msg.broadcast(online(), gp.tagName() + " <mut>hat das Spiel verlassen.");
        if (minigame != null) minigame.quit(p);
        if (state == GameState.ENDING) return;
        if (players.size() < Math.min(2, minPlayers())) {
            Msg.broadcast(online(), "<bad>Zu wenige Spieler – das Spiel endet.");
            if (turn != null) {
                turn.abort();
                turn = null;
            }
            if (minigame != null) minigame.abort();
            minigame = null;
            endGame();
            return;
        }
        if (turn != null && turn.player() == gp) {
            turn.abort();
            turn = null;
            nextTurnLater(20);
        }
    }

    // ── Wartebereich ─────────────────────────────────────────────

    public PlayerColor freeColor(PlayerColor wanted) {
        Set<PlayerColor> used = new HashSet<>();
        for (GamePlayer gp : players.values()) if (gp.color != null) used.add(gp.color);
        if (wanted != null && !used.contains(wanted)) return wanted;
        for (PlayerColor c : PlayerColor.values()) if (!used.contains(c)) return c;
        return PlayerColor.ROT;
    }

    public void voteBoard(Player p, BoardMap map) {
        boardVotes.put(p.getUniqueId(), map);
        Msg.send(p, "<mut>Du stimmst für " + map.color + map.display + "<mut>.");
        hud.sidebarAll();
    }

    public void voteRounds(Player p, int n) {
        roundVotes.put(p.getUniqueId(), n);
        Msg.send(p, "<mut>Du stimmst für <txt>" + n + " Runden<mut>.");
        hud.sidebarAll();
    }

    public int votes(BoardMap m) {
        int n = 0;
        for (BoardMap v : boardVotes.values()) if (v == m) n++;
        return n;
    }

    public int votes(int rounds) {
        int n = 0;
        for (int v : roundVotes.values()) if (v == rounds) n++;
        return n;
    }

    public BoardMap leadingBoard() {
        BoardMap best = BoardMap.values()[0];
        for (BoardMap m : BoardMap.values()) if (votes(m) > votes(best)) best = m;
        return best;
    }

    public int leadingRounds() {
        int best = plugin.getConfig().getInt("default-rounds", 10);
        for (int r : plugin.getConfig().getIntegerList("rounds-options")) if (votes(r) > votes(best)) best = r;
        return best;
    }

    /** Admin: sofort starten */
    public boolean forceStart() {
        if (!state.lobby() || players.isEmpty()) return false;
        startGame();
        return true;
    }

    // ── Spielstart ───────────────────────────────────────────────

    private void startGame() {
        state = GameState.BUILDING;
        BoardMap map = leadingBoard();
        if (boardVotes.isEmpty()) map = BoardMap.values()[random.nextInt(BoardMap.values().length)];
        rounds = leadingRounds();
        round = 0;
        board = new Board(plugin, map, random.nextLong());
        for (Player p : online()) {
            p.setLevel(0);
            Msg.title(p, map.color + "<b>" + map.display, "<mut>Das Brett wird aufgebaut …", 60);
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
        }
        board.build(this::beginBoard);
    }

    private void beginBoard() {
        if (state != GameState.BUILDING) return;
        state = GameState.BOARD;
        order.clear();
        order.addAll(players.keySet());
        Collections.shuffle(order, random);
        int start = plugin.getConfig().getInt("start-coins", 10);
        for (GamePlayer gp : players.values()) {
            gp.field = 0;
            gp.coins = start;
            gp.stars = 0;
            Player p = gp.player();
            if (p == null) continue;
            Hud.reset(p, GameMode.ADVENTURE);
            p.teleport(standLocation(gp));
            hud.boardHotbar(p, gp);
        }
        board.placeStar(Set.of(0, 1, 2, 3, board.size() - 1));
        StringBuilder sb = new StringBuilder("<mut>Reihenfolge: ");
        for (int i = 0; i < order.size(); i++)
            sb.append(i == 0 ? "" : "<dim>, ").append(players.get(order.get(i)).tagName());
        Msg.broadcast(online(), sb.toString());
        Msg.broadcast(online(), "<mut>Spielt <txt>" + rounds + " Runden<mut>. Wer am Ende die meisten <star>★ Sterne<mut> hat, gewinnt!");
        for (Player p : online()) {
            Msg.title(p, Msg.LOGO, board.map().color + board.map().display + " <dim>· <txt>" + rounds + " Runden", 60);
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
        Field next = board.field(gp.field + 1);
        l.setDirection(next.stand().toVector().subtract(f.stand().toVector()));
        l.setPitch(10);
        return l;
    }

    // ── Runden & Züge ────────────────────────────────────────────

    private void startRound() {
        if (state != GameState.BOARD) return;
        round++;
        if (round > rounds) {
            endGame();
            return;
        }
        turnIndex = 0;
        boolean finale = round == rounds - plugin.getConfig().getInt("final-rounds", 5) + 1 && rounds > 5;
        for (Player p : online()) {
            if (finale) {
                Msg.title(p, "<bad><b>ENDSPURT!", "<mut>Blaue & rote Felder zählen jetzt doppelt", 60);
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.6f);
            } else {
                Msg.title(p, "<acc><b>Runde " + round, "<mut>von " + rounds, 40);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
            }
        }
        nextTurnLater(50);
    }

    private void nextTurnLater(long delay) {
        Bukkit.getScheduler().runTaskLater(plugin, this::nextTurn, delay);
    }

    private void nextTurn() {
        if (state != GameState.BOARD || turn != null) return;
        while (turnIndex < order.size()) {
            GamePlayer gp = players.get(order.get(turnIndex++));
            if (gp == null || gp.player() == null) continue;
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
        int diff = gp.coins - before;
        Player p = gp.player();
        if (p != null && diff != 0 && state == GameState.BOARD && runnerOf(p) == null) {
            hud.floating(p.getLocation().add(0, 2.3, 0), (diff > 0 ? "<coin><b>+" : "<bad><b>") + diff + " ●", 30);
            plugin.pack().playTo(p, p.getLocation(), diff > 0 ? "coin.gain" : "coin.lose",
                    diff > 0 ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.ENTITY_ITEM_BREAK, 0.9f, 1.2f);
        }
        hud.sidebarAll();
        return diff;
    }

    public void giveStar(GamePlayer gp, String why) {
        gp.stars++;
        Player p = gp.player();
        for (Player o : online()) {
            Msg.title(o, "<star><b>★ Stern!", gp.tagName() + " <mut>" + why, 50);
            plugin.pack().playTo(o, o.getLocation(), "star.get", Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1f);
        }
        if (p != null) firework(p.getLocation(), gp.color.color());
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
        gp.field = Math.floorMod(field, board.size());
        for (GamePlayer o : players.values()) {
            if (o.field != gp.field) continue;
            Player p = o.player();
            if (p != null && runnerOf(p) == null && (turn == null || turn.player() != o || o == gp)) p.teleport(standLocation(o));
        }
    }

    // ── Minigames ────────────────────────────────────────────────

    private void startMinigame() {
        List<Player> list = online();
        MinigameType type = MinigameType.pick(plugin, list.size(), false, recent, random);
        if (type == null || list.isEmpty()) {
            startRoundLater();
            return;
        }
        recent.add(type);
        while (recent.size() > Math.min(4, MinigameType.values().length - 2)) recent.remove(0);
        state = GameState.MINIGAME;
        minigame = new MinigameRunner(plugin, this, type, list, false, placements -> afterMinigame(type, placements));
        minigame.start();
    }

    /** Für /mp test <id>: Minigame direkt starten (nur im Brett-Modus zwischen Zügen sinnvoll). */
    public boolean testMinigame(MinigameType type, List<Player> list) {
        if (minigame != null) return false;
        GameState before = state;
        minigame = new MinigameRunner(plugin, this, type, list, false, placements -> {
            minigame = null;
            state = before;
            for (Player p : list) {
                if (!p.isOnline()) continue;
                GamePlayer gp = player(p);
                if (before.lobby()) {
                    Hud.reset(p, GameMode.ADVENTURE);
                    p.teleport(plugin.world().waitingSpawn());
                    hud.waitingHotbar(p, gp);
                    if (gp != null) hud.dress(p, gp.color);
                }
            }
        });
        state = GameState.MINIGAME;
        minigame.start();
        return true;
    }

    private void afterMinigame(MinigameType type, List<List<UUID>> placements) {
        minigame = null;
        if (state == GameState.ENDING) return;
        state = GameState.BOARD;
        List<Integer> rewards = plugin.getConfig().getIntegerList("minigame-rewards");
        int place = 0;
        StringBuilder sb = new StringBuilder("<acc><b>" + type.display + "</b> <dim>– Ergebnis");
        for (List<UUID> group : placements) {
            int reward = place < rewards.size() ? rewards.get(place) : 0;
            for (UUID id : group) {
                GamePlayer gp = players.get(id);
                if (gp == null) continue;
                gp.coins += reward;
                gp.minigameCoins += reward;
                if (place == 0) gp.minigameWins++;
                sb.append("\n <dim>").append(place + 1).append(". ").append(gp.tagName()).append(" <coin>+").append(reward).append(" ●");
            }
            place += group.size();
        }
        Msg.broadcast(online(), sb.toString());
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

    private void startRoundLater() {
        state = GameState.BOARD;
        Bukkit.getScheduler().runTaskLater(plugin, this::startRound, 60L);
    }

    /** Duell zweier Spieler (Duellfeld). done läuft danach im Hauptthread. */
    public void duel(GamePlayer a, GamePlayer b, Runnable done) {
        Player pa = a.player(), pb = b.player();
        MinigameType type = MinigameType.pick(plugin, 2, true, recent, random);
        if (pa == null || pb == null || type == null) {
            done.run();
            return;
        }
        int stake = Math.min(plugin.getConfig().getInt("duel-stake", 10), Math.min(a.coins, b.coins));
        a.coins -= stake;
        b.coins -= stake;
        int pot = stake * 2 + (stake == 0 ? 5 : 0);
        Msg.broadcast(online(), "<#E879F9><b>⚔ Duell!</b> " + a.tagName() + " <mut>gegen " + b.tagName()
                + " <dim>· <mut>Pott: <coin>" + pot + " ●<dim> · <txt>" + type.display);
        minigame = new MinigameRunner(plugin, this, type, List.of(pa, pb), true, placements -> {
            minigame = null;
            List<UUID> winners = placements.isEmpty() ? List.of() : placements.get(0);
            for (GamePlayer gp : List.of(a, b)) {
                Player p = gp.player();
                if (p == null) continue;
                Hud.reset(p, GameMode.ADVENTURE);
                p.teleport(standLocation(gp));
                hud.boardHotbar(p, gp);
            }
            if (winners.size() == 1) {
                GamePlayer w = players.get(winners.get(0));
                if (w != null) {
                    addCoins(w, pot);
                    Msg.broadcast(online(), w.tagName() + " <mut>gewinnt das Duell und bekommt <coin>" + pot + " ●<mut>!");
                }
            } else {
                // Unentschieden: Einsatz zurück
                a.coins += stake;
                b.coins += stake;
                Msg.broadcast(online(), "<mut>Unentschieden – beide bekommen ihren Einsatz zurück.");
            }
            hud.sidebarAll();
            Bukkit.getScheduler().runTaskLater(plugin, done, 30L);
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
        for (Player p : online()) Msg.title(p, "<acc><b>Spielende!", "<mut>Zeit für die Bonussterne …", 60);
        List<Runnable> steps = new ArrayList<>();
        if (plugin.getConfig().getBoolean("bonus-stars", true) && players.size() > 1) {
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
            for (Player o : online()) {
                Msg.title(o, "<star><b>★ " + name, g.tagName() + " <mut>– " + why, 60);
                plugin.pack().playTo(o, o.getLocation(), "star.get", Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
            }
            Msg.broadcast(online(), "<star>★ " + name + " <mut>geht an " + g.tagName() + " <dim>(" + why + ")");
        }
        hud.sidebarAll();
    }

    private void announceWinner() {
        List<GamePlayer> rank = ranking();
        if (rank.isEmpty()) return;
        GamePlayer winner = rank.get(0);
        StringBuilder sb = new StringBuilder("<acc><b>Endstand</b>");
        int place = 0;
        for (GamePlayer g : rank) {
            place++;
            sb.append("\n <dim>").append(place).append(". ").append(g.tagName())
                    .append(" <star>★").append(g.stars).append(" <coin>●").append(g.coins);
        }
        Msg.broadcast(online(), sb.toString());
        Location podium = board.field(0).stand();
        for (Player p : online()) {
            p.teleport(podium.clone().add(random.nextDouble() * 2 - 1, 0, random.nextDouble() * 2 - 1));
            Msg.title(p, winner.tagName() + " <acc><b>gewinnt!", "<star>★ " + winner.stars + " <dim>· <coin>● " + winner.coins, 100);
            plugin.pack().playTo(p, p.getLocation(), "game.win", Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        Player wp = winner.player();
        if (wp != null) {
            wp.teleport(podium.clone().add(0, 3, 0));
            for (int i = 0; i < 6; i++) {
                int d = i;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (wp.isOnline()) {
                        firework(wp.getLocation(), winner.color.color());
                        wp.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, wp.getLocation().add(0, 1, 0), 40, 0.5, 1, 0.5, 0.3);
                    }
                }, d * 15L);
            }
        }
        rewards(rank);
    }

    private void rewards(List<GamePlayer> rank) {
        var c = plugin.getConfig();
        int place = 0;
        for (GamePlayer g : rank) {
            place++;
            int coins = switch (place) {
                case 1 -> c.getInt("rewards.coins.place-1", 100);
                case 2 -> c.getInt("rewards.coins.place-2", 60);
                case 3 -> c.getInt("rewards.coins.place-3", 40);
                default -> c.getInt("rewards.coins.participation", 20);
            } + g.stars * c.getInt("rewards.coins.per-star", 10);
            long xp = place == 1 ? c.getInt("rewards.xp.win", 150) : c.getInt("rewards.xp.participation", 50);
            plugin.network().addCoins(g.id, coins, "Minecraft Party");
            plugin.lobby().addXp(g.id, xp);
            plugin.lobby().addStats(g.id, g.name, place == 1 ? 1 : 0, g.stars, g.minigameWins, 1);
            plugin.stats().add(g.id, g.name, "games", 1);
            plugin.stats().add(g.id, g.name, "stars", g.stars);
            plugin.stats().add(g.id, g.name, "minigame-wins", g.minigameWins);
            if (place == 1) plugin.stats().add(g.id, g.name, "wins", 1);
            Player p = g.player();
            if (p != null) Msg.send(p, "<mut>Belohnung: <coin>+" + coins + " Coins <dim>· <info>+" + xp + " XP");
        }
        plugin.stats().save();
    }

    /** Zurück in den Wartebereich – nächste Runde kann direkt starten. */
    public void reset() {
        if (turn != null) turn.abort();
        turn = null;
        if (minigame != null) minigame.abort();
        minigame = null;
        if (board != null) board.clear();
        board = null;
        state = GameState.WAITING;
        round = 0;
        turnIndex = 0;
        order.clear();
        boardVotes.clear();
        roundVotes.clear();
        List<Player> all = new ArrayList<>(Bukkit.getOnlinePlayers());
        players.clear();
        for (Player p : all) {
            if (joinable()) join(p);
            else spectate(p);
        }
    }

    /** Admin: Spiel abbrechen */
    public void stop() {
        if (state.lobby()) return;
        Msg.broadcast(online(), "<bad>Das Spiel wurde von einem Admin beendet.");
        reset();
    }

    public Random random() {
        return random;
    }

    void withRandomOther(GamePlayer self, Consumer<GamePlayer> c) {
        List<GamePlayer> others = new ArrayList<>();
        for (GamePlayer g : players.values()) if (g != self && g.player() != null) others.add(g);
        if (!others.isEmpty()) c.accept(others.get(random.nextInt(others.size())));
    }
}
