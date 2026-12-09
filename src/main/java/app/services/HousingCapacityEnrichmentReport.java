package app.services;

import java.util.List;

public record HousingCapacityEnrichmentReport(
        Totals totals,
        Long lastProcessedId,
        boolean hasMore,
        List<Entry> entries,
        String error)
{
    public record Totals(int processed, int updated, int skippedWithError, int cappedToResidents)
    {
    }

    public record Entry(Long housingId, String locationName, Integer oldCapacity, Integer newCapacity,
                        Integer baselineCapacity, String confidence, String reasoning, String error)
    {
    }
}
