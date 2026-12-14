package app.config;

import app.entities.*;
import app.security.entities.Role;
import app.security.entities.User;
import app.utils.Utils;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.Configuration;
import org.hibernate.service.ServiceRegistry;

import java.util.Properties;

public class HibernateConfig
{

    private static EntityManagerFactory emf;
    private static EntityManagerFactory emfTest;
    private static Boolean isTest = false;

    public static void setTest(Boolean test)
    {
        isTest = test;
    }

    public static Boolean getTest()
    {
        return isTest;
    }

    public static EntityManagerFactory getEntityManagerFactory()
    {
        if (emf == null)
        {
            emf = createEMF(getTest());
        }
        return emf;
    }

    public static EntityManagerFactory getEntityManagerFactoryForTest()
    {
        if (emfTest == null)
        {
            setTest(true);
            emfTest = createEMF(getTest());  // No DB needed for test
        }
        return emfTest;
    }

    // Register Entity classes here for them to be registered with Hibernate
    public static void getAnnotationConfiguration(Configuration configuration)
    {
        configuration.addAnnotatedClass(Role.class);
        configuration.addAnnotatedClass(User.class);
        configuration.addAnnotatedClass(Location.class);
        configuration.addAnnotatedClass(Family.class);
        configuration.addAnnotatedClass(Housing.class);
        configuration.addAnnotatedClass(Citizen.class);
        configuration.addAnnotatedClass(CitizenRelationship.class);
        configuration.addAnnotatedClass(Institution.class);
        configuration.addAnnotatedClass(Company.class);
        configuration.addAnnotatedClass(EducationRecord.class);
        configuration.addAnnotatedClass(Job.class);
    }

    private static EntityManagerFactory createEMF(boolean forTest)
    {
        try
        {
            Configuration configuration = new Configuration();
            Properties props = new Properties();
            // Set the properties
            setBaseProperties(props);
            if (forTest)
            {
                props = setTestProperties(props);
            } else if (System.getenv("DEPLOYED") != null)
            {
                setDeployedProperties(props);
            } else
            {
                props = setDevProperties(props);
            }
            configuration.setProperties(props);
            getAnnotationConfiguration(configuration);

            ServiceRegistry serviceRegistry = new StandardServiceRegistryBuilder()
                    .applySettings(configuration.getProperties())
                    .build();
            SessionFactory sf = configuration.buildSessionFactory(serviceRegistry);
            EntityManagerFactory emf = sf.unwrap(EntityManagerFactory.class);
            return emf;
        } catch (Throwable ex)
        {
            System.err.println("Initial SessionFactory creation failed." + ex);
            throw new ExceptionInInitializerError(ex);
        }
    }

    /* TODO: to change maximum pool size add (if using built-in hibernate):
    props.put("hibernate.connection.pool_size", "10"); // Replaces the default 20
    */
    private static Properties setBaseProperties(Properties props)
    {
        props.put("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        props.put("hibernate.connection.driver_class", "org.postgresql.Driver");
        props.put("hibernate.hbm2ddl.auto",
                  "validate"); // the schema comes from SQL/schema/database_schema.sql; Hibernate only checks it
        props.put("hibernate.current_session_context_class", "thread");
        props.put("hibernate.show_sql", "true");
        props.put("hibernate.format_sql", "true");
        props.put("hibernate.use_sql_comments", "true");
        props.put("hibernate.physical_naming_strategy",
                  "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy");
        props.put("hibernate.connection.provider_class",
                  "org.hibernate.engine.jdbc.connections.internal.DriverManagerConnectionProviderImpl");
        props.put("hibernate.connection.pool_size", "20");
        //        props.put("hibernate.connection.provider_class", "org.hibernate.hikaricp.internal.HikariCPConnectionProvider");
//        // switches from hibernates built-in pools, to hikari
//        props.put("hibernate.hikari.maximumPoolSize", "20");
//        props.put("hibernate.hikari.minimumIdle", "0");
//        props.put("hibernate.hikari.idleTimeout", "60000");
//        props.put("hibernate.hikari.maxLifetime", "240000");
//        props.put("hibernate.hikari.connectionTimeout", "30000");
        return props;
    }

    private static Properties setDeployedProperties(Properties props)
    {
        String DBName = System.getenv("DB_NAME");
        props.setProperty("hibernate.connection.url", System.getenv("CONNECTION_STR") + DBName);
        props.setProperty("hibernate.connection.username", System.getenv("DB_USERNAME"));
        props.setProperty("hibernate.connection.password", System.getenv("DB_PASSWORD"));
        return props;
    }

    private static Properties setDevProperties(Properties props)
    {
        String DBName = Utils.getPropertyValue("DB_NAME", "config.properties");
        String DBUsername = Utils.getPropertyValue("DB_USERNAME", "config.properties");
        String DBPassword = Utils.getPropertyValue("DB_PASSWORD", "config.properties");
        props.put("hibernate.connection.url", "jdbc:postgresql://localhost:5432/" + DBName);
        props.put("hibernate.connection.username", DBUsername);
        props.put("hibernate.connection.password", DBPassword);
        return props;
    }

    private static Properties setTestProperties(Properties props)
    {
        //props.put("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        props.put("hibernate.connection.driver_class", "org.testcontainers.jdbc.ContainerDatabaseDriver");
        props.put("hibernate.connection.url", "jdbc:tc:postgresql:15.3-alpine3.18:///test_db?TC_DAEMON=true");
        props.put("hibernate.connection.username", "postgres");
        props.put("hibernate.connection.password", "postgres");
        props.put("hibernate.archive.autodetection", "class");
        props.put("hibernate.show_sql", "true");
        props.put("hibernate.hbm2ddl.auto", "create-drop"); // update for production
        return props;
    }
}
