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

## My notes

What did you expect when you broke it, and what happened?

1. Slow failure:
2. Edited history:
3. Growing table:
