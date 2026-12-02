package net.godlycow.org.essc.util;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;

import java.lang.reflect.Method;

// avoids IncompatibleClassChangeError on paper 1.20.x where InventoryView is a class, not an interface
public final class InventoryViewCompat {

    private static Method getTopInventoryMethod;

    private InventoryViewCompat() {
    }

    public static InventoryHolder safeHolder(Inventory inv) {
        if (inv == null) {
            return null;
        }
        try {
            return inv.getHolder();
        } catch (Throwable e) {
            // Folia/Canvas, CraftInventory#getHolder() can access the block behind
            // the inventory, if the region thread doesnt
            // own that block, it throws, so just ignore it to avoid breaking other
            // inventory events

            return null;
        }
    }

    // use reflection to call getTopInventory on the open inventoryView
    public static Inventory getTopInventory(Player player) {
        try {
            Object view = player.getOpenInventory();
            if (getTopInventoryMethod == null) {
                // look it up on InventoryView, not view.getClass(), custom guis use a hidden class that cant be invoked
                getTopInventoryMethod = InventoryView.class.getMethod("getTopInventory");
            }
            return (Inventory) getTopInventoryMethod.invoke(view);
        } catch (Exception e) {
            return null;
        }
    }
}
