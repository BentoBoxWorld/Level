package world.bentobox.level.objects;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jdt.annotation.Nullable;

import com.google.gson.annotations.Expose;

import world.bentobox.bentobox.database.objects.DataObject;
import world.bentobox.bentobox.database.objects.Table;
import world.bentobox.level.config.TopTenPeriod;

/**
 * The final standings of a periodic top ten (e.g. a month) for one world.
 * Saved when the period ends so that winners can be shown and rewarded.
 *
 * @author tastybento
 */
@Table(name = "PeriodTopTen")
public class PeriodTopTen implements DataObject {

    /**
     * One placing in the standings
     * @param islandId island unique id
     * @param owner UUID of the island owner when the period ended, may be null
     * @param ownerName name of the island owner when the period ended, may be null
     * @param gain levels gained by the island during the period
     */
    public record Entry(String islandId, String owner, String ownerName, long gain) {
    }

    /**
     * World name + "_" + period type + "_" + period id
     */
    @Expose
    private String uniqueId = "";

    @Expose
    private String worldName;

    /**
     * Period type name, e.g. MONTHLY
     */
    @Expose
    private String period;

    @Expose
    private String periodId;

    @Expose
    private long endedAt;

    /**
     * Ranked standings, first place first
     */
    @Expose
    private List<Entry> ranking;

    /**
     * Constructor for database loading
     */
    public PeriodTopTen() {
        // Empty
    }

    /**
     * @param worldName world name
     * @param period period type
     * @param periodId period id
     * @param ranking ranked standings, first place first
     */
    public PeriodTopTen(String worldName, TopTenPeriod period, String periodId, List<Entry> ranking) {
        this.uniqueId = getId(worldName, period, periodId);
        this.worldName = worldName;
        this.period = period.name();
        this.periodId = periodId;
        this.ranking = new ArrayList<>(ranking);
        this.endedAt = System.currentTimeMillis();
    }

    /**
     * Get the database id for a world and period
     * @param worldName world name
     * @param period period type
     * @param periodId period id
     * @return unique id
     */
    public static String getId(String worldName, TopTenPeriod period, String periodId) {
        return worldName + "_" + period.name() + "_" + periodId;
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
     * @return the worldName
     */
    public String getWorldName() {
        return worldName;
    }

    /**
     * @return the period type, or null if unknown
     */
    @Nullable
    public TopTenPeriod getPeriod() {
        return TopTenPeriod.fromString(period);
    }

    /**
     * @return the periodId
     */
    public String getPeriodId() {
        return periodId;
    }

    /**
     * @return when the period ended, epoch millis
     */
    public long getEndedAt() {
        return endedAt;
    }

    /**
     * @return ranked standings, first place first. Never null.
     */
    public List<Entry> getRanking() {
        if (ranking == null) {
            ranking = new ArrayList<>();
        }
        return ranking;
    }
}
