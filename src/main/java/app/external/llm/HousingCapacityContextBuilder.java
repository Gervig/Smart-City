package app.external.llm;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HousingCapacityContextBuilder {
    private HousingCapacityContextBuilder() {
    }

    public static Map<String, Object> build(List<HousingCapacityClient.HousingInput> buildings) {
        return build(buildings, true);
    }

    public static Map<String, Object> build(List<HousingCapacityClient.HousingInput> buildings, boolean useRag) {
        if (buildings == null || buildings.isEmpty() || buildings.size() > 50) {
            throw new IllegalArgumentException("buildings must contain from 1 to 50 entries");
        }

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("requestType", "HOUSING_CAPACITY");
        request.put("useRag", useRag);
        request.put("buildings", buildings.stream().map(HousingCapacityContextBuilder::building).toList());
        return request;
    }

    private static Map<String, Object> building(HousingCapacityClient.HousingInput input) {
        if (input == null || input.id() == null || input.id().isBlank()) {
            throw new IllegalArgumentException("building id is required");
        }
        Map<String, Object> building = new LinkedHashMap<>();
        building.put("id", input.id().trim());
        putInteger(building, "numberOfLevels", input.numberOfLevels(), 1, 60);
        putInteger(building, "numberOfFlats", input.numberOfFlats(), 1, 500);
        putDouble(building, "heightMeters", input.heightMeters(), 1.0, 200.0);
        putDouble(building, "footprintM2", input.footprintM2(), 10.0, 20000.0);
        return building;
    }

    private static void putInteger(Map<String, Object> target, String key, Integer value,
                                   int minimum, int maximum) {
        if (value != null && value >= minimum && value <= maximum) {
            target.put(key, value);
        }
    }

    private static void putDouble(Map<String, Object> target, String key, Double value,
                                  double minimum, double maximum) {
        if (value != null && Double.isFinite(value) && value >= minimum && value <= maximum) {
            target.put(key, value);
        }
    }
}
