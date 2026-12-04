package world.bentobox.level.events;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.level.config.TopTenPeriod;
import world.bentobox.level.objects.PeriodTopTen;

/**
 * Fired when a periodic top ten period (e.g. a month) ends in a world, before
 * the reward commands in rewards.yml are run. The ranking holds the final standings,
 * first place first. This event may be fired asynchronously if the period
 * ended while the server was offline.
 *
 * @author tastybento
 */
public class TopTenPeriodEndedEvent extends Event {

    private static final HandlerList handlers = new HandlerList();

    private final World world;
    private final TopTenPeriod period;
    private final String periodId;
    private final List<PeriodTopTen.Entry> ranking;

    /**
     * @param world world
     * @param period the period type
     * @param periodId id of the period that ended, e.g. 2026-11
     * @param ranking final standings, first place first
     */
    public TopTenPeriodEndedEvent(World world, TopTenPeriod period, String periodId, List<PeriodTopTen.Entry> ranking) {
        super(!Bukkit.isPrimaryThread());
        this.world = world;
        this.period = period;
        this.periodId = periodId;
        this.ranking = List.copyOf(ranking);
    }

    /**
     * @return the world
     */
    public World getWorld() {
        return world;
    }

    /**
     * @return the period type, e.g. MONTHLY
     */
    public TopTenPeriod getPeriod() {
        return period;
    }

    /**
     * @return the id of the period that ended, e.g. 2026-11
     */
    public String getPeriodId() {
        return periodId;
    }

    /**
     * @return final standings, first place first
     */
    public List<PeriodTopTen.Entry> getRanking() {
        return ranking;
    }

    @Override
    public @NonNull HandlerList getHandlers() {
        return getHandlerList();
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }
}
