package de.crafterteam.marioparty.game;

import de.crafterteam.marioparty.MarioParty;
import de.crafterteam.marioparty.minigame.MinigameRunner;
import de.crafterteam.marioparty.util.Gui;
import de.crafterteam.marioparty.util.Items;
import de.crafterteam.marioparty.world.PartyWorld;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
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
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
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

    private Game game() {
        return plugin.game();
    }

    private static boolean partyWorld(World w) {
        return w != null && PartyWorld.NAME.equals(w.getName());
    }

    /** Admins im Kreativmodus dürfen außerhalb eines Spiels bauen */
    private boolean admin(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("marioparty.admin") && game().player(p) == null;
    }

    // ── Join / Quit ──────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent e) {
        e.joinMessage(null);
        if (game().state() == null) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (e.getPlayer().isOnline() && plugin.world().world() != null) game().handleJoin(e.getPlayer());
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        e.quitMessage(null);
        game().handleQuit(e.getPlayer());
    }

    // ── Hotbar-Items ─────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        MinigameRunner run = game().runnerOf(p);
        if (run != null) {
            if (run.running()) run.minigame().onInteract(p, e);
            if (e.getAction() == Action.PHYSICAL || e.getClickedBlock() != null && !admin(p)) {
                // Türen, Truhen, Druckplatten … nicht benutzen
                if (e.getAction() != Action.LEFT_CLICK_BLOCK) e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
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
        Game g = game();
        GamePlayer gp = g.player(p);
        switch (tag) {
            case "figure" -> g.menus().figure(p);
            case "vote_board" -> g.menus().boardVote(p);
            case "vote_rounds" -> g.menus().roundsVote(p);
            case "info" -> g.menus().info(p);
            case "bag" -> g.menus().bag(p);
            case "ranking" -> g.menus().ranking(p);
            case "leave" -> {
                if (!plugin.network().toLobby(p)) p.teleport(plugin.world().waitingSpawn());
            }
            case "dice" -> {
                Turn t = g.turn();
                if (t != null && gp != null && t.player() == gp) t.roll();
                else if (gp != null) de.crafterteam.marioparty.util.Msg.bar(p, "<mut>Du bist gerade nicht am Zug.");
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent e) {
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
        if (partyWorld(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Gui || e.getWhoClicked() instanceof Player p && partyWorld(p.getWorld()) && !admin(p))
            e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p) || !(e.getInventory().getHolder() instanceof Gui gui)) return;
        if (e.getReason() == InventoryCloseEvent.Reason.OPEN_NEW) return;
        // erst im nächsten Tick: ein neues Menü aus dem Callback darf sich öffnen
        plugin.getServer().getScheduler().runTask(plugin, () -> gui.closed(p));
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
        if (from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ() && from.getY() == to.getY()
                && Math.abs(from.getX() - to.getX()) < 0.01 && Math.abs(from.getZ() - to.getZ()) < 0.01) return;
        Player p = e.getPlayer();
        MinigameRunner run = game().runnerOf(p);
        if (run != null) {
            if (run.frozen(p) && (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY())) {
                Location back = from.clone();
                back.setYaw(to.getYaw());
                back.setPitch(to.getPitch());
                e.setTo(back);
            }
            return;
        }
        if (!partyWorld(p.getWorld()) || p.getGameMode() == GameMode.SPECTATOR || admin(p)) return;
        // Aus der Welt gefallen → zurück
        if (to.getY() < PartyWorld.Y - 12) {
            GamePlayer gp = game().player(p);
            if (game().board() != null && gp != null && !game().state().lobby()) p.teleport(game().standLocation(gp));
            else p.teleport(plugin.world().waitingSpawn());
        }
        // Wer am Zug ist, läuft nicht selbst herum
        Turn t = game().turn();
        GamePlayer gp = game().player(p);
        if (t != null && gp != null && t.player() == gp && (from.getX() != to.getX() || from.getZ() != to.getZ())
                && t.phase() != Turn.Phase.ROLL) {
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
            if (partyWorld(e.getEntity().getWorld()) && e.getEntity().getScoreboardTags().contains("marioparty")) e.setCancelled(true);
            return;
        }
        if (!partyWorld(p.getWorld())) return;
        MinigameRunner run = game().runnerOf(p);
        if (run != null && run.running() && run.isAlive(p) && e.getCause() != EntityDamageEvent.DamageCause.FALL
                && e.getCause() != EntityDamageEvent.DamageCause.VOID) {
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

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        MinigameRunner run = game().runnerOf(p);
        if (run != null) {
            if (!(run.running() && run.isAlive(p) && run.minigame().onBreak(p, e.getBlock()))) e.setCancelled(true);
            else e.setDropItems(false);
            return;
        }
        if (partyWorld(p.getWorld()) && !admin(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (partyWorld(e.getPlayer().getWorld()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        if (!partyWorld(e.getEntity().getWorld())) return;
        MinigameRunner run = game().minigame();
        if (run != null && run.running()) run.minigame().onExplode(e);
        else e.blockList().clear();
    }

    @EventHandler
    public void onProjectile(ProjectileHitEvent e) {
        MinigameRunner run = game().minigame();
        if (run != null && run.running() && partyWorld(e.getEntity().getWorld())) run.minigame().onProjectileHit(e);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (!partyWorld(e.getEntity().getWorld()) || e.getEntity() instanceof Player) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        MinigameRunner run = game().minigame();
        if (run != null && run.running()) run.minigame().onEntityDeath(e);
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
