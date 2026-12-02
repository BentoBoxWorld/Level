package world.bentobox.level.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import world.bentobox.level.Level;

/**
 * The reward commands run when a periodic top ten ends. Loaded from rewards.yml.
 *
 * @author tastybento
 */
public class RewardsConfig {

    /**
     * Who receives the reward commands for a placed island
     */
    public enum Recipients {
        /**
         * Only the island owner
         */
        OWNER,
        /**
         * Every island member (member rank and above)
         */
        MEMBERS
    }

    /**
     * Commands for a range of places
     * @param min first place in the range
     * @param max last place in the range
     * @param commands commands
     */
    record PlaceRewards(int min, int max, List<String> commands) {
    }

    private final Recipients recipients;
    private final Map<TopTenPeriod, List<PlaceRewards>> rewards = new EnumMap<>(TopTenPeriod.class);

    /**
     * Empty rewards
     */
    public RewardsConfig() {
        recipients = Recipients.OWNER;
    }

    /**
     * Load rewards
     * @param addon addon, used for logging
     * @param config the loaded rewards.yml
     */
    public RewardsConfig(Level addon, YamlConfiguration config) {
        String r = config.getString("recipients", "OWNER").trim().toUpperCase(Locale.ROOT);
        Recipients parsed;
        try {
            parsed = Recipients.valueOf(r);
        } catch (IllegalArgumentException e) {
            addon.logWarning("rewards.yml: unknown recipients '" + r + "', using OWNER");
            parsed = Recipients.OWNER;
        }
        recipients = parsed;
        for (TopTenPeriod period : TopTenPeriod.values()) {
            ConfigurationSection section = config.getConfigurationSection(period.getKey());
            if (section == null) {
                continue;
            }
            List<PlaceRewards> list = new ArrayList<>();
            for (String key : section.getKeys(false)) {
                int[] range = parseRange(key);
                if (range == null) {
                    addon.logWarning("rewards.yml: '" + period.getKey() + "." + key
                            + "' is not a place or range of places, e.g. 1 or 4-10");
                    continue;
                }
                List<String> commands = section.getStringList(key);
                if (!commands.isEmpty()) {
                    list.add(new PlaceRewards(range[0], range[1], List.copyOf(commands)));
                }
            }
            rewards.put(period, list);
        }
    }

    /**
     * Parse a place (3) or a range of places (4-10)
     * @param key text
     * @return min and max, or null if invalid
     */
    static int[] parseRange(String key) {
        try {
            String[] split = key.trim().split("-");
            if (split.length == 1) {
                int place = Integer.parseInt(split[0].trim());
                return place > 0 ? new int[] { place, place } : null;
            }
            if (split.length == 2) {
                int min = Integer.parseInt(split[0].trim());
                int max = Integer.parseInt(split[1].trim());
                return min > 0 && max >= min ? new int[] { min, max } : null;
            }
        } catch (NumberFormatException e) {
            // Fall through
        }
        return null;
    }

    /**
     * @return who receives the reward commands
     */
    public Recipients getRecipients() {
        return recipients;
    }

    /**
     * Get the commands for a place. If several entries match, e.g. '1' and '1-10',
     * all their commands are returned in file order.
     * @param period period type
     * @param place place, 1 is first
     * @return commands, never null
     */
    public List<String> getCommands(TopTenPeriod period, int place) {
        List<PlaceRewards> list = rewards.get(period);
        if (list == null) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        list.stream().filter(p -> place >= p.min() && place <= p.max()).forEach(p -> result.addAll(p.commands()));
        return result;
    }
}
