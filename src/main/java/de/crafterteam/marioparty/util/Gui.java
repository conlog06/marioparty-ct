package de.crafterteam.marioparty.util;

import de.crafterteam.marioparty.MarioParty;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Klick-Menü mit eigenem Hintergrund aus dem Resourcepack (Font-Trick: Glyphe im Titel, um 8 px nach links verschoben).
 * Ohne Pack: normaler Titel und graue Glasscheiben. Klicks/Schließen leitet der GameListener weiter.
 */
public final class Gui implements InventoryHolder {

    /** Hintergründe aus assets/marioparty/font/gui.json – Zeichen müssen zu tools/build_pack.py passen. */
    public enum Texture {
        SHOP('\uE000', 4), STAR('\uE001', 3), FIGURE('\uE002', 3), BAG('\uE003', 3), VOTE('\uE004', 3),
        DUEL('\uE005', 3), RANKING('\uE006', 3), DICE('\uE007', 3), INFO('\uE008', 6),
        BRANCH('\uE009', 3), GHOST('\uE00A', 3), PROFILE('\uE00B', 6), COSMETICS('\uE00C', 6), MINIGAME('\uE00D', 3), MGVOTE('\uE00E', 6);

        public final char glyph;
        public final int rows;

        Texture(char glyph, int rows) {
            this.glyph = glyph;
            this.rows = rows;
        }
    }

    private static final Key FONT = Key.key("marioparty", "gui");
    /** -8 px vor der Glyphe, danach zurück auf x=8 (176 px breit + 1 Abstand) */
    private static final String SHIFT_IN = "\uF801", SHIFT_BACK = "\uF802";

    private final Inventory inv;
    private final boolean textured;
    private final Map<Integer, Consumer<Player>> actions = new HashMap<>();
    private Consumer<Player> onClose;
    private boolean silentClose;

    public Gui(Player viewer, Texture tex, String title) {
        this.textured = MarioParty.get().pack().loaded(viewer);
        Component t = Msg.mm(title);
        if (textured) {
            t = Component.text(SHIFT_IN + tex.glyph + SHIFT_BACK).font(FONT).color(NamedTextColor.WHITE)
                    .append(Msg.mm("<#3B2A1A>" + Msg.strip(title)));
        }
        this.inv = Bukkit.createInventory(this, tex.rows * 9, t);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    public Gui set(int slot, ItemStack item, Consumer<Player> action) {
        inv.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        else actions.remove(slot);
        return this;
    }

    /** Leere Plätze füllen: mit Pack unsichtbar (Hintergrund sichtbar), sonst graue Scheiben. */
    public Gui fill() {
        ItemStack pane = Items.model(Items.make(Material.GRAY_STAINED_GLASS_PANE, null, " "), "blank");
        for (int i = 0; i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, pane);
        return this;
    }

    public Gui onClose(Consumer<Player> c) {
        this.onClose = c;
        return this;
    }

    public void open(Player p) {
        MarioParty.get().pack().apply(p, inv);
        p.openInventory(inv);
    }

    /** Schließen ohne den onClose-Callback (z. B. nach einer Auswahl, die selbst weitermacht). */
    public void closeSilently(Player p) {
        silentClose = true;
        p.closeInventory();
    }

    public void click(Player p, int slot) {
        Consumer<Player> a = actions.get(slot);
        if (a != null) a.accept(p);
    }

    public void closed(Player p) {
        if (silentClose) return;
        silentClose = true;
        if (onClose != null) onClose.accept(p);
    }

    public boolean textured() {
        return textured;
    }
}
