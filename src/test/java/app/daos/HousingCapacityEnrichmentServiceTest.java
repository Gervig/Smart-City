package app.daos;

import app.config.HibernateConfig;
import app.entities.Citizen;
import app.entities.Family;
import app.entities.Housing;
import app.entities.Location;
import app.external.llm.HttpHousingCapacityClient;
import app.services.HousingCapacityEnrichmentReport;
import app.services.HousingCapacityEnrichmentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HousingCapacityEnrichmentServiceTest
{
    private static EntityManagerFactory emf;
    private HttpServer server;
    private GenericDAO<Location> locationDAO;
    private GenericDAO<Family> familyDAO;
    private GenericDAO<Housing> housingDAO;
    private GenericDAO<Citizen> citizenDAO;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeAll
    static void initDatabase()
    {
        emf = HibernateConfig.getEntityManagerFactoryForTest();
    }

    @BeforeEach
    void setUp() throws IOException
    {
        locationDAO = new GenericDAO<>(emf, Location.class);
        familyDAO = new GenericDAO<>(emf, Family.class);
        housingDAO = new GenericDAO<>(emf, Housing.class);
        citizenDAO = new GenericDAO<>(emf, Citizen.class);
        try (EntityManager em = emf.createEntityManager())
        {
            em.getTransaction().begin();
            em.createNativeQuery(
                    "TRUNCATE TABLE citizen_relationship, job, education_record, citizen, company, institution, housing, family, location RESTART IDENTITY CASCADE")
                    .executeUpdate();
            em.getTransaction().commit();
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void tearDown()
    {
        if (server != null)
        {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("overwrites apartment capacity by id, caps residents, and skips missing measurements")
    void enrichesApartmentsAndMatchesById() throws Exception
    {
        Location apartmentLocation = location(123L, "way", "Apartment 123");
        Housing apartment = housing(apartmentLocation, "apartment", 1, 5, 30, 15.0);

        Location noMeasurementsLocation = location(124L, "way", "Apartment without measurements");
        Housing noMeasurements = housing(noMeasurementsLocation, "apartment", 2, null, null, null);

        Location houseLocation = location(125L, "node", "House");
        Housing house = housing(houseLocation, "house", 3, 2, null, 7.0);

        Family family = new Family();
        family.setFamilyName("Residents");
        familyDAO.persist(family);
        for (int index = 0; index < 10; index++)
        {
            Citizen citizen = new Citizen();
            citizen.setFamily(family);
            citizen.setStatus("alive");
            citizen.setHousing(apartment);
            citizenDAO.persist(citizen);
        }

        server.createContext("/ai/ask", exchange -> {
            JsonNode request = mapper.readTree(exchange.getRequestBody());
            JsonNode buildings = request.path("buildings");
            assertEquals(1, buildings.size());
            String response = "{\"results\":["
                    + "{\"id\":\"way/123\",\"capacity\":5,\"baselineCapacity\":5,"
                    + "\"confidence\":\"medium\",\"reasoning\":\"estimated\",\"error\":null}]}";
            exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
            exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });

        HttpHousingCapacityClient client = new HttpHousingCapacityClient(
                "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(2));
        HousingCapacityEnrichmentService service =
                new HousingCapacityEnrichmentService(housingDAO, client, 5);

        HousingCapacityEnrichmentReport report = service.enrich(200, 0, true);

        assertEquals(1, report.totals().processed());
        assertEquals(1, report.totals().updated());
        assertEquals(0, report.totals().skippedWithError());
        assertEquals(1, report.totals().cappedToResidents());
        assertEquals(10, housingDAO.findByIdOrThrow(apartment.getId()).getCapacity());
        assertEquals(2, housingDAO.findByIdOrThrow(noMeasurements.getId()).getCapacity());
        assertEquals(3, housingDAO.findByIdOrThrow(house.getId()).getCapacity());

        HousingCapacityEnrichmentReport second = service.enrich(200, 0, true);
        assertEquals(10, housingDAO.findByIdOrThrow(apartment.getId()).getCapacity());
        assertTrue(second.totals().updated() >= 1);
    }

    @Test
    @DisplayName("matches reversed results and reports per-building errors")
    void matchesReversedResultsAndReportsErrors()
    {
        Housing first = housing(location(201L, "way", "First"), "apartment", 1, 5, 20, 12.0);
        Housing second = housing(location(202L, "way", "Second"), "apartment", 1, 4, 10, 10.0);

        server.createContext("/ai/ask", exchange -> {
            String response = "{\"results\":["
                    + "{\"id\":\"way/202\",\"capacity\":null,\"baselineCapacity\":20,"
                    + "\"confidence\":\"low\",\"reasoning\":\"failed\",\"error\":\"bad building\"},"
                    + "{\"id\":\"way/201\",\"capacity\":40,\"baselineCapacity\":35,"
                    + "\"confidence\":\"high\",\"reasoning\":\"matched\",\"error\":null}]}";
            exchange.sendResponseHeaders(200, response.getBytes(StandardCharsets.UTF_8).length);
            exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        HousingCapacityEnrichmentService service = new HousingCapacityEnrichmentService(
                housingDAO,
                new HttpHousingCapacityClient(
                        "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(2)),
                5);

        HousingCapacityEnrichmentReport report = service.enrich(200, 0, true);

        assertEquals(2, report.totals().processed());
        assertEquals(1, report.totals().updated());
        assertEquals(1, report.totals().skippedWithError());
        assertEquals(40, housingDAO.findByIdOrThrow(first.getId()).getCapacity());
        assertEquals(1, housingDAO.findByIdOrThrow(second.getId()).getCapacity());
        assertTrue(report.entries().stream().anyMatch(entry ->
                "bad building".equals(entry.error())));
    }

    private Location location(long osmId, String osmType, String name)
    {
        Location location = new Location();
        location.setOsmId(osmId);
        location.setOsmType(osmType);
        location.setName(name);
        return locationDAO.persist(location);
    }

    private Housing housing(Location location, String type, int capacity,
                            Integer levels, Integer flats, Double height)
    {
        Housing housing = new Housing();
        housing.setLocation(location);
        housing.setHousingType(type);
        housing.setCapacity(capacity);
        housing.setNumberOfLevels(levels);
        housing.setNumberOfFlats(flats);
        housing.setHeight(height);
        return housingDAO.persist(housing);
    }
}
