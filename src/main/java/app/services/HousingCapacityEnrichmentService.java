package app.services;

import app.daos.GenericDAO;
import app.entities.Housing;
import app.external.llm.HousingCapacityClient;
import app.external.llm.LlmException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class HousingCapacityEnrichmentService
{
    private static final Logger LOG = LoggerFactory.getLogger(HousingCapacityEnrichmentService.class);

    private final GenericDAO<Housing> housingDAO;
    private final HousingCapacityClient client;
    private final int batchSize;

    public HousingCapacityEnrichmentService(GenericDAO<Housing> housingDAO,
                                            HousingCapacityClient client,
                                            int batchSize)
    {
        this.housingDAO = housingDAO;
        this.client = client;
        int configured = batchSize < 1 ? 5 : batchSize;
        this.batchSize = Math.min(configured, 50);
    }

    public HousingCapacityEnrichmentReport enrich(int limit, long afterId, boolean useRag)
    {
        if (limit < 1 || limit > 200)
        {
            throw new IllegalArgumentException("limit must be between 1 and 200");
        }
        if (afterId < 0)
        {
            throw new IllegalArgumentException("afterId must not be negative");
        }

        // limit + 1 makes hasMore accurate without loading or processing an extra housing.
        List<Housing> candidates = housingDAO.findApartmentCandidates(afterId, limit + 1);
        boolean hasMore = candidates.size() > limit;
        if (candidates.size() > limit)
        {
            candidates = candidates.subList(0, limit);
        }

        int processed = 0;
        int updated = 0;
        int skipped = 0;
        int capped = 0;
        Long lastProcessedId = null;
        List<HousingCapacityEnrichmentReport.Entry> entries = new ArrayList<>();

        for (int start = 0; start < candidates.size(); start += batchSize)
        {
            int batchNumber = (start / batchSize) + 1;
            List<Housing> batch = candidates.subList(start, Math.min(start + batchSize, candidates.size()));
            Instant started = Instant.now();

            // EntityManager reads and resident counts are closed before this LLM call.
            Map<Long, Integer> residentCounts = housingDAO.countAliveResidents(
                    batch.stream().map(Housing::getId).toList());
            List<HousingCapacityClient.HousingInput> inputs = batch.stream()
                    .map(housing -> new HousingCapacityClient.HousingInput(
                            housing.getLocation().getOsmType() + "/" + housing.getLocation().getOsmId(),
                            housing.getNumberOfLevels(),
                            housing.getNumberOfFlats(),
                            housing.getHeight(),
                            null))
                    .toList();

            List<HousingCapacityClient.Estimate> estimates;
            try
            {
                estimates = client.estimate(inputs, useRag);
            }
            catch (LlmException exception)
            {
                Duration duration = Duration.between(started, Instant.now());
                LOG.warn("Housing AI batch {} ids={} updated={} skipped={} durationMs={}",
                        batchNumber,
                        batch.stream().map(Housing::getId).toList(),
                        updated,
                        skipped,
                        duration.toMillis());
                return new HousingCapacityEnrichmentReport(
                        new HousingCapacityEnrichmentReport.Totals(processed, updated, skipped, capped),
                        lastProcessedId,
                        hasMore,
                        List.copyOf(entries),
                        exception.getMessage());
            }

            Map<String, HousingCapacityClient.Estimate> estimatesById = new LinkedHashMap<>();
            if (estimates != null)
            {
                for (HousingCapacityClient.Estimate estimate : estimates)
                {
                    if (estimate != null && estimate.id() != null)
                    {
                        estimatesById.put(estimate.id(), estimate);
                    }
                }
            }

            List<Housing> changed = new ArrayList<>();
            int batchUpdated = 0;
            int batchSkipped = 0;
            for (Housing housing : batch)
            {
                Integer oldCapacity = housing.getCapacity();
                String id = housing.getLocation().getOsmType() + "/" + housing.getLocation().getOsmId();
                HousingCapacityClient.Estimate estimate = estimatesById.get(id);
                String locationName = housing.getLocation().getName();

                if (estimate == null)
                {
                    batchSkipped++;
                    entries.add(new HousingCapacityEnrichmentReport.Entry(
                            housing.getId(), locationName, oldCapacity, null, null, null, null,
                            "missing result"));
                    continue;
                }
                if (estimate.error() != null && !estimate.error().isBlank())
                {
                    batchSkipped++;
                    entries.add(new HousingCapacityEnrichmentReport.Entry(
                            housing.getId(), locationName, oldCapacity, null,
                            estimate.baselineCapacity(), estimate.confidence(),
                            estimate.reasoning(), estimate.error()));
                    continue;
                }
                if (estimate.capacity() == null)
                {
                    batchSkipped++;
                    entries.add(new HousingCapacityEnrichmentReport.Entry(
                            housing.getId(), locationName, oldCapacity, null,
                            estimate.baselineCapacity(), estimate.confidence(),
                            estimate.reasoning(), "missing capacity"));
                    continue;
                }

                int residents = residentCounts.getOrDefault(housing.getId(), 0);
                int estimateCapacity = Math.max(1, estimate.capacity());
                int newCapacity = Math.max(estimateCapacity, residents);
                if (newCapacity > estimateCapacity)
                {
                    capped++;
                }
                housing.setCapacity(newCapacity);
                changed.add(housing);
                batchUpdated++;
                entries.add(new HousingCapacityEnrichmentReport.Entry(
                        housing.getId(), locationName, oldCapacity, newCapacity,
                        estimate.baselineCapacity(), estimate.confidence(),
                        estimate.reasoning(), null));
            }

            if (!changed.isEmpty())
            {
                housingDAO.mergeAllEntities(changed);
            }
            updated += batchUpdated;
            skipped += batchSkipped;
            processed += batch.size();
            lastProcessedId = batch.get(batch.size() - 1).getId();

            Duration duration = Duration.between(started, Instant.now());
            LOG.info("Housing AI batch {} ids={} updated={} skipped={} durationMs={}",
                    batchNumber,
                    batch.stream().map(Housing::getId).toList(),
                    batchUpdated,
                    batchSkipped,
                    duration.toMillis());
        }

        return new HousingCapacityEnrichmentReport(
                new HousingCapacityEnrichmentReport.Totals(processed, updated, skipped, capped),
                lastProcessedId,
                hasMore,
                List.copyOf(entries),
                null);
    }
}
