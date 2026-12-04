package world.bentobox.level.calculators;

import java.lang.reflect.Method;

import org.bukkit.Location;
import org.bukkit.Material;

import world.bentobox.bentobox.BentoBox;

/**
 * Reads UltimateStacker block stacks via reflection.
 * <p>
 * The UltimateStacker API is no longer published to any reachable Maven repository,
 * so it is accessed reflectively rather than as a compile-time dependency. Only call
 * this when the UltimateStacker plugin is enabled.
 */
public class UltimateStackerCalc {

    private static Method getBlockStackManager;
    private static Method getBlock;
    private static Method getAmount;
    private static boolean failed;

    private UltimateStackerCalc() {
        // Utility class
    }

    public static void addStackers(Material material, Location location, Results results, boolean belowSeaLevel,
            int value) {
        int amount = getStackAmount(location);
        if (amount > 0) {
            if (belowSeaLevel) {
                results.underWaterBlockCount.addAndGet((long) amount * value);
                results.uwCount.add(material);
                results.uwPoints.merge(material, (long) amount * value, Long::sum);
            } else {
                results.rawBlockCount.addAndGet((long) amount * value);
                results.mdCount.add(material);
                results.mdPoints.merge(material, (long) amount * value, Long::sum);
            }
        }
    }

    /**
     * @param location block location
     * @return the stack size at this location, or 0 if there is no stack or the API cannot be used
     */
    private static int getStackAmount(Location location) {
        if (failed) {
            return 0;
        }
        try {
            if (getBlockStackManager == null) {
                Class<?> api = Class.forName("com.craftaro.ultimatestacker.api.UltimateStackerApi");
                getBlockStackManager = api.getMethod("getBlockStackManager");
                Class<?> manager = Class.forName("com.craftaro.ultimatestacker.api.stack.block.BlockStackManager");
                getBlock = manager.getMethod("getBlock", Location.class);
                Class<?> stackable = Class.forName("com.craftaro.ultimatestacker.api.utils.Stackable");
                getAmount = stackable.getMethod("getAmount");
            }
            Object stack = getBlock.invoke(getBlockStackManager.invoke(null), location);
            return stack == null ? 0 : (int) getAmount.invoke(stack);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            BentoBox.getInstance().logError("Level: could not read UltimateStacker stacks, disabling hook: " + e);
            return 0;
        }
    }
}
