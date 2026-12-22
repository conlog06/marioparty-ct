package de.crafterteam.marioparty.profile;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.game.GamePlayer;
import de.crafterteam.marioparty.util.Gui;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.ToIntFunction;

/** Level & XP, Erfolge, Tagesquests und das Profil-Menü. */
public final class Progression {

    /** Erfolge: einmalig je 100 Coins + 50 XP */
    public enum Achievement {
        FIRST_WIN("Erster Sieg", "Gewinne ein Spiel", Material.GOLDEN_HELMET, p -> p.wins, 1),
        CHAMPION("Champion", "Gewinne 10 Spiele", Material.GOLDEN_APPLE, p -> p.wins, 10),
        REGULAR("Stammgast", "Spiele 25 Spiele", Material.CAKE, p -> p.games, 25),
        STAR_COLLECTOR("Sternensammler", "Sammle insgesamt 25 Sterne", Material.NETHER_STAR, p -> p.stars, 25),
        MINIGAME_MASTER("Minigame-Meister", "Gewinne 50 Minigames", Material.FIREWORK_ROCKET, p -> p.minigameWins, 50),
        DUELIST("Duellant", "Gewinne 10 Duelle", Material.IRON_SWORD, p -> p.duelsWon, 10),
        RICH("Dagobert", "Hab 100 Münzen gleichzeitig", Material.GOLD_BLOCK, p -> p.maxCoins, 100),
        LUCKY("Glückspilz", "Lande auf 30 Ereignisfeldern", Material.RED_MUSHROOM, p -> p.events, 30),
        DRAGON_FOOD("Drachenfutter", "Lande 10× auf dem Drachenfeld", Material.DRAGON_HEAD, p -> p.dragons, 10),
        SHORTCUT("Abkürzungsprofi", "Nimm 15 Abkürzungen", Material.DARK_OAK_SIGN, p -> p.shortcuts, 15),
        MARATHON("Marathon", "Laufe 1000 Felder", Material.LEATHER_BOOTS, p -> p.steps, 1000),
        STAR_BUYER("Sternenkäufer", "Kaufe 20 Sterne", Material.SUNFLOWER, p -> p.starsBought, 20);

        public final String display, description;
        public final Material icon;
        final ToIntFunction<Profile> value;
        public final int goal;

        Achievement(String display, String description, Material icon, ToIntFunction<Profile> value, int goal) {
            this.display = display;
            this.description = description;
            this.icon = icon;
            this.value = value;
            this.goal = goal;
        }
    }

    /** Tagesquests: 3 pro Tag, je 75 Coins + 40 XP */
    public enum Quest {
        PLAY("Spiele 2 Spiele", 2), MINIGAMES("Gewinne 3 Minigames", 3), STARS("Kaufe 2 Sterne", 2), WALK("Laufe 80 Felder", 80),
        DUEL("Gewinne ein Duell", 1), EVENTS("Lande auf 4 Ereignisfeldern", 4), COINS("Sammle 50 Münzen in Minigames", 50),
        TOP3("Werde zweimal Top 3", 2), SHORTCUT("Nimm 2 Abkürzungen", 2);

        public final String display;
        public final int goal;

        Quest(String display, int goal) {
            this.display = display;
            this.goal = goal;
        }
    }

    private final MarioParty plugin;

    public Progression(MarioParty plugin) {
        this.plugin = plugin;
    }

    // ── Level ────────────────────────────────────────────────────

    /** Level 1 bei 0 XP, Level 2 bei 100, danach je +50 mehr pro Stufe */
    public static int level(long xp) {
        int level = 1;
        long need = 100;
        while (xp >= need) {
            xp -= need;
            level++;
            need += 50;
        }
        return level;
    }

    /** XP im aktuellen Level / benötigt */
    public static long[] progress(long xp) {
        long need = 100;
        while (xp >= need) {
            xp -= need;
            need += 50;
        }
        return new long[]{xp, need};
    }

    public int level(Player p) {
        return level(plugin.profiles().get(p.getUniqueId()).xp);
    }

    private void addXp(Player p, Profile pr, long xp) {
        int before = level(pr.xp);
        pr.xp += xp;
        if (p != null) plugin.lobby().addXp(p.getUniqueId(), xp);
        int after = level(pr.xp);
        if (p != null && after > before) {
            Msg.title(p, "<pri><b>Level " + after, "<mut>Party-Level aufgestiegen!", 50);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
            plugin.lobby().setLevel(p.getUniqueId(), p.getName(), after);
        }
    }

    // ── Quests ───────────────────────────────────────────────────

    private static long today() {
        return LocalDate.now(ZoneId.of("Europe/Berlin")).toEpochDay();
    }

    /** Neue Tagesquests würfeln, wenn ein neuer Tag ist */
    public void rollQuests(Profile pr) {
        if (pr.questDay == today() && !pr.quests.isEmpty()) return;
        pr.questDay = today();
        pr.quests.clear();
        List<Quest> all = new ArrayList<>(List.of(Quest.values()));
        Collections.shuffle(all, new Random());
        for (int i = 0; i < 3; i++) pr.quests.add(new Profile.QuestState(all.get(i).name()));
    }

    public void join(Player p) {
        Profile pr = plugin.profiles().get(p.getUniqueId());
        rollQuests(pr);
        plugin.lobby().setLevel(p.getUniqueId(), p.getName(), level(pr.xp));
    }

    private void quest(Player p, Profile pr, Quest q, int amount) {
        if (amount <= 0) return;
        for (Profile.QuestState s : pr.quests) {
            if (s.done || !q.name().equals(s.id)) continue;
            s.progress = Math.min(q.goal, s.progress + amount);
            if (s.progress >= q.goal) {
                s.done = true;
                plugin.network().addCoins(p.getUniqueId(), 75, "Tagesquest");
                addXp(p, pr, 40);
                Msg.send(p, "<ok>✔ Tagesquest geschafft: <txt>" + q.display + " <coin>+75 Coins <info>+40 XP");
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.4f);
            }
        }
    }

    // ── Nach dem Spiel ───────────────────────────────────────────

    public void gameFinished(GamePlayer gp, int place, int playerCount) {
        Player p = gp.player();
        Profile pr = plugin.profiles().get(gp.id);
        rollQuests(pr);
        pr.name = gp.name;
        pr.games++;
        if (place == 1) pr.wins++;
        pr.stars += gp.stars;
        pr.minigameWins += gp.minigameWins;
        pr.duelsWon += gp.duelsWon;
        pr.starsBought += gp.starsBought;
        pr.events += gp.events;
        pr.steps += gp.steps;
        pr.shortcuts += gp.shortcuts;
        pr.dragons += gp.dragons;
        pr.maxCoins = Math.max(pr.maxCoins, gp.maxCoins);
        long xp = 50 + (place == 1 ? 100 : place <= 3 ? 40 : 0) + gp.stars * 20L + gp.minigameWins * 15L + gp.duelsWon * 10L;
        if (p != null) {
            addXp(p, pr, xp);
            Msg.send(p, "<info>+" + xp + " XP <dim>· <mut>Level <txt>" + level(pr.xp));
            quest(p, pr, Quest.PLAY, 1);
            quest(p, pr, Quest.MINIGAMES, gp.minigameWins);
            quest(p, pr, Quest.STARS, gp.starsBought);
            quest(p, pr, Quest.WALK, gp.steps);
            quest(p, pr, Quest.DUEL, gp.duelsWon);
            quest(p, pr, Quest.EVENTS, gp.events);
            quest(p, pr, Quest.COINS, gp.minigameCoins);
            quest(p, pr, Quest.SHORTCUT, gp.shortcuts);
            if (place <= 3 && playerCount > 1) quest(p, pr, Quest.TOP3, 1);
            achievements(p, pr);
        } else pr.xp += xp;
        plugin.profiles().save(gp.id);
    }

    private void achievements(Player p, Profile pr) {
        for (Achievement a : Achievement.values()) {
            if (pr.achievements.contains(a.name()) || a.value.applyAsInt(pr) < a.goal) continue;
            pr.achievements.add(a.name());
            plugin.network().addCoins(p.getUniqueId(), 100, "Erfolg");
            addXp(p, pr, 50);
            Msg.title(p, "<acc><b>Erfolg!", "<txt>" + a.display, 60);
            Msg.send(p, "<acc>★ Erfolg freigeschaltet: <txt><b>" + a.display + "</b> <dim>– " + a.description + " <coin>+100 Coins <info>+50 XP");
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        }
    }

    // ── Menüs ────────────────────────────────────────────────────

    public void openProfile(Player p) {
        Profile pr = plugin.profiles().get(p.getUniqueId());
        rollQuests(pr);
        Gui g = new Gui(p, Gui.Texture.PROFILE, "<pri>Profil");
        int level = level(pr.xp);
        long[] prog = progress(pr.xp);
        ItemStack head = Items.make(Material.PLAYER_HEAD, null, "<pri><b>" + p.getName(),
                "<mut>Level <txt>" + level, Msg.progress(prog[0] / (double) prog[1], 20, "pri") + " <dim>" + prog[0] + "/" + prog[1] + " XP",
                "", "<mut>Erfolge: <txt>" + pr.achievements.size() + "/" + Achievement.values().length);
        if (head.getItemMeta() instanceof SkullMeta m) {
            m.setOwningPlayer(p);
            head.setItemMeta(m);
        }
        g.set(13, head, null);
        g.set(20, Items.make(Material.GOLD_INGOT, null, "<acc><b>Statistiken",
                "<mut>Spiele <txt>" + pr.games + " <dim>· <mut>Siege <txt>" + pr.wins,
                "<star>★ Sterne <txt>" + pr.stars + " <dim>· <mut>gekauft <txt>" + pr.starsBought,
                "<mut>Minigame-Siege <txt>" + pr.minigameWins + " <dim>· <mut>Duelle <txt>" + pr.duelsWon,
                "<mut>Gelaufene Felder <txt>" + pr.steps + " <dim>· <mut>Abkürzungen <txt>" + pr.shortcuts,
                "<mut>Rekord: <coin>" + pr.maxCoins + " Münzen"), null);
        g.set(22, Items.model(Items.make(Material.KNOWLEDGE_BOOK, null, "<acc><b>Erfolge",
                "<mut>" + pr.achievements.size() + "/" + Achievement.values().length + " freigeschaltet", "", "<dim>» Klicken"), "achievements"),
                this::openAchievements);
        List<String> ql = new ArrayList<>();
        for (Profile.QuestState s : pr.quests) {
            Quest q = quest(s.id);
            if (q != null) ql.add((s.done ? "<ok>✔ " : "<mut>• ") + "<txt>" + q.display + " <dim>(" + s.progress + "/" + q.goal + ")");
        }
        ql.add("");
        ql.add("<dim>Neue Quests jeden Tag um 0 Uhr");
        g.set(24, Items.model(Items.make(Material.WRITABLE_BOOK, null, "<ok><b>Tagesquests", ql.toArray(String[]::new)), "quests"), null);
        g.set(38, Items.model(Items.make(Material.EMERALD, null, "<ok><b>Kosmetik-Shop", "<dim>» Klicken"), "cosmetics"),
                pl -> plugin.cosmetics().openShop(pl));
        g.set(40, Items.make(pr.cameraFollow ? Material.ENDER_EYE : Material.ENDER_PEARL, null,
                "<info><b>Zuschauer-Kamera: " + (pr.cameraFollow ? "<ok>an" : "<bad>aus"),
                "<mut>Als Zuschauer folgt die Kamera", "<mut>dem Spieler am Zug.", "", "<dim>» Klicken zum Umschalten"), pl -> {
            pr.cameraFollow = !pr.cameraFollow;
            plugin.profiles().save(pl.getUniqueId());
            openProfile(pl);
        });
        g.set(36, Items.make(pr.music ? Material.JUKEBOX : Material.NOTE_BLOCK, null,
                "<info><b>Brett-Musik: " + (pr.music ? "<ok>an" : "<bad>aus"),
                "<mut>Hintergrundmusik auf dem Brett", "<dim>(Lautstärke: Musik/Schallplatten)", "", "<dim>» Klicken zum Umschalten"), pl -> {
            pr.music = !pr.music;
            plugin.profiles().save(pl.getUniqueId());
            if (!pr.music) plugin.music().stop(pl);
            openProfile(pl);
        });
        g.set(44, Items.make(Material.CLOCK, null, "<acc><b>Saison " + de.crafterteam.marioparty.profile.Seasons.display(
                de.crafterteam.marioparty.profile.Seasons.current()), "<mut>Deine Punkte: <txt>" + plugin.seasons().points(p.getUniqueId()),
                "<mut>Top-Plätze bekommen am Monatsende Coins.", "", "<dim>» /mp saison"), pl -> {
            g.closeSilently(pl);
            pl.performCommand("mp saison");
        });
        g.set(42, Items.make(Material.OAK_SIGN, null, "<acc><b>Bestenliste", "<dim>» /mp top"), pl -> {
            g.closeSilently(pl);
            pl.performCommand("mp top");
        });
        g.fill().open(p);
    }

    private static Quest quest(String id) {
        try {
            return Quest.valueOf(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void openAchievements(Player p) {
        Profile pr = plugin.profiles().get(p.getUniqueId());
        Gui g = new Gui(p, Gui.Texture.PROFILE, "<acc>Erfolge");
        int slot = 10;
        for (Achievement a : Achievement.values()) {
            boolean has = pr.achievements.contains(a.name());
            int v = Math.min(a.goal, a.value.applyAsInt(pr));
            ItemStack it = Items.make(has ? a.icon : Material.GRAY_DYE, null, (has ? "<acc><b>" : "<mut><b>") + a.display,
                    "<mut>" + a.description, has ? "<ok>✔ Freigeschaltet" : Msg.progress(v / (double) a.goal, 15, "acc") + " <dim>" + v + "/" + a.goal,
                    "", "<dim>Belohnung: 100 Coins + 50 XP");
            if (has) Items.glow(it, true);
            g.set(slot, it, null);
            slot++;
            if (slot % 9 == 8) slot += 2;
        }
        g.set(49, Items.model(Items.make(Material.ARROW, null, "<txt>Zurück"), "next"), this::openProfile);
        g.fill().open(p);
    }
}
