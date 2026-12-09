# Smart City API Performance Testing with Apache JMeter

A beginner-friendly guide for running the supplied JMeter test plans.

This guide covers: - Installing Java and Apache JMeter on Windows -
Preparing the Smart City application - Opening and configuring the
supplied `.jmx` files - Running the load, stress and spike tests -
Saving results so the team can compare and visualize them

> **Important:** The supplied JMX files are test plans, not a copy of
> the application. The Smart City backend and its database must be
> running while the tests execute.

------------------------------------------------------------------------

## 1. Before you start

You will need:

-   A Windows computer (the instructions below use Windows and
    PowerShell).
-   The Smart City project and its database configured locally.
-   Java installed.
-   Apache JMeter installed.
-   The team's JMeter files (`.jmx` files).
-   A test account that already exists in the Smart City database.

### Application details used by the supplied plans

The current plans are configured for:

  Setting             Value
  ------------------- -------------------
  Protocol            HTTP
  Server              `localhost`
  Port                `7070`
  Login endpoint      `/api/auth/login`
  Citizens endpoint   `/citizens`
  Login method        POST
  Citizens method     GET

If your backend uses a different host, port or endpoint, update the
relevant HTTP Request samplers in the JMX file before running it.

The backend must be started before JMeter. Check that the API is
reachable, for example by opening:

`http://localhost:7070/swagger`

If Swagger is unavailable, check the backend console and confirm that
the application started successfully.

### Use a test account

The plans log in and extract a JWT token. They do not need to register a
new user during each test.

1.  Create a test account once using the application's registration
    flow, or use an existing approved test account.
2.  Confirm that the account can log in.
3.  Put the correct username and password in the **POST Login** sampler
    in each JMX file.
4.  Do not use a personal account or a real user's credentials.

The registration sampler, if present in a plan, should remain disabled
during performance tests. Registering the same username repeatedly will
eventually return a conflict, and registration traffic is not part of
the workload being measured.

------------------------------------------------------------------------

## 2. Install Java

JMeter is a Java application. A JDK is recommended.

1.  Install a supported Java JDK. Java 17 is a good choice for this
    project and is compatible with the project's Java 17 target.
2.  Open **PowerShell**.
3.  Run:

``` powershell
java -version
```

You should see a Java version in the output.

If PowerShell says that `java` is not recognized, Java may not be on
your PATH. Complete the JDK installation and configure `JAVA_HOME`/PATH,
or use the JMeter startup script after configuring its Java environment.

> JMeter and the Smart City application are separate processes. Check
> the Java version used by JMeter as well as the version used to start
> the backend. The backend's Java configuration does not automatically
> determine JMeter's Java runtime.

------------------------------------------------------------------------

## 3. Install Apache JMeter

1.  Open the official Apache JMeter download page:
    https://jmeter.apache.org/download_jmeter.cgi

2.  Download the **binary** ZIP archive for a stable release.

3.  Extract the ZIP file to a simple directory, for example:

    `C:\Tools\apache-jmeter`

    The extracted folder will normally include a version number, such as
    `apache-jmeter-5.6.x`.

4.  Open the extracted folder, then open its `bin` folder.

5.  Double-click `jmeter.bat`.

JMeter's desktop interface should open.

### Start JMeter from PowerShell (optional)

You can also start it from PowerShell. Adjust the path to match where
you extracted JMeter:

``` powershell
cd C:\Tools\apache-jmeter\bin
.\jmeter.bat
```

### First launch check

In JMeter, you should see a **Test Plan** in the left-hand tree. You are
ready to open the team's test plans.

Official installation and getting-started instructions: -
https://jmeter.apache.org/usermanual/get-started.html -
https://jmeter.apache.org/download_jmeter.cgi

------------------------------------------------------------------------

## 4. Get the team's JMeter test plans

Keep the supplied files together in a folder, for example:

``` text
SmartCity-Performance-Tests/
├── SmartCity_API_Load_Test.jmx
├── SmartCity_API_Stress_Test.jmx
├── SmartCity_API_Spike_Test.jmx
└── results/
```

The `results` folder is where you should save your output files. Do not
overwrite previous test results.

A `.jmx` file is an XML-based JMeter test plan. You do not need to
recreate the test from scratch.

### Open a JMX file

1.  Start JMeter.
2.  Select **File → Open**.
3.  Select the required `.jmx` file.
4.  Expand the tree on the left to inspect the Thread Groups, HTTP
    Request samplers, extractors and listeners.

Before editing, use **File → Save Test Plan As** to make a working copy
if you want to preserve the original shared file.

------------------------------------------------------------------------

## 5. Configure a test plan before running it

Do these checks for each JMX file.

### 5.1 Check the backend address

Expand each HTTP Request sampler, including **POST Login** and **GET
Citizens**.

Check: - Protocol: `http` - Server Name or IP: `localhost` - Port
Number: `7070` - Login path: `/api/auth/login` - Citizens path:
`/citizens`

If the backend is running on another computer, replace `localhost` with
that computer's reachable IP address or hostname. `localhost` always
means the computer running JMeter, not another team member's computer.

### 5.2 Check login credentials

1.  Select **POST Login**.
2.  Open the **Body Data** tab.
3.  Check the JSON body. It should have this structure:

``` json
{
  "username": "YOUR_TEST_USERNAME",
  "password": "YOUR_TEST_PASSWORD"
}
```

Replace the placeholders with the test account credentials. Do not
include quotation marks around the entire JSON body.

The login request should have an HTTP Header Manager with:

  Header name    Value
  -------------- --------------------
  Content-Type   `application/json`
  Accept         `application/json`

### 5.3 Check the token extractor

Under **POST Login**, select the **JSON Extractor**.

It should extract the token from the login response:

  Setting                      Value
  ---------------------------- -------------------
  Names of created variables   `token`
  JSON Path expression         `$.token`
  Match No.                    `1`
  Default value                `TOKEN_NOT_FOUND`

This stores the JWT in the JMeter variable `${token}` for that virtual
user.

### 5.4 Check the protected GET request

Under **GET Citizens**, check the HTTP Header Manager:

  Header name     Value
  --------------- --------------------
  Authorization   `Bearer ${token}`
  Accept          `application/json`

The `Bearer` prefix and the space before `${token}` are important.

### 5.5 Check the results output path

The plans use **Simple Data Writer** to save individual request results
to a JTL/CSV file.

1.  Select **Simple Data Writer**.

2.  Set its filename to a new file in the team's `results` folder.

3.  Give every run a unique filename, for example:

    `stress_20_users_run1.jtl`

4.  Do not reuse a filename if you need to keep the previous run.

The saved CSV should include these fields:

-   Timestamp
-   Elapsed time
-   Label
-   Response code
-   Response message
-   Thread name
-   Success

A sample row looks like:

``` text
1796019480268,4,Get Citizens,200,OK,Baseline traffic 1-1,true
```

The second value (`4`) is the elapsed response time in milliseconds. The
timestamp is in milliseconds since the Unix epoch.

### 5.6 Listeners

The plans may include: - **Aggregate Report** --- summary statistics
such as average, percentiles, throughput and error percentage. -
**Simple Data Writer** --- detailed per-request data saved to a file. -
**View Results Tree** --- useful for debugging individual requests.

Use View Results Tree only for short debugging runs. It can consume
significant memory and affect performance during large tests. Disable it
for measured runs.

Before a GUI run, clear old listener results using the listener's
**Clear** button or **Run → Clear All**. Otherwise, old samples can be
mixed with the new run.

------------------------------------------------------------------------

## 6. The three supplied tests

The test plans have different purposes. Do not treat them as
interchangeable.

### 6.1 Load test

**Purpose:** Measure how the API performs under a range of planned user
loads.

The original load-test series used:

    Virtual users   Ramp-up period   GET Citizens loops per user
  --------------- ---------------- -----------------------------
                5        5 seconds                            10
               10       10 seconds                            10
               40       40 seconds                            10
               60       60 seconds                            10
              100      100 seconds                            10
              150      150 seconds                            10
              200      200 seconds                            10
              300      300 seconds                            10

For each virtual user: 1. JMeter sends one login request. 2. JMeter
extracts the JWT. 3. JMeter sends 10 GET Citizens requests. 4. The
virtual user finishes.

For each run, change the Thread Group's **Number of Threads (users)**
and **Ramp-up period (seconds)** to the required row in the table. The
Loop Controller remains at 10.

The expected request counts are: - Login requests = number of virtual
users. - GET Citizens requests = number of virtual users × 10.

For example, 100 users should produce 100 login requests and 1,000 GET
Citizens requests, assuming the run completes and no requests are
interrupted.

Record the Aggregate Report and keep the JTL file for each run.

### 6.2 Stress test

**Purpose:** Apply sustained traffic and observe where performance
degrades or errors begin.

The stress plan is configured as a sustained test:

  Setting                                 Value for the baseline stress configuration
  ------------------------------------- ---------------------------------------------
  Thread Group                                                            Stress Test
  Number of threads                                        Change for each test point
  Ramp-up                                                                  10 seconds
  Thread Group loop count                        1 (scheduler controls test duration)
  Scheduler / Specify Thread lifetime                                         Enabled
  Duration                                                                120 seconds
  Startup delay                                                             0 seconds
  Loop Controller                                                             Forever
  Login                                                         Once per virtual user
  Repeated request                                                       GET Citizens

