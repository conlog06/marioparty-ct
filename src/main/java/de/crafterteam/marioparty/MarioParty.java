package de.crafterteam.marioparty;

import de.crafterteam.marioparty.bridge.LobbyBridge;
import de.crafterteam.marioparty.bridge.Network;
import de.crafterteam.marioparty.command.PartyCommand;
import de.crafterteam.marioparty.game.Game;
import de.crafterteam.marioparty.game.GameListener;
import de.crafterteam.marioparty.game.Stats;
import de.crafterteam.marioparty.pack.ResourcePack;
import de.crafterteam.marioparty.rank.Ranks;
import de.crafterteam.marioparty.rank.TabList;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.world.Builder;
import de.crafterteam.marioparty.world.PartyWorld;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Minecraft Party – Brettspiel mit Würfeln, Sternen, Shop, Duellen und Minigames
 * (klassische Party-Games + Mini-Versionen der CrafterTeam-Modi).
 */
public final class MarioParty extends JavaPlugin {

    private static MarioParty instance;

    private ResourcePack pack;
    private LobbyBridge lobby;
    private Network network;
    private PartyWorld world;
    private Builder builder;
    private Stats stats;
    private Game game;
    private Ranks ranks;
    private TabList tab;

    public static MarioParty get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        Items.init(this);

        pack = new ResourcePack(this);
        pack.start();
        lobby = new LobbyBridge(this);
        network = new Network(this);
        network.start();
        builder = new Builder(this);
        world = new PartyWorld(this);
        stats = new Stats(this);
        game = new Game(this);
        ranks = new Ranks(this);
        tab = new TabList(this);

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
            game.init();
            for (Player p : Bukkit.getOnlinePlayers()) game.handleJoin(p);
        });
    }

    @Override
    public void onDisable() {
        if (game != null) game.shutdown();
        if (stats != null) stats.save();
        if (pack != null) pack.stop();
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

    public Stats stats() {
        return stats;
    }

    public Game game() {
        return game;
    }

    public Ranks ranks() {
        return ranks;
    }

    public TabList tab() {
        return tab;
    }
}
