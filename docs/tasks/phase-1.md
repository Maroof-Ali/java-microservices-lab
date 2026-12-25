# Phase 1: your first service

You build `catalog-service`: products stored in MySQL, with an API to create, read, update and search them.

- **Already here:** build files, MySQL in Docker, settings, an empty application, 19 tests.
- **You write:** everything else, under `catalog-service/src/main`. Class names and structure are your choice, because the tests only use HTTP and the database.
- **Status:** you wrote the table script. Claude wrote the rest at your request, and all 19 tests pass. Answer each "Think first" question from the code, then do "Break it".

## Before you start

Colima needs these two lines in `~/.zshrc`, or every test fails. Open a new terminal after adding them:

```bash
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

Then check the setup. `SetupTest` must pass before you write any code:

```bash
docker compose up -d --wait
./mvnw -pl catalog-service test -Dtest=SetupTest
```

The tests start their own MySQL. The one from `docker compose` is for running the service by hand.

## The API

| Call | Success | Failure |
|---|---|---|
| `POST /api/products` | 201, `Location` header, product | 400, 409 if the SKU exists |
| `GET /api/products/{id}` | 200, product | 404 |
| `PUT /api/products/{id}` | 200, product | 400, 404 |
| `GET /api/products?q=&page=&size=` | 200, page | |

```json
{ "id": 1, "sku": "KB-1", "name": "Mechanical keyboard", "description": "...",
  "price": { "amount": 89.90, "currency": "EUR" } }
```

```json
{ "items": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }
```

- `PUT` takes the same body without `sku`. A SKU never changes.
- A product with no description leaves that field out of the answer.

## Tasks

Do them in order. Run one at a time with `./mvnw -pl catalog-service test -Dtest=<test name>`.

### Task 1. The table: `Task1SchemaTest`

- Write the Flyway script in `src/main/resources/db/migration`.
- Table `products` needs `id`, `sku`, `name`, `description`, `price_amount`, `price_currency`.
- Only `description` may be empty.
- **Think first:** which rules belong in the database, even though your Java code will check them too?

<details><summary>Hint</summary>

- Flyway finds scripts by file name. Look up the pattern: `V`, version, two underscores, description.
- MySQL supports `CHECK` constraints.
</details>

### Task 2. Create and read: `Task2CreateAndReadTest`

- Write the entity, repository, service, controller and the request and response types.
- **Think first:** what goes wrong if you return the entity straight from the controller?

<details><summary>Hint</summary>

- Hibernate checks your entity against the table at startup. If the types differ, the service will not start. Read the message: it names the column.
- If you chose `CHAR(3)` for the currency, Hibernate expects `VARCHAR` until you tell it otherwise.
</details>

### Task 3. Errors: `Task3ErrorsTest`

- Every error uses the standard problem format, `application/problem+json`.
- A 400 for invalid fields also has `errors`, with one entry per bad field, such as `"price.amount"`.
- One test sends 20 identical creates at the same moment. **Predict first:** if you check "does this SKU exist?" and then insert, what do the other 19 callers get?

<details><summary>Hint 1</summary>

Look at `ProblemDetail`, `@RestControllerAdvice` and `ResponseEntityExceptionHandler`.
</details>

<details><summary>Hint 2, for the 20 creates</summary>

Something has to decide the winner. Which part of the system sees all 20 requests, even if you run three copies of this service?
</details>

### Task 4. Update: `Task4UpdateTest`

- `PUT` replaces the whole product. A missing description clears the old one.
- **Think first:** two people edit the same product, and both press save. Who loses, and do they find out? Do not fix it yet. Phase 2 does.

### Task 5. Search: `Task5SearchTest`

- `q` matches any part of the name, in any case.
- The default size is 20. A larger size than 100 becomes 100.
- **Think first:** seven products share one name. How can a product show up on two pages, and another on none?

<details><summary>Hint</summary>

- What decides the order of two rows with the same name?
- `%` and `_` have a meaning in SQL `LIKE`. Check whether your query treats them as ordinary text.
</details>

## Break it

Write down what you expect, then do it. Start the service with `./mvnw -pl catalog-service spring-boot:run`.

1. **Slow failure.** Open one product, run `docker compose stop mysql`, then open it again with `curl -w '%{time_total}\n'`. How long do you wait, and what would 200 waiting users do to this service? Which setting controls it?
2. **Edited history.** Change one character in your applied Flyway script and restart. What happens, and why is that a good thing? Undo it afterwards.
3. **Growing table.** Add 200,000 rows, then compare the time for `?page=0`, `?page=9999`, `?q=keyboard` and `/api/products/1`. Run `EXPLAIN` on the search and find the reason.

```bash
docker compose exec -T mysql sh -c 'mysql -ucatalog -p"$CATALOG_DB_PASSWORD" catalog_db' <<'SQL'
SET SESSION cte_max_recursion_depth = 200000;
INSERT INTO products (sku, name, price_amount, price_currency)
WITH RECURSIVE n AS (SELECT 1 AS i UNION ALL SELECT i + 1 FROM n WHERE i < 200000)
SELECT CONCAT('BULK-', i), CONCAT('Bulk product ', i), 9.99, 'EUR' FROM n;
SQL
```

## Finished?

- `./mvnw test` passes.
- You can answer the Phase 1 questions in `interview.md` aloud, without opening the answers.
- Ask for a review before you commit. Suggested message: `Phase 1: catalog service with create, read, update and search`