Run the plan at different user counts, saving each result separately.
The team's investigation has included 10, 20, 21, 22, 25, 30, 40 and 50
users.

Do not change several settings at once when comparing results. Keep the
duration, ramp-up, endpoint, database configuration and machine
conditions as consistent as possible.

**Important interpretation:** The first user count that produces errors
is an observed failure threshold for this particular test setup. It is
not necessarily the absolute maximum capacity of the application. The
test uses a tight loop with no think time, so each virtual user sends
requests as quickly as the application responds.

### 6.3 Spike test

**Purpose:** Observe how the application reacts to a sudden increase in
traffic and whether it recovers when the extra traffic stops.

The supplied spike plan uses two Thread Groups:

  Thread Group         Users     Ramp-up   Startup delay      Duration
  ------------------ ------- ----------- --------------- -------------
  Baseline traffic         5   5 seconds       0 seconds   120 seconds
  Spike traffic           35    1 second      30 seconds    30 seconds

This creates the intended pattern:

1.  Five baseline users start first.
2.  After 30 seconds, 35 additional users start over approximately one
    second.
3.  The 35 spike users run for 30 seconds and then stop.
4.  The original five baseline users continue until their 120-second
    duration ends.

The planned peak is 40 virtual users in total (5 baseline + 35 spike).
The exact number of actively executing requests can vary as threads
start, finish requests or wait.

The spike Thread Group should use the same login → token extraction →
repeated GET Citizens flow. The baseline and spike groups should have
clearly distinguishable thread names, such as `Baseline traffic` and
`Spike traffic`.

Use a single Aggregate Report if you want an overall summary. Remember
that it combines both Thread Groups; it does not by itself show exactly
when errors happened. Use the timestamp and thread-name fields in the
JTL file to analyze the baseline, spike and recovery periods separately.

------------------------------------------------------------------------

## 7. Running the tests

### 7.1 Start the application first

1.  Start PostgreSQL and make sure the Smart City database is available.
2.  Start the Smart City backend.
3.  Confirm that the backend is listening on port `7070`.
4.  Open Swagger at `http://localhost:7070/swagger`.
5.  Confirm that the test account can log in.

Do not run multiple copies of the backend against the same port.

### 7.2 Do a short functional check

Before a long or high-load run:

1.  Open the relevant JMX file.
2.  Temporarily use a small number of users if necessary.
3.  Run a short test.
4.  Check that POST Login returns HTTP 200.
5.  Check that GET Citizens returns HTTP 200.
6.  Confirm that the JSON Extractor produces a token rather than
    `TOKEN_NOT_FOUND`.

If login fails, check the credentials, backend status and login URL
before starting a performance run.

### 7.3 Run in the JMeter GUI

The GUI is convenient for learning, editing and debugging:

1.  Open the JMX file.
2.  Check the settings and output filename.
3.  Clear old results.
4.  Click the green **Start** button.
5.  Wait for the test to finish.
6.  Inspect the Aggregate Report.
7.  Keep the JTL file and record the test settings.

For substantial performance runs, Apache recommends using command-line
mode rather than the GUI. The GUI and its listeners use computer
resources and can affect the measurements.

### 7.4 Run in command-line mode (recommended for measured runs)

After the plan has been checked in the GUI, open PowerShell and change
to JMeter's `bin` folder. Example:

``` powershell
cd C:\Tools\apache-jmeter\bin
```

Run a test plan in command-line mode:

``` powershell
.\jmeter.bat -n -t "C:\SmartCity-Performance-Tests\SmartCity_API_Stress_Test.jmx" -l "C:\SmartCity-Performance-Tests\results\stress_run.jtl"
```

Change the JMX filename and output filename for the test you are
running. Use a new output filename for every run.

To create an HTML dashboard as well, use:

``` powershell
.\jmeter.bat -n -t "C:\SmartCity-Performance-Tests\SmartCity_API_Stress_Test.jmx" -l "C:\SmartCity-Performance-Tests\results\stress_run.jtl" -e -o "C:\SmartCity-Performance-Tests\results\stress_run_html"
```

The HTML output directory must not already exist. Choose a new folder
name for each report.

> If the JMX file's Simple Data Writer has its own filename configured,
> check that it does not point to an old or shared output file. The `-l`
> option also writes the command-line run's JTL results. Keep output
> paths clear so that runs are not confused.

------------------------------------------------------------------------

## 8. Understanding the results

