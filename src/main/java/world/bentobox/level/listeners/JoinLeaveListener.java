package world.bentobox.level.listeners;

import java.util.Objects;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.level.Level;

/**
 * Listens for when players join or leave
 * @author tastybento
 *
 */
public class JoinLeaveListener implements Listener {

    private final Level addon;

    /**
     * @param addon - addon
     */
    public JoinLeaveListener(Level addon) {
        this.addon = addon;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerJoin(PlayerJoinEvent e) {
        saveTopTenPerms(e.getPlayer());
        // If level calc on login is enabled, run through all the worlds and calculate the level
        if (addon.getSettings().isCalcOnLogin()) {
            addon.getPlugin().getAddonsManager().getGameModeAddons().stream()
            .filter(gm -> !addon.getSettings().getGameModes().contains(gm.getDescription().getName()))
            .map(gm -> gm.getIslands().getIsland(gm.getOverWorld(), e.getPlayer().getUniqueId()))
            .filter(Objects::nonNull)
            .forEach(island -> addon.getManager().calculateLevel(e.getPlayer().getUniqueId(), island));
        }
        // Run any top ten rewards that were waiting for this player to log in
        if (addon.getRewardsManager() != null) {
            User user = User.getInstance(e.getPlayer());
            Bukkit.getScheduler().runTaskLater(addon.getPlugin(), () -> {
                if (user.isOnline()) {
                    addon.getRewardsManager().runPending(user);
                }
            }, 40L);
        }

    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerQuit(PlayerQuitEvent e) {
        saveTopTenPerms(e.getPlayer());
    }

    private void saveTopTenPerms(Player player) {
        addon.getPlugin().getAddonsManager().getGameModeAddons().stream()
        .filter(gm -> !addon.getSettings().getGameModes().contains(gm.getDescription().getName()))
        .flatMap(gm -> gm.getIslands().getIslands(gm.getOverWorld(), player.getUniqueId()).stream())
        .filter(island -> player.getUniqueId().equals(island.getOwner()))
        .forEach(island -> addon.getManager().saveTopTenPerm(island, player));
    }

}
