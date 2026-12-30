# Learning notes

Each concept covers the problem, how it works, where it is, what it costs, and when not to use it. "Where" links to the code and names the test that proves it.

## Phase 1. First service

### Layers inside a service

- **Problem:** when HTTP, business rules and SQL sit in one class, you cannot change or test one without the others.
- **How it works:** a request goes controller, service, repository. The controller knows HTTP, the service makes decisions and owns the transaction, the repository talks to MySQL.
- **Where:** [ProductController.java](catalog-service/src/main/java/com/lab/catalog/controller/ProductController.java), [ProductService.java](catalog-service/src/main/java/com/lab/catalog/service/ProductService.java), [ProductRepository.java](catalog-service/src/main/java/com/lab/catalog/repository/ProductRepository.java)
- **Cost:** more files, and classes must be public so the packages can see each other.
- **When not to:** with many features in one service, split by feature first. Otherwise one change touches six distant folders.

### Service boundary

- **Problem:** in a large single application, every team changes the same code and must release together.
- **How it works:** split by business ability, not by technical layer. Catalog owns what a product *is*. It does not know how many are in stock, because stock changes for other reasons and much more often.
- **Where:** [catalog-service](catalog-service)
- **Cost:** a method call becomes a network call, and one transaction becomes several.
- **When not to:** a small team, or a business you do not yet understand. Moving a wrong boundary between services is far harder than moving it between packages.

### Database per service

- **Problem:** when two services share tables, neither can change a column safely.
- **How it works:** each service has its own database and its own user. Others must ask through the API or listen to events.
- **Where:** [01-catalog.sh](infra/mysql/01-catalog.sh). The `catalog` user has rights on `catalog_db` only.
- **Cost:** no joins and no transactions across services. Most of this project exists because of that cost.
- **When not to:** if two services always need the same data in the same transaction, they are probably one service.

### Database change scripts (Flyway)

- **Problem:** nobody knows which changes each database has had.
- **How it works:** numbered scripts run once, in order. Flyway records each one with a checksum in `flyway_schema_history` and refuses to start if an applied script was edited.
- **Where:** [V1__create_product_table.sql](catalog-service/src/main/resources/db/migration/V1__create_product_table.sql), tested by `Task1SchemaTest`. In [application.yaml](catalog-service/src/main/resources/application.yaml), `ddl-auto: validate` lets Hibernate check tables but never change them.
- **Cost:** a mistake needs a new script, not an edit. MySQL cannot roll back most table changes, so a script that fails halfway leaves half its work behind. Keep scripts small.
- **When not to:** throwaway prototypes.

### Rules in the database as well as in Java

- **Problem:** a check in Java looks at the data, and then the data changes before you save.
- **How it works:** a unique or check constraint is applied by the one place that sees every write, however many copies of the service run.
- **Where:** `create` in [ProductService.java](catalog-service/src/main/java/com/lab/catalog/service/ProductService.java), tested by the 20 parallel creates in `Task3ErrorsTest`. It does not ask "does this SKU exist?" first.
- **Cost:** database errors must be translated into useful API errors.
- **When not to:** rules that change often or need data from elsewhere belong in code.

### Separate types for the API and the database

- **Problem:** returning an entity ties your table to your public API. Renaming a column breaks clients, and clients may set fields they should not.
- **How it works:** request and response types are separate from the entity.
- **Where:** [the dto package](catalog-service/src/main/java/com/lab/catalog/dto) and [Product.java](catalog-service/src/main/java/com/lab/catalog/entity/Product.java). `Task2CreateAndReadTest` checks that a client cannot choose the id.
- **Cost:** mapping code.
- **When not to:** small internal tools with one client.

### Money

- **Problem:** `double` cannot hold 0.10 exactly, and an amount without a currency means nothing.
- **How it works:** `BigDecimal` in Java and `DECIMAL(19,4)` in MySQL.
- **Watch out:** 89.90 can come back as 89.9000, because the column keeps four decimals. `equals` says they differ and `compareTo` says they are the same.
- **Where:** [Product.java](catalog-service/src/main/java/com/lab/catalog/entity/Product.java) and [Price.java](catalog-service/src/main/java/com/lab/catalog/dto/Price.java). `Price` rejects a fifth decimal, which MySQL would silently round.
- **When not to:** very fast systems often store whole cents as a `long`.

### One error format

- **Problem:** if every service invents its own errors, every client needs special handling.
- **How it works:** RFC 9457 defines `application/problem+json` with fields such as `status`, `title` and `detail`. You can add your own, such as `errors`.
- **Where:** [ApiExceptionHandler.java](catalog-service/src/main/java/com/lab/catalog/exception/ApiExceptionHandler.java), tested by `Task3ErrorsTest`
- **Cost:** little. The risk is leaking class names or SQL in `detail`.

### Paging

