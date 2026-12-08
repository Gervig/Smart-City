package app.external.llm;

import java.util.List;

/**
 * Asks the local LLM API to estimate how many residents a housing record can hold,
 * based on its (already OSM-enriched) data. The LLM never writes to the database:
 * the caller decides what to do with the estimate.
 */
public interface HousingCapacityClient {

    List<Estimate> estimate(List<HousingInput> buildings) throws LlmException;

    default List<Estimate> estimate(List<HousingInput> buildings, boolean useRag) throws LlmException {
        return estimate(buildings);
    }

    record HousingInput(
            String id,
            Integer numberOfLevels,
            Integer numberOfFlats,
            Double heightMeters,
            Double footprintM2) {
    }

    /**
     * @param id             OSM identity in the form osmType/osmId
     * @param capacity   estimated maximum number of residents, always at least 1
     * @param confidence "low", "medium" or "high" (or "unknown" if the model left it out)
     * @param reasoning  short explanation from the model, useful for the exam demo
     * @param baselineCapacity the API baseline estimate, if supplied
     * @param error per-building API error, if supplied
     */
    record Estimate(String id, Integer capacity, String confidence, String reasoning,
                    Integer baselineCapacity, String error) {
    }
}
