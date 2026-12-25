package de.crafterteam.marioparty;

import de.crafterteam.marioparty.audio.Music;
import de.crafterteam.marioparty.board.BoardEditor;
import de.crafterteam.marioparty.board.BoardRegistry;
import de.crafterteam.marioparty.bridge.LobbyBridge;
import de.crafterteam.marioparty.bridge.Network;
import de.crafterteam.marioparty.bridge.Placeholders;
import de.crafterteam.marioparty.command.PartyCommand;
import de.crafterteam.marioparty.cosmetic.Cosmetics;
import de.crafterteam.marioparty.game.GameListener;
import de.crafterteam.marioparty.game.GameManager;
import de.crafterteam.marioparty.pack.ResourcePack;
import de.crafterteam.marioparty.profile.Profiles;
import de.crafterteam.marioparty.profile.Progression;
import de.crafterteam.marioparty.profile.Seasons;
import de.crafterteam.marioparty.rank.Ranks;
import de.crafterteam.marioparty.rank.TabList;
import de.crafterteam.marioparty.update.Updater;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.world.Builder;
import de.crafterteam.marioparty.world.PartyWorld;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Minecraft Party – Brettspiel mit Würfeln, Sternen, Shop, Duellen, Abzweigungen und Minigames
 * (klassische Party-Games + Mini-Versionen der CrafterTeam-Modi). Mehrere Spiele parallel, Bots, Level, Kosmetik.
 */
public final class MarioParty extends JavaPlugin {

    private static MarioParty instance;

    private ResourcePack pack;
    private LobbyBridge lobby;
    private Network network;
    private PartyWorld world;
    private Builder builder;
    private Profiles profiles;
    private Progression progression;
    private Cosmetics cosmetics;
    private GameManager games;
    private BoardRegistry boards;
    private BoardEditor boardEditor;
    private Ranks ranks;
    private TabList tab;
    private Updater updater;
    private Music music;
    private Seasons seasons;
    private de.crafterteam.marioparty.minigame.Ratings ratings;
    private de.crafterteam.marioparty.board.MapPreview mapPreview;
    private de.crafterteam.marioparty.bridge.Integrations integrations;
    private de.crafterteam.marioparty.web.StatsWeb web;

    public static MarioParty get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        // gemeinsamer Server: MySQL-Zugangsdaten aus der Turnier-Config übernehmen (stehen dann nur an einer Stelle)
        if (de.crafterteam.marioparty.util.TurnierHook.mysql(getConfig(), "mysql")) getConfig().set("mysql.enabled", true);
        Items.init(this);

        pack = new ResourcePack(this);
        pack.start();
        lobby = new LobbyBridge(this);
        network = new Network(this);
        network.start();
        builder = new Builder(this);
        world = new PartyWorld(this);
        profiles = new Profiles(this);
        profiles.start();
        progression = new Progression(this);
        cosmetics = new Cosmetics(this);
        boards = new BoardRegistry(this);
        boards.load();
        boardEditor = new BoardEditor(this);
        games = new GameManager(this);
        ranks = new Ranks(this);
        tab = new TabList(this);
        updater = new Updater(this, getFile());
        ratings = new de.crafterteam.marioparty.minigame.Ratings(this);
        mapPreview = new de.crafterteam.marioparty.board.MapPreview(this);
        integrations = new de.crafterteam.marioparty.bridge.Integrations(this);
        web = new de.crafterteam.marioparty.web.StatsWeb(this);
        web.start();
        music = new Music(this);
        music.start();
        seasons = new Seasons(this);
        seasons.start();
        updater.start();

        getServer().getPluginManager().registerEvents(pack, this);
        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        getServer().getPluginManager().registerEvents(tab, this);

        PartyCommand cmd = new PartyCommand(this);
        PluginCommand pc = getCommand("mp");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        // Nach dem Serverstart: Welten dürfen erstellt werden, LobbySystem ist geladen
        Bukkit.getScheduler().runTask(this, () -> {
            world.load();
            lobby.init();
            ranks.start();
            tab.start();
            games.init();
            if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) Placeholders.hook(this);
            for (Player p : Bukkit.getOnlinePlayers()) {
                games.handleJoin(p);
                progression.join(p);
            }
        });
    }

    @Override
    public void onDisable() {
        if (games != null) games.shutdown();
        if (builder != null) builder.flush();
        if (profiles != null) profiles.shutdown();
        if (pack != null) pack.stop();
        if (web != null) web.stop();
        if (ratings != null) ratings.save();
    }

    public Music music() {
        return music;
    }

    public de.crafterteam.marioparty.board.MapPreview mapPreview() {
        return mapPreview;
    }

    public de.crafterteam.marioparty.bridge.Integrations integrations() {
        return integrations;
    }

    public de.crafterteam.marioparty.web.StatsWeb web() {
        return web;
    }

    public de.crafterteam.marioparty.minigame.Ratings ratings() {
        return ratings;
    }

    public Seasons seasons() {
        return seasons;
    }

    public ResourcePack pack() {
        return pack;
    }

    public LobbyBridge lobby() {
        return lobby;
    }

    public Network network() {
        return network;
    }

    public PartyWorld world() {
        return world;
    }

    public Builder builder() {
        return builder;
    }

    public Profiles profiles() {
        return profiles;
    }

    public Progression progression() {
        return progression;
    }

    public Cosmetics cosmetics() {
        return cosmetics;
    }

    public GameManager games() {
        return games;
    }

    public BoardRegistry boards() {
        return boards;
    }

    public BoardEditor boardEditor() {
        return boardEditor;
    }

    public Ranks ranks() {
        return ranks;
    }

    public TabList tab() {
        return tab;
    }

    public Updater updater() {
        return updater;
    }
}
