package de.crafterteam.marioparty.profile;

import com.google.gson.Gson;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** MySQL-Tabelle mp_profiles (gleiche Datenbank wie LobbySystem/BungeeSystem möglich). */
public final class MysqlStore implements ProfileStore {

    private static final Set<String> COLUMNS = Set.of("wins", "games", "stars", "minigame_wins", "xp", "duels");

    private final String url, user, password;
    private final Gson gson = new Gson();
    private Connection connection;

    public MysqlStore(String host, int port, String database, String user, String password, String properties) throws Exception {
        String props = properties == null || properties.isBlank() ? "useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8" : properties;
        this.url = "jdbc:mysql://" + host + ":" + port + "/" + database + "?" + props + (props.contains("connectTimeout") ? "" : "&connectTimeout=5000");
        this.user = user;
        this.password = password;
        try (Statement st = conn().createStatement()) {
            st.executeUpdate("create table if not exists mp_profiles (uuid char(36) primary key, name varchar(16), "
                    + "xp bigint default 0, wins int default 0, games int default 0, stars int default 0, minigame_wins int default 0, "
                    + "duels int default 0, data longtext)");
            for (String col : new String[]{"season varchar(16) default ''", "season_points int default 0"}) {
                try {
                    st.executeUpdate("alter table mp_profiles add column " + col);
                } catch (Exception ignored) {
                    // Spalte gibt es schon
                }
            }
        }
    }

    private synchronized Connection conn() throws Exception {
        if (connection == null || connection.isClosed() || !connection.isValid(2)) {
            if (connection != null) try {
                connection.close();   // kaputte Verbindung freigeben, sonst sammeln sie sich an
            } catch (Exception ignored) {
            }
            connection = DriverManager.getConnection(url, user, password);
        }
        return connection;
    }

    @Override
    public synchronized Profile load(UUID id) throws Exception {
        try (PreparedStatement ps = conn().prepareStatement("select data from mp_profiles where uuid = ?")) {
            ps.setString(1, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Profile p = gson.fromJson(rs.getString(1), Profile.class);
                    return p == null ? new Profile() : p;
                }
            }
        }
        return new Profile();
    }

    @Override
    public synchronized void save(UUID id, Profile p) throws Exception {
        try (PreparedStatement ps = conn().prepareStatement("insert into mp_profiles (uuid, name, xp, wins, games, stars, minigame_wins, duels, data, season, season_points) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) on duplicate key update name = values(name), xp = values(xp), wins = values(wins), "
                + "games = values(games), stars = values(stars), minigame_wins = values(minigame_wins), duels = values(duels), data = values(data), "
                + "season = values(season), season_points = values(season_points)")) {
            ps.setString(1, id.toString());
            ps.setString(2, p.name);
            ps.setLong(3, p.xp);
            ps.setInt(4, p.wins);
            ps.setInt(5, p.games);
            ps.setInt(6, p.stars);
            ps.setInt(7, p.minigameWins);
            ps.setInt(8, p.duelsWon);
            ps.setString(9, gson.toJson(p));
            ps.setString(10, p.seasonKey == null ? "" : p.seasonKey);
            ps.setInt(11, p.seasonPoints);
            ps.executeUpdate();
        }
    }

    @Override
    public synchronized List<Map.Entry<String, Long>> top(String key, int limit) throws Exception {
        List<Map.Entry<String, Long>> l = new ArrayList<>();
        if ("season".equals(key)) {
            try (PreparedStatement ps = conn().prepareStatement("select name, season_points from mp_profiles where season = ? and season_points > 0 "
                    + "order by season_points desc limit ?")) {
                ps.setString(1, Seasons.current());
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) l.add(Map.entry(rs.getString(1) == null ? "?" : rs.getString(1), rs.getLong(2)));
                }
            }
            return l;
        }
        String col = key.replace('-', '_');
        if (!COLUMNS.contains(col)) col = "wins";
        try (PreparedStatement ps = conn().prepareStatement("select name, " + col + " from mp_profiles order by " + col + " desc limit ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) l.add(Map.entry(rs.getString(1) == null ? "?" : rs.getString(1), rs.getLong(2)));
            }
        }
        return l;
    }

    @Override
    public synchronized List<Map.Entry<UUID, Long>> seasonTop(String season, int limit) throws Exception {
        List<Map.Entry<UUID, Long>> l = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement("select uuid, season_points from mp_profiles where season = ? and season_points > 0 "
                + "order by season_points desc limit ?")) {
            ps.setString(1, season);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) l.add(Map.entry(UUID.fromString(rs.getString(1)), rs.getLong(2)));
            }
        }
        return l;
    }

    @Override
    public String describe() {
        return "MySQL";
    }

    @Override
    public synchronized void close() {
        try {
            if (connection != null) connection.close();
        } catch (Exception ignored) {
            // egal
        }
    }
}
