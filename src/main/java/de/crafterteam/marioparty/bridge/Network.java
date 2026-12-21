package de.crafterteam.marioparty.bridge;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.entity.Player;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;

/**
 * BungeeCord („Zur Lobby“) und Coins: gemeinsames Lobby-Guthaben über die CoinAPI des LobbySystems,
 * sonst lokal in stats.yml. Freunde/Party/Ban laufen komplett über das BungeeSystem auf dem Proxy.
 */
public final class Network {

    public static final String BUNGEE = "BungeeCord";

    private final MarioParty plugin;

    public Network(MarioParty plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, BUNGEE);
    }

    public boolean lobbyConfigured() {
        String s = plugin.getConfig().getString("network.lobby-server", "");
        return s != null && !s.isBlank();
    }

    /** @return false, wenn kein Lobby-Server eingetragen ist */
    public boolean toLobby(Player p) {
        if (!lobbyConfigured()) return false;
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF("Connect");
            out.writeUTF(plugin.getConfig().getString("network.lobby-server", "lobby"));
            p.sendPluginMessage(plugin, BUNGEE, bytes.toByteArray());
            Msg.send(p, "<mut>Verbinde zur Lobby …");
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public void addCoins(UUID id, long amount, String reason) {
        if (amount <= 0) return;
        if (plugin.lobby().coinsActive()) plugin.lobby().addCoins(id, amount, reason);
        else plugin.stats().addWallet(id, amount);
    }
}