- **Problem:** returning everything works until the table grows.
- **How it works:** `LIMIT` and `OFFSET`, plus a count for the total. The order must be unique, or rows can repeat and vanish between pages.
- **Where:** `search` in [ProductService.java](catalog-service/src/main/java/com/lab/catalog/service/ProductService.java), tested by `Task5SearchTest`
- **Cost:** MySQL reads and throws away every row before the offset, so late pages are slower. The count is often the most expensive part.
- **When not to:** endless scrolling and very large tables. Ask for "the next 20 after this id" instead, which stays fast but cannot jump to page 500.

### Search with LIKE

- **Problem:** `LIKE '%word%'` cannot use a normal index, because an index is sorted by the start of the text.
- **Where:** [ProductRepository.java](catalog-service/src/main/java/com/lab/catalog/repository/ProductRepository.java), and step 3 of "Break it" in the [task sheet](docs/tasks/phase-1.md)
- **Cost:** MySQL reads the whole table for every search.
- **When not to:** beyond small tables, use a full-text index or a search engine.

### Updating without calling save

- **Problem:** the update method changes an object and never calls `save()`, yet the row changes.
- **How it works:** inside a transaction, Hibernate remembers what it loaded. When the transaction ends, it compares and writes the differences. This is called dirty checking.
- **Where:** `update` in [ProductService.java](catalog-service/src/main/java/com/lab/catalog/service/ProductService.java)
- **Cost:** invisible writes. Without `@Transactional` on the method, the same code changes nothing and gives no error.
- **When not to:** changing thousands of rows. Use one `UPDATE` statement.

### Tests against a real MySQL (Testcontainers)

- **Problem:** H2 pretends to be MySQL. It differs in locking, types and error codes, which are exactly the parts that hurt.
- **How it works:** the tests start MySQL 9.7.4 in Docker and Spring connects to it. All test classes share one container.
- **Where:** [MySqlTestConfiguration.java](catalog-service/src/test/java/com/lab/catalog/MySqlTestConfiguration.java)
- **Cost:** a slower start, and Docker must be running.
- **When not to:** pure logic needs no database and no Spring.

### If your job uses Spring Boot 3

- Version 4 split its modules. `spring-boot-starter-web` is now `spring-boot-starter-webmvc`, and Flyway needs its own starter.
- `RestTestClient`, used in these tests, is new in Spring Framework 7.
- Testcontainers 2 renamed its modules, for example `mysql` became `testcontainers-mysql`.

## Phase 2. Second service and direct calls

"Where" names the test until you have written the code. Replace it with a link to your class.

### Overselling (a race on stock)

- **Problem:** two requests both read "1 left", both subtract, and both save 0. One item is sold twice.
- **How it works:** three correct ways:
  - **Pessimistic lock:** `SELECT ... FOR UPDATE`. Others wait in line for the row.
  - **Optimistic lock:** save only if the version is unchanged. On a conflict, load again and retry.
  - **One statement:** `UPDATE ... SET available = available - 1 WHERE sku = ? AND available >= 1`. Zero rows changed means not enough stock.
- **Where:** `Task2ReservationTest`
- **Cost:** a pessimistic lock makes everyone wait while holding a database connection. An optimistic lock causes many retries when everyone wants the same row.
- **When not to:** use optimistic locking when conflicts are rare, such as people editing products. For a popular item, use one statement or a lock.

### Lost update

- **Problem:** two people open the same product and both save. The second silently erases the first.
- **How it works:** the client sends back the version it saw. The service refuses if the row has moved on.
- **Watch out:** `@Version` alone only protects the moment between your load and your save. The user may have loaded the page ten minutes ago, so you must compare the user's version too.
- **Where:** `Phase2Task3LostUpdateTest`
- **Cost:** clients must handle 409 and reload.
- **When not to:** data where the last value is all that matters, such as "last seen at".

### Timeouts

- **Problem:** a service that is slow hurts you more than one that is down. A dead one refuses at once. A slow one keeps your threads.
- **How it works:** each limit covers one kind of waiting:

| Limit | Waits for |
|---|---|
| HTTP connect timeout | The other service to accept the connection |
| HTTP read timeout | The next bytes of the answer |
| Hikari `connection-timeout` | A free connection from the pool. It does **not** limit how long a query runs |
| Query or transaction timeout | The query itself |
| MySQL `innodb_lock_wait_timeout` | A row lock. 50 seconds by default |

- **Where:** `Phase2Task4AvailabilityTest`, and step 2 of "Break it"
- **Cost:** too short, and healthy calls fail on a slow day. Start from the slowest normal answer you measure, then add room.
- **When not to:** never leave one out.

### Threads and pools run out

- **Problem:** Tomcat has 200 request threads by default. If 200 requests wait for something slow, request 201 waits too, even if it needs nothing slow.
- **How it works:** a small pool behind a large one fails first. Hikari has 10 connections by default, so 10 slow queries block every other request that needs MySQL.
- **Where:** step 2 of "Break it"
- **Cost:** a larger pool only moves the queue into MySQL.
- **Virtual threads:** they remove the 200 limit but not the 10 connections. The queue moves, it does not disappear.

### No remote call inside a transaction

