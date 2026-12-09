## Cloud deployment

The backend runs in a Docker container on a server (a DigitalOcean droplet). The three databases are **managed cloud
services**; no database runs in a container or on a virtual machine in the cloud (self-hosting is not allowed in the
assignment). The local Docker Compose setup from [Step 2](#step-2-databases-docker) stays the development environment.

```text
                    HTTPS
 Client (Postman, Swagger) ---> Reverse proxy ---> Smart City API (Docker container, droplet)
                                                        |            |             |
                                                   TLS  |       TLS  |        TLS  |
                                                        v            v             v
                                              Managed PostgreSQL  MongoDB Atlas  Neo4j AuraDB
```

| Part | Local development | Cloud |
|---|---|---|
| Backend | `java -jar target/app.jar` or IntelliJ | Docker container built from the [`Dockerfile`](Dockerfile) on the droplet |
| PostgreSQL (source system) | Docker, `docker/docker-compose.yml` | Managed PostgreSQL service |
| MongoDB | Docker | MongoDB Atlas |
| Neo4j | Docker | Neo4j AuraDB |
| Migrator | run on the developer's computer | run **once** from the developer's computer against the cloud databases |
| Settings | `config.properties` and Docker defaults | environment variables in `deploy/.env` |

### Environment variables

The backend and the migrator read all connection settings from environment variables, so the same code runs locally
and in the cloud. [`deploy/.env.example`](deploy/.env.example) is the template for `deploy/.env` (never committed).

| Variable | Used by | Meaning |
|---|---|---|
| `DEPLOYED` | backend | Any value: read the PostgreSQL settings from the environment (set by the `Dockerfile`) |
| `CONNECTION_STR`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | backend | PostgreSQL. The JDBC URL is `CONNECTION_STR + DB_NAME`, so TLS is added as `DB_NAME=smart_city?sslmode=require` |
| `MONGO_URI`, `MONGO_DB` | backend, migrator | MongoDB Atlas connection string and database |
| `NEO4J_URI`, `NEO4J_USER`, `NEO4J_PASSWORD` | backend, migrator | Neo4j AuraDB (`neo4j+s://...`, TLS) |
| `PG_URL`, `PG_USER`, `PG_PASSWORD` | migrator | The cloud PostgreSQL, read as `smartcity_readonly` |
| `ISSUER`, `TOKEN_EXPIRE_TIME`, `SECRET_KEY`, `ADMIN_PASSWORD` | backend | JWT settings and the admin password |

### Set up the cloud databases

1. **PostgreSQL.** Create a managed PostgreSQL server and a database named `smart_city`, and allow connections only
   from the droplet and your own IP address. Load `SQL/schema/database_schema.sql`, `SQL/users/08_users.sql`,
   `SQL/audit/09_citizen_status_audit.sql` and `SQL/events/pg_cron_generate_daily_stats.sql` (the event needs the
   `pg_cron` extension, which the provider must support), then the test data. Change the development passwords in
   `08_users.sql` first.
2. **MongoDB Atlas.** Create a cluster, then in Atlas create the four database users and the custom roles of
   `NoSQL/mongodb/02_users.js` (Atlas manages database users itself), and allow the droplet's and your own IP address
   under Network Access. Create the collections, validators and indexes by running `NoSQL/mongodb/01_collections.js`
   with `mongosh "<MONGO_URI>"`.
3. **Neo4j AuraDB.** Create an instance and save the generated password (it is shown once). Run
   `NoSQL/neo4j/01_constraints.cypher` against it. Neo4j users and roles (`02_users.cypher`, `03_privileges_enterprise.cypher`)
   only work on the AuraDB tiers that support them; otherwise the role rules are kept by the application, as with
   Neo4j Community.

### Migrate the data

The migrator is a one-time migration. Run it from your own computer with the cloud connection settings:

```text
cd migrator
mvn package
$env:PG_URL = "jdbc:postgresql://<postgres-host>:<port>/smart_city?sslmode=require"
$env:PG_USER = "smartcity_readonly"
$env:PG_PASSWORD = "<password>"
$env:MONGO_URI = "<atlas connection string>"
$env:NEO4J_URI = "neo4j+s://<instance-id>.databases.neo4j.io"
$env:NEO4J_PASSWORD = "<aura password>"
java -jar target/migrator.jar
```

Exit code 0 means that the counts of PostgreSQL, MongoDB and Neo4j match. The report with the counts is the
verification of the migration.

### Deploy the backend

On the droplet (Docker and Docker Compose installed):

```text
git clone https://github.com/Gervig/Smart-City.git
cd Smart-City
cp deploy/.env.example deploy/.env        # fill in the real values
docker compose -f deploy/docker-compose.prod.yml up -d --build
docker logs smart-city-api
```

The container listens on port 7070, bound to `127.0.0.1` on the droplet. Put a reverse proxy (Caddy or nginx) with a
TLS certificate in front of it, and open only ports 80 and 443 in the firewall. Swagger documents the three solutions
at `https://<your-domain>/swagger` (`/citizens`, `/mongodb/citizens` and `/neo4j/citizens`).

To update the deployment, run `git pull` and the same `docker compose ... up -d --build` command again.

### Security notes

- Every database allows connections only from the droplet's IP address and the developer's IP address.
- Every connection uses TLS (`sslmode=require`, `mongodb+srv://`, `neo4j+s://`).
- The backend connects to PostgreSQL as `smartcity_app` (least privilege), not as the provider's admin user.
- `deploy/.env` is in `.gitignore`; the repository contains only `deploy/.env.example` with placeholders.