### Aggregate Report columns

  Column                   Meaning
  ------------------------ ------------------------------------------------
  \# Samples               Number of requests recorded
  Average                  Average response time in milliseconds
  Median                   50th percentile response time
  90% Line                 90th percentile response time
  95% Line                 95th percentile response time
  99% Line                 99th percentile response time
  Min / Max                Fastest and slowest response times
  Error %                  Percentage of requests marked unsuccessful
  Throughput               Requests per second during the measured period
  Received / Sent KB/sec   Approximate response/request data rate

A low average response time does not prove that the system is healthy if
many requests are failing. Always examine error percentage and response
codes alongside response times.

### Common HTTP responses

-   `200 OK`: request succeeded.
-   `400 Bad Request`: request data was invalid or incomplete.
-   `401 Unauthorized`: login credentials or authorization token were
    rejected.
-   `404 Not Found`: requested route was not found.
-   `409 Conflict`: the application returned a conflict response.
    Inspect the response body and backend logs to understand why; do not
    assume every 409 is a database constraint violation.
-   `5xx`: server-side error.

### Important test limitations

-   If JMeter and the backend run on the same computer, they compete for
    CPU, memory and other resources. Results reflect the whole local
    test setup, not only the backend.
-   A configured number of threads is not the same as a fixed
    requests-per-second rate.
-   A tight loop with no timer produces requests as quickly as possible;
    it does not simulate realistic human think time.
-   Run comparisons under similar machine conditions. Close unrelated
    heavy applications and avoid other database-intensive work during a
    run.
-   Repeat important runs, especially around a suspected failure
    threshold.
-   Do not change database pool size between runs unless the purpose is
    specifically to compare pool configurations. Record the pool setting
    used.

------------------------------------------------------------------------

## 9. Save and organize the evidence

Use a separate results file for every run. A suggested structure:

``` text
SmartCity-Performance-Tests/
├── jmx/
│   ├── SmartCity_API_Load_Test.jmx
│   ├── SmartCity_API_Stress_Test.jmx
│   └── SmartCity_API_Spike_Test.jmx
└── results/
    ├── load_5_users.jtl
    ├── load_10_users.jtl
    ├── load_40_users.jtl
    ├── stress_20_users_run1.jtl
    ├── stress_21_users_run1.jtl
    ├── spike_run1.jtl
    └── reports/
```

For each run, record:

-   Date and time
-   Test type
-   JMX filename
-   Number of users / Thread Group settings
-   Ramp-up
-   Duration or loop count
-   Database connection pool setting
-   Machine used (and whether JMeter and backend ran on the same
    machine)
-   Total samples
-   Error percentage
-   Average response time
-   95th percentile response time
-   Throughput
-   Any notable response codes or backend log errors

Keep the `.jmx` files and the raw `.jtl` files. The JMX files document
how the test was configured; the JTL files are the raw evidence of what
happened.

------------------------------------------------------------------------

## 10. Troubleshooting

### JMeter does not start

-   Check `java -version`.
-   Confirm that a supported Java runtime is installed.
-   Start JMeter using `jmeter.bat` from the `bin` directory.
-   Check the console output for Java-related errors.

### Login returns 401

-   Verify the username and password.
-   Confirm that the account exists in the database used by the running
    backend.
-   Check that the login endpoint is `/api/auth/login`.
-   Make sure the request body is valid JSON.

### GET Citizens returns 401

-   Check that the JSON Extractor is under POST Login.
-   Check that its JSONPath expression is `$.token`.
-   Check that the Authorization header is `Bearer ${token}`.
-   Confirm that the login request succeeded.

### GET Citizens returns 404

-   Confirm that the backend is running the expected version.
-   Check the route path in Swagger.
-   Confirm the server and port in the HTTP Request sampler.

### JMeter reports connection refused

-   Confirm that the backend is running.
-   Check the hostname and port.
-   If the backend is on another machine, do not use `localhost`; use
    the backend machine's reachable hostname or IP address.

### JMeter becomes slow or runs out of memory

-   Disable View Results Tree for performance runs.
-   Prefer command-line mode for measured runs.
-   Avoid saving response bodies unless they are specifically needed for
    debugging.
-   Do not run several high-load tests at the same time.

------------------------------------------------------------------------

## 11. Official documentation

-   [Apache JMeter download
    page](https://jmeter.apache.org/download_jmeter.cgi)
-   [Apache JMeter Getting Started
    guide](https://jmeter.apache.org/usermanual/get-started.html)
-   [Apache JMeter User
    Manual](https://jmeter.apache.org/usermanual/index.html)

**Final reminder:** Do a small functional check first, verify the login
and token flow, use a unique results filename, and only then run the
full test.