- **Problem:** a transaction keeps its database connection until it ends. If you call another service inside it, that service's slowness uses up your connections.
- **How it works:** read from the database, let the connection go, then call.
- **Where:** `noDatabaseConnectionIsHeldWhileWaitingForInventory`
- **Cost:** the two answers are not from the same moment.
- **When not to:** there is no good exception for HTTP calls. Phase 8 deals with "save and also send".

### Retry

- **Problem:** many failures last a few milliseconds.
- **How it works:** try again after a short wait.
- **Where:** `Phase2Task5ResilienceTest`
- **Cost:** retries multiply. If three services in a row each try 3 times, one click becomes 27 calls, exactly when the last service is struggling. Retry in one place only, and add a random wait.
- **When not to:** calls that are not safe to repeat. If the answer to "reserve one" gets lost, a retry reserves two. Phase 5 fixes that with an idempotency key.

### Circuit breaker

- **Problem:** calling a service that keeps failing wastes your time and stops it from recovering.
- **How it works:** closed means calls pass. After too many failures it opens, and calls fail at once. Later it is half-open: a few test calls decide whether it closes again.
- **Where:** `Phase2Task5ResilienceTest`
- **Cost:** each copy of your service has its own breaker and learns separately. A 404 must not count as a failure, or missing products open the circuit.
- **When not to:** when there is no sensible answer to give without the other service.

### Bulkhead

- **Problem:** one slow dependency uses all your threads, and pages that never needed it stop working.
- **How it works:** limit how many calls can wait for it at once. The rest get the fallback immediately.
- **Where:** `onlyTenCallsWaitForInventoryAtTheSameTime`
- **Cost:** another number to choose, and to change as traffic grows.
- **When not to:** if a timeout is short and traffic is low, the timeout is enough.

### Fallback

- **Problem:** what do you show when you do not know?
- **How it works:** give a weaker but honest answer, here `UNKNOWN`.
- **Cost:** it hides failures. Without a metric, nobody notices that inventory has been down for a week. Phase 7 adds that.
- **When not to:** never invent an answer that causes harm, such as "in stock" when you do not know.

## My notes

What did you expect when you broke it, and what happened?

**Phase 2**

1. Frozen inventory:
2. What `connection-timeout` limits:
3. Fifty buyers:
4. Which way did you choose for reservations, and why?

**Phase 1**

1. Slow failure: 
   The first two requests took both Tomcat threads and waited 30 seconds for a connection.
   The abc request started 1 second later, because of sleep 1. It queued for the remaining 29 seconds.
   Once a thread was free, the 400 itself took almost no time.
   - *Added by Claude:*
     - **Expected:** a request that needs no MySQL is not delayed. This was wrong.
     - **Setup:** Tomcat limited to 2 threads (the default is 200), Hikari `connection-timeout` at its default of 30 seconds, MySQL stopped.
     - **Happened:** reading a product took 0.04s with MySQL up, and gave a 500 after 30s with it down. The `abc` request took 29.06s.
     - **Why:** every request needs a Tomcat thread, even one that never touches MySQL. One dead dependency can make the whole service look dead.
     - **Limit the damage:** a shorter timeout frees threads sooner, but they still wait. A circuit breaker stops calling and fails at once.
2. Edited history:
   The database already ran the old script and won't run it again. A new database, such as a colleague's or the test one, would run the edited script.
   We would then have two different tables with the same version number, and nobody would know until something fails in production.
   Flyway refuses a comment too, because a checksum shows only that the file changed, not whether the change matters.
   - *Added by Claude:*
     - **Expected:** the service will not start. This was right.
     - **Happened:** after a column was renamed in V1, startup failed, because the file's checksum no longer matched the one Flyway had saved.
     - **Fix:** restore the file and put the change in a new script, V2. Do not run `repair` to silence the error.
     - **On a live system:** old and new copies run together during a release. Add the new column, write to both, copy the old data, read from the new one, and drop the old column in a later release. This is called expand and contract.
3. Growing table:
   One product is fast because the primary key index leads straight to the row.
   The last page is slowest because MySQL must sort all the rows and pass 199,980 of them to return 20.
   Don't relax because 0.15s looks fine. This is one user, small rows and data already in memory. The work grows with the table, and 50 users at once would compete for the same CPU and 10 connections.
   - *Added by Claude:*
     - **Expected:** no guess was recorded. Write one before the next experiment.
     - **Happened**, with about 200,000 rows:

       | Request | Time |
       |---|---|
       | One product by id | 0.008s |
       | Search "keyboard" | 0.073s |
       | First page | 0.122s |
       | Last page | 0.153s |
       | Search "Bulk" | 0.15s |

     - **Why the first page is slow too:** MySQL still reads and orders all the rows, and a second query counts them. So most of the cost is not the page number.
     - **Why the "keyboard" search is slow:** `LIKE '%keyboard%'` cannot use a normal index to find rows, because the start of the text is unknown. `EXPLAIN` showed `type: ALL` and no key. The read by id showed `const` and `PRIMARY`.
     - **Why it still beats the first page:** very few rows match, so there is almost nothing to sort, and Spring can skip the count when the first page is not full.
     - **Fix:** a full-text index or a search engine for the search, and "the next 20 after this one" for deep pages.
