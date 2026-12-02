package world.bentobox.level.objects;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.annotations.Expose;

import world.bentobox.bentobox.database.objects.DataObject;
import world.bentobox.bentobox.database.objects.Table;

/**
 * Periodic top ten reward commands waiting for a player to log in.
 *
 * @author tastybento
 */
@Table(name = "PendingRewards")
public class PendingRewards implements DataObject {

    /**
     * A set of commands to run for the player
     * @param ownerName name to use for [owner]
     * @param commands commands, other placeholders already replaced
     */
    public record Reward(String ownerName, List<String> commands) {
    }

    /**
     * Player UUID
     */
    @Expose
    private String uniqueId = "";

    @Expose
    private List<Reward> rewards;

    /**
     * Constructor for database loading
     */
    public PendingRewards() {
        // Empty
    }

    /**
     * @param playerUUID player UUID
     */
    public PendingRewards(String playerUUID) {
        this.uniqueId = playerUUID;
    }

    @Override
    public String getUniqueId() {
        return uniqueId;
    }

    @Override
    public void setUniqueId(String uniqueId) {
        this.uniqueId = uniqueId;
    }

    /**
     * @return rewards waiting to be run. Never null.
     */
    public List<Reward> getRewards() {
        if (rewards == null) {
            rewards = new ArrayList<>();
        }
        return rewards;
    }
}
