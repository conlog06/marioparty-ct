package de.crafterteam.marioparty.bridge;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BungeeCord/BungeeSystem und Coins:
 * <ul>
 *   <li>„Zur Lobby“ per BungeeCord-Connect auf network.lobby-server</li>
 *   <li>Kanal crafterteam:bungee: HELLO (Servername vom Proxy) → SERVER_INFO, CLANTAG für Tab & Chat</li>
 *   <li>Coins: gemeinsames Lobby-Guthaben über die CoinAPI des LobbySystems, sonst lokal in stats.yml</li>
 * </ul>
 * Freunde/Party/Ban laufen komplett über das BungeeSystem auf dem Proxy.
 */
public final class Network implements PluginMessageListener {

    public static final String BUNGEE = "BungeeCord";
    public static final String CHANNEL = "crafterteam:bungee";

    private final MarioParty plugin;
    private final Map<UUID, String> clanTags = new ConcurrentHashMap<>();
    private volatile String serverName = "";
    private volatile boolean proxy;

    public Network(MarioParty plugin) {
        this.plugin = plugin;
    }

    public void start() {
        var m = plugin.getServer().getMessenger();
        m.registerOutgoingPluginChannel(plugin, BUNGEE);
        m.registerOutgoingPluginChannel(plugin, CHANNEL);
        m.registerIncomingPluginChannel(plugin, CHANNEL, this);
    }

    public boolean proxyDetected() {
        return proxy;
    }

    public String serverName() {
        return serverName == null || serverName.isBlank() ? "MarioParty" : serverName;
    }

    public String clanTag(UUID id) {
        return clanTags.get(id);
    }

    public void forget(UUID id) {
        clanTags.remove(id);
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
        else plugin.profiles().get(id).wallet += amount;
    }

    /** BungeeSystem nach der Party fragen (Antwort: PARTY) – damit Partys im selben Spiel landen */
    public void requestParty(Player p) {
        if (!plugin.getConfig().getBoolean("party.keep-together", true)) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) send(p, "PARTY_REQUEST", out -> out.writeUTF(p.getUniqueId().toString()));
        }, 20L);
    }

    private void send(Player via, String type, Writer w) {
        if (via == null || !via.isOnline()) return;
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF(type);
            w.write(out);
            via.sendPluginMessage(plugin, CHANNEL, bytes.toByteArray());
        } catch (IOException e) {
            plugin.getLogger().warning("BungeeSystem-Nachricht fehlgeschlagen: " + e.getMessage());
        }
    }

    @FunctionalInterface
    private interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    /** Spieler ins Spiel seiner Party verschieben (falls dort noch Platz ist) */
    private void joinParty(UUID uuid, java.util.List<UUID> members) {
        Player p = plugin.getServer().getPlayer(uuid);
        if (p == null) return;
        var games = plugin.games();
        var current = games.of(p);
        if (current == null || !current.state().lobby()) return;
        for (var g : games.all()) {
            if (g == current || !g.joinable()) continue;
            for (UUID m : members) {
                if (m.equals(uuid)) continue;
                Player mp = plugin.getServer().getPlayer(m);
                if (mp != null && g.player(mp) != null) {
                    games.switchTo(p, g);
                    Msg.send(p, "<ok>Du spielst mit deiner Party in <txt>Spiel #" + (g.id() + 1) + "<ok>.");
                    return;
                }
            }
        }
    }

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player carrier, byte @NotNull [] message) {
        if (!CHANNEL.equals(channel)) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            String type = in.readUTF();
            switch (type) {
                case "HELLO" -> {
                    in.readInt();
                    in.readUTF();
                    if (in.available() > 0) in.readUTF();
                    String name = in.available() > 0 ? in.readUTF() : "";
                    if (!proxy) plugin.getLogger().info("BungeeSystem erkannt" + (name.isBlank() ? "." : " – Server " + name + "."));
                    proxy = true;
                    if (!name.isBlank()) serverName = name;
                    send(carrier, "SERVER_INFO", out -> {
                        out.writeUTF("MarioParty");
                        out.writeUTF(plugin.getPluginMeta().getVersion());
                        out.writeBoolean(true);
                        out.writeUTF(plugin.profiles().storeName());
                        out.writeUTF("");
                        out.writeUTF(carrier.getUniqueId().toString());
                    });
                }
                case "PARTY" -> {
                    UUID uuid = UUID.fromString(in.readUTF());
                    in.readUTF();
                    int n = in.readInt();
                    java.util.List<UUID> members = new java.util.ArrayList<>();
                    for (int i = 0; i < n; i++) members.add(UUID.fromString(in.readUTF()));
                    if (members.size() > 1) plugin.getServer().getScheduler().runTask(plugin, () -> joinParty(uuid, members));
                }
                case "CLANTAG" -> {
                    UUID uuid = UUID.fromString(in.readUTF());
                    String tag = in.readUTF();
                    if (tag.isEmpty()) clanTags.remove(uuid);
                    else clanTags.put(uuid, tag);
                    Player p = plugin.getServer().getPlayer(uuid);
                    if (p != null) plugin.getServer().getScheduler().runTask(plugin, () -> plugin.tab().update(p));
                }
                default -> {
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            plugin.getLogger().fine("Ungültige BungeeSystem-Nachricht: " + e.getMessage());
        }
    }
}
