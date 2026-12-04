package world.bentobox.level.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.beans.IntrospectionException;
import java.beans.PropertyDescriptor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import world.bentobox.bentobox.api.configuration.ConfigEntry;

/**
 * BentoBox reads and writes each config field through the getter and setter named
 * after it, found with {@link PropertyDescriptor}. If they use a different type from
 * the field, the value is written in the wrong form, e.g. enums as
 * {@code !!world.bentobox.level.config.TopTenPeriod {}}, and config.yml no longer loads.
 */
class ConfigSettingsAccessorsTest {

    @Test
    @DisplayName("Every config field's getter and setter use the field's type")
    void accessorsMatchFieldTypes() throws IntrospectionException {
        List<String> checked = new ArrayList<>();
        for (Field field : ConfigSettings.class.getDeclaredFields()) {
            if (!field.isAnnotationPresent(ConfigEntry.class)) {
                continue;
            }
            PropertyDescriptor pd = new PropertyDescriptor(field.getName(), ConfigSettings.class);
            assertNotNull(pd.getReadMethod(), field.getName() + " has no getter");
            assertNotNull(pd.getWriteMethod(), field.getName() + " has no setter");
            assertEquals(field.getGenericType(), pd.getReadMethod().getGenericReturnType(),
                    field.getName() + " getter type");
            assertEquals(field.getGenericType(), pd.getWriteMethod().getGenericParameterTypes()[0],
                    field.getName() + " setter type");
            checked.add(field.getName());
        }
        assertFalse(checked.isEmpty());
    }

    @Test
    @DisplayName("Raw period and view values are parsed by the typed accessors")
    void typedAccessors() {
        ConfigSettings settings = new ConfigSettings();
        settings.setTopTenPeriods(List.of("weekly", "MONTHLY", "nonsense", "WEEKLY"));
        assertEquals(List.of(TopTenPeriod.WEEKLY, TopTenPeriod.MONTHLY), settings.getTrackedTopTenPeriods());
        settings.setTopTenDefaultView("LAST_MONTH");
        assertEquals(TopTenView.LAST_MONTH, settings.getDefaultTopTenView());
        assertEquals("LAST_MONTH", settings.getTopTenDefaultView());
    }
}
