package de.crafterteam.marioparty.game;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Gui;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.util.Msg;
import de.crafterteam.marioparty.world.PartyWorld;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Alle Events: Hotbar-Items, Menüs, Schutz der Welt und Weiterleitung an das laufende Minigame. */
public final class GameListener implements Listener {

    private final MarioParty plugin;

    public GameListener(MarioParty plugin) {
        this.plugin = plugin;
    }

    private GameManager games() {
        return plugin.games();
    }

    private boolean partyWorld(World w) {
        return plugin.boards().partyWorld(w);
    }

    /** Admins im Kreativmodus dürfen außerhalb eines Spiels bauen */
    private boolean admin(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("marioparty.admin") && games().player(p) == null;
    }

    // ── Join / Quit ──────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) plugin.profiles().preload(e.getUniqueId(), e.getName());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent e) {
        if (!de.crafterteam.marioparty.util.TurnierHook.shared()) e.joinMessage(null);
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || plugin.world().world() == null) return;
            plugin.profiles().get(p.getUniqueId()).name = p.getName();
            games().handleJoin(p);
            plugin.progression().join(p);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (!de.crafterteam.marioparty.util.TurnierHook.shared()) e.quitMessage(null);
        games().handleQuit(e.getPlayer());
        plugin.music().forget(e.getPlayer().getUniqueId());
        plugin.profiles().unload(e.getPlayer().getUniqueId());
    }

    // ── Hotbar-Items ─────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        MinigameRunner run = games().runnerOf(p);
        if (run != null) {
            // Bau-Minigames (Überleben): Abbruch anderer Plugins (Lobby-/Bauschutz) aufheben, sonst geht Abbauen/Bauen nicht
            if (run.running() && p.getGameMode() == GameMode.SURVIVAL && e.getAction() != Action.PHYSICAL) e.setCancelled(false);
            if (run.running()) run.minigame().onInteract(p, e);
            if (e.getAction() == Action.PHYSICAL || e.getAction() == Action.RIGHT_CLICK_BLOCK && !admin(p)) {
                // Türen, Truhen, Druckplatten … nicht benutzen (Blöcke setzen bleibt möglich)
                e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            }
            return;
        }
        if (e.getHand() == EquipmentSlot.OFF_HAND) return;
        String tag = Items.tag(e.getItem());
        if (tag != null && (e.getAction().isRightClick() || e.getAction().isLeftClick())) {
            e.setCancelled(true);
            if (e.getAction().isRightClick()) use(p, tag);
            return;
        }
        if (partyWorld(p.getWorld()) && !admin(p)) {
            if (e.getAction() == Action.PHYSICAL || e.getAction() == Action.RIGHT_CLICK_BLOCK) e.setCancelled(true);
        }
    }

    private void use(Player p, String tag) {
        Game g = games().of(p);
        if (g == null) return;
        GamePlayer gp = g.player(p);
        switch (tag) {
            case "figure" -> g.menus().figure(p);
            case "mgvote" -> g.menus().minigameVote(p, 0);
            case "rules" -> g.menus().rules(p);
            case "emote" -> g.menus().emotes(p);
            case "vote_board" -> g.menus().boardVote(p);
            case "vote_rounds" -> g.menus().roundsVote(p);
            case "info" -> g.menus().info(p);
            case "bag" -> g.menus().bag(p);
            case "ranking" -> g.menus().ranking(p);
            case "profile" -> plugin.progression().openProfile(p);
            case "cosmetics" -> plugin.cosmetics().openShop(p);
            case "leave" -> {
                if (de.crafterteam.marioparty.util.TurnierHook.shared()) {
                    // gemeinsamer Server: Spiel verlassen und zurück in die Turnier-Lobby
                    g.leave(p);
                    games().release(p);
                } else if (!plugin.network().toLobby(p)) p.teleport(g.waitingSpawn());
            }
            case "dice" -> {
                Turn t = g.turn();
                if (t != null && gp != null && t.player() == gp) t.roll();
                else if (gp != null) Msg.bar(p, "<mut>Du bist gerade nicht am Zug.");
            }
            default -> {
            }
        }
    }

    /** Springen gegen den Würfelblock */
    @EventHandler
    public void onJump(PlayerJumpEvent e) {
        Player p = e.getPlayer();
        Game g = games().of(p);
        if (g != null && g.intro() != null) {
            GamePlayer me = g.player(p);
            if (me != null) g.intro().jump(me);
            return;
        }
        if (g == null || g.turn() == null) return;
        GamePlayer gp = g.player(p);
        if (gp != null && g.turn().player() == gp && g.runnerOf(p) == null) g.turn().jump();
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        MinigameRunner run = games().runnerOf(e.getPlayer());
        if (run != null && run.running() && e.getHand() == EquipmentSlot.HAND) run.minigame().onInteractEntity(e.getPlayer(), e.getRightClicked());
        if (partyWorld(e.getPlayer().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (partyWorld(e.getPlayer().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    // ── Menüs & Inventar ─────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getInventory().getHolder() instanceof Gui gui) {
            e.setCancelled(true);
            if (e.getClickedInventory() == e.getView().getTopInventory()) gui.click(p, e.getRawSlot());
            return;
        }
        MinigameRunner run = games().runnerOf(p);
        if (run != null && run.running() && p.getGameMode() == GameMode.SURVIVAL && e.getSlotType() != org.bukkit.event.inventory.InventoryType.SlotType.ARMOR)
            return; // Minigames mit Inventar (BedWars, Schnell-Bau)
        if (partyWorld(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Gui) {
            e.setCancelled(true);
            return;
        }
        if (e.getWhoClicked() instanceof Player p && partyWorld(p.getWorld()) && !admin(p) && games().runnerOf(p) == null) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p) || !(e.getInventory().getHolder() instanceof Gui gui)) return;
        if (e.getReason() == InventoryCloseEvent.Reason.OPEN_NEW) return;
        // erst im nächsten Tick: ein neues Menü aus dem Callback darf sich öffnen
        plugin.getServer().getScheduler().runTask(plugin, () -> gui.closed(p));
    }

    /** Rohstoffe (z. B. BedWars-Spawner) im Minigame immer aufheben lassen */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPickup(org.bukkit.event.entity.EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        MinigameRunner run = games().runnerOf(p);
        if (run != null) e.setCancelled(!(run.running() && run.isAlive(p) && p.getGameMode() == GameMode.SURVIVAL));
        else if (partyWorld(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (partyWorld(e.getPlayer().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (partyWorld(e.getPlayer().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    // ── Bewegung ─────────────────────────────────────────────────

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom(), to = e.getTo();
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) return;
        Player p = e.getPlayer();
        MinigameRunner run = games().runnerOf(p);
        if (run != null) {
            if (run.frozen(p) && (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY())) {
                Location back = from.clone();
                back.setYaw(to.getYaw());
                back.setPitch(to.getPitch());
                e.setTo(back);
            }
            return;
        }
        if (p.getGameMode() == GameMode.SPECTATOR && (from.getX() != to.getX() || from.getZ() != to.getZ())) {
            Game ag = games().of(p);
            if (ag != null && ag.wakeAfk(p)) return;
        }
        if (!partyWorld(p.getWorld()) || p.getGameMode() == GameMode.SPECTATOR || admin(p)) return;
        Game g = games().of(p);
        GamePlayer gp = g == null ? null : g.player(p);
        // Aus der Welt gefallen → zurück
        if (g != null && g.intro() != null) {   // Start-Würfeln & Flug-Animation
            Location ws = g.waitingSpawn();
            if (!g.intro().flying(gp) && ws != null && to.getWorld() == ws.getWorld() && to.getY() < ws.getY() - 14) p.teleport(ws);
            return;
        }
        double floor = g != null && g.board() != null && gp != null && !g.state().lobby() ? g.board().field(gp.field).y : PartyWorld.Y;
        if (to.getY() < floor - 14) {
            if (g != null && g.board() != null && gp != null && !g.state().lobby()) p.teleport(g.standLocation(gp));
            else p.teleport(g != null ? g.waitingSpawn() : plugin.world().waitingSpawn(0));
            return;
        }
        // Wer am Zug ist, bleibt auf seinem Feld (springen gegen den Würfel geht) – außer beim Selbst-Laufen
        Turn t = g == null ? null : g.turn();
        if (t != null && gp != null && t.player() == gp && t.phase() != Turn.Phase.WALKING
                && (from.getX() != to.getX() || from.getZ() != to.getZ())) {
            Location back = from.clone();
            back.setYaw(to.getYaw());
            back.setPitch(to.getPitch());
            e.setTo(back);
        }
    }

    // ── Schaden & Hunger ─────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) {
            if (!partyWorld(e.getEntity().getWorld())) return;
            if (e.getEntity().getScoreboardTags().contains("marioparty")) e.setCancelled(true);
            else if (e instanceof EntityDamageByEntityEvent ev) {
                MinigameRunner run = games().runnerAt(e.getEntity().getLocation());
                if (run != null) run.minigame().onEntityDamage(ev);
            }
            return;
        }
        if (!partyWorld(p.getWorld())) return;
        MinigameRunner run = games().runnerOf(p);
        if (run != null && run.running() && run.isAlive(p) && e.getCause() != EntityDamageEvent.DamageCause.FALL
                && e.getCause() != EntityDamageEvent.DamageCause.VOID) {
            // 2-gegen-2: kein Eigenbeschuss
            if (e instanceof EntityDamageByEntityEvent ev) {
                Entity d = ev.getDamager();
                if (d instanceof Projectile pr && pr.getShooter() instanceof Player s) d = s;
                if (d instanceof Player dp && dp != p && run.sameTeam(dp, p)) {
                    e.setCancelled(true);
                    return;
                }
            }
            run.minigame().onDamage(p, e);
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (partyWorld(e.getEntity().getWorld())) e.setCancelled(true);
    }

    // ── Blöcke ───────────────────────────────────────────────────

    /** HIGHEST: im Minigame entscheidet nur das Minigame – auch wenn ein anderes Plugin (Lobby-/Bauschutz) vorher abgebrochen hat */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        MinigameRunner run = games().runnerOf(p);
        if (run != null) {
            boolean ok = run.running() && run.isAlive(p) && run.minigame().onBreak(p, e.getBlock());
            e.setCancelled(!ok);
            if (ok) {
                e.setDropItems(false);
                e.setExpToDrop(0);
            }
            return;
        }
        if (partyWorld(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        MinigameRunner run = games().runnerOf(p);
        if (run != null) {
            boolean ok = run.running() && run.isAlive(p) && run.minigame().onPlace(p, e.getBlockPlaced());
            e.setCancelled(!ok);
            if (ok) e.setBuild(true);
            return;
        }
        if (partyWorld(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        if (!partyWorld(e.getEntity().getWorld())) return;
        MinigameRunner run = games().runnerAt(e.getLocation());
        if (run != null) run.minigame().onExplode(e);
        else e.blockList().clear();
    }

    @EventHandler
    public void onProjectile(ProjectileHitEvent e) {
        if (!partyWorld(e.getEntity().getWorld())) return;
        MinigameRunner run = games().runnerAt(e.getEntity().getLocation());
        if (run != null) run.minigame().onProjectileHit(e);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (!partyWorld(e.getEntity().getWorld()) || e.getEntity() instanceof Player) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        MinigameRunner run = games().runnerAt(e.getEntity().getLocation());
        if (run != null) run.minigame().onEntityDeath(e);
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) {
        if (partyWorld(e.getLocation().getWorld()) && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM
                && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.COMMAND) e.setCancelled(true);
    }

    @EventHandler
    public void onChangeBlock(EntityChangeBlockEvent e) {
        Entity en = e.getEntity();
        if (partyWorld(en.getWorld()) && !(en instanceof Player)) e.setCancelled(true);
    }

    @EventHandler
    public void onDecay(LeavesDecayEvent e) {
        if (partyWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onFade(BlockFadeEvent e) {
        if (partyWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onForm(BlockFormEvent e) {
        if (partyWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onWeather(WeatherChangeEvent e) {
        if (partyWorld(e.getWorld()) && e.toWeatherState()) e.setCancelled(true);
    }
}
