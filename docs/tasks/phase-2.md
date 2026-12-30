# Phase 2: a second service, and what happens when it fails

You build `inventory-service`, which owns stock. Then `catalog-service` asks it "is this in stock?" over HTTP, and keeps working when it gets no answer.

- **Already here:** the empty `inventory-service`, its database script, its settings, and the tests.
- **You write:** everything else. Use the same packages as `catalog-service`: `controller`, `service`, `repository`, `entity`, `dto`, `exception`. Put the class that calls inventory in a new package, `client`.
- **Status at the start:** 41 tests in total, 20 pass and 21 fail. All 41 pass against a private solution, which is not in this project.

## Before you start

Your MySQL volume already exists, so MySQL will not run the new database script by itself. Run it once by hand:

```bash
docker compose up -d --wait
docker compose exec mysql bash /docker-entrypoint-initdb.d/02-inventory.sh
./mvnw -pl inventory-service test -Dtest=SetupTest
```

The password warning is normal. `SetupTest` must pass before you write code.

## The API

**inventory-service, port 8082**

| Call | Body | Success | Failure |
|---|---|---|---|
| `PUT /api/stock/{sku}` | `{"quantity": 7}` | 200 `{"sku":"KB-1","available":7}` | 400 |
| `GET /api/stock/{sku}` | | 200, same shape | 404 |
| `POST /api/stock/{sku}/reservations` | `{"quantity": 2}` | 201 `{"id":1,"sku":"KB-1","quantity":2}` | 400, 404, 409 if not enough is left |

`PUT` creates the stock record if it does not exist.

**Changes in catalog-service**

- Every product answer has a `version`, starting at 0.
- `PUT /api/products/{id}` must send the `version` the user saw. Missing is 400. Out of date is 409.
- `GET /api/products/{id}` also has `availability`: `IN_STOCK`, `OUT_OF_STOCK` or `UNKNOWN`.

## Tasks

### Task 1. Stock: `Task1StockTest`

```bash
./mvnw -pl inventory-service test -Dtest=Task1StockTest
```

- Tables: `stock` with `sku` and `available`, and `reservations` with `id`, `sku` and `quantity`. Add other columns if you want them.
- This repeats Phase 1 on purpose. Try it without copying. If you have to copy, you have found what to study.

### Task 2. Never sell the same item twice: `Task2ReservationTest`

```bash
./mvnw -pl inventory-service test -Dtest=Task2ReservationTest
```

- A reservation lowers `available` and saves a row in `reservations`. Both happen or neither does.
- One test has 50 buyers and 1 item. Another has 50 buyers and 30 items, and exactly 30 must succeed.
- **Predict first:** you read the stock, see 1, subtract, and save 0. What can another request do between your read and your save?
- **Then decide:** there are at least three correct ways. Write down why you chose yours.

<details><summary>Hint 1: the three ways</summary>

- Lock the row while you read it (pessimistic).
- Do not lock, but notice at save time that somebody else changed the row (optimistic). What do you do then, if items are still left?
- Let one SQL statement do the check and the subtraction together.
</details>

<details><summary>Hint 2: only the 30-item test fails</summary>

You turn buyers away because of a conflict, not because the stock ran out. Those are different answers.
</details>

### Task 3. The lost update: `Phase2Task3LostUpdateTest`

```bash
./mvnw -pl catalog-service test -Dtest=Phase2Task3LostUpdateTest
```

- This is the problem left open in Phase 1: two people edit one product, and the last save silently wins.
- You need a new Flyway script. Do not edit the first one.
- **Think first:** why does optimistic locking suit people editing products, but suit 50 buyers and one item less well?

<details><summary>Hint 1</summary>

Look at `@Version`. Then ask which version Hibernate compares with: the one the user saw, or the one you loaded a millisecond ago?
</details>

<details><summary>Hint 2: the answer shows the old version number</summary>

When does Hibernate increase the version: when you change the object, or when it sends the `UPDATE`?
</details>

### Task 4. Ask inventory, safely: `Phase2Task4AvailabilityTest`

```bash
./mvnw -pl catalog-service test -Dtest=Phase2Task4AvailabilityTest
```

- Use `RestClient`. The address is in the setting `inventory.url`.
- Connect timeout: 200 ms. Read timeout: 500 ms.
- If inventory is slow, broken or gone, the product page still answers 200 with `UNKNOWN`.
- 404 from inventory means `OUT_OF_STOCK`. It is an answer, not a failure.
- Only the single-product page asks. **Think first:** what would happen if the search page asked for each of its 100 products?
- One test checks that no database connection is held while you wait for inventory. **Predict:** does your current `get` method pass it?

<details><summary>Hint for the connection test</summary>

When does a `@Transactional` method borrow its connection, and when does it give it back? Where is your HTTP call in between?
</details>

### Task 5. Retry, circuit breaker, bulkhead: `Phase2Task5ResilienceTest`

```bash
./mvnw -pl catalog-service test -Dtest=Phase2Task5ResilienceTest
```

Resilience4j is already in the build file. Name the instance `inventory` and put the numbers in `application.yaml`:

| Tool | Setting |
|---|---|
| Retry | 2 attempts in total, 50 ms apart |
| Circuit breaker | Looks at the last 10 calls. Opens at 50% failures. Tries again after 5 seconds |
| Bulkhead | At most 10 calls to inventory at the same time |

- **Think first:** why is it safe to retry this call, but not `POST .../reservations`?

<details><summary>Hint 1: the retry never happens</summary>

The three annotations wrap each other in a fixed order. If an inner one already returns the fallback value, what does the outer one see? Look up the default order.
</details>

<details><summary>Hint 2: what should not be retried</summary>

If the circuit is open or the bulkhead is full, does trying again 50 ms later help anybody?
</details>

<details><summary>Hint 3: the annotations do nothing</summary>

They work through a Spring proxy. A method that calls another method in the same class does not go through it.
</details>

## Break it

Write down what you expect first. Start each service in its own terminal:

```bash
./mvnw -pl inventory-service spring-boot:run
```
```bash
./mvnw -pl catalog-service spring-boot:run
```

Create product `KB-1` if you do not have it, find its id, and give it stock:

```bash
curl 'localhost:8081/api/products?q=keyboard'
curl -X PUT localhost:8082/api/stock/KB-1 -H 'Content-Type: application/json' -d '{"quantity":100}'
```

### 1. Frozen is worse than dead

Freeze inventory. It still accepts connections but never answers:

```bash
kill -STOP $(lsof -ti tcp:8082 -sTCP:LISTEN)
for i in 1 2 3 4 5 6 7 8 9 10; do curl -s -o /dev/null -w '%{time_total}\n' localhost:8081/api/products/1; done
kill -CONT $(lsof -ti tcp:8082 -sTCP:LISTEN)
```

- Why do the times suddenly drop?
- Why is the first number about 1 second, when the read timeout is 500 ms?

### 2. What `connection-timeout` really limits

This checks your answer about 200 waiting users. Restart inventory with a 2-second limit and only 10 request threads:

```bash
./mvnw -pl inventory-service spring-boot:run -Dspring-boot.run.arguments="--spring.datasource.hikari.connection-timeout=2000 --server.tomcat.threads.max=10"
```

In a second terminal, hold a lock on one row for 15 seconds:

```bash
docker compose exec mysql sh -c 'mysql -uinventory -p"$INVENTORY_DB_PASSWORD" inventory_db -e "START TRANSACTION; SELECT * FROM stock WHERE sku=\"KB-1\" FOR UPDATE; SELECT SLEEP(15); COMMIT"'
```

In a third terminal, straight away, send 10 buyers and then a request that does not need MySQL at all:

```bash
for i in $(seq 10); do curl -s -o /dev/null -w "buyer %{http_code} %{time_total}\n" -X POST localhost:8082/api/stock/KB-1/reservations -H 'Content-Type: application/json' -d '{"quantity":1}' & done; sleep 1; curl -s -o /dev/null -w 'no database %{http_code} %{time_total}\n' localhost:8082/nope; wait
```

- The limit is 2 seconds. Why did the buyers wait far longer and still succeed?
- `/nope` does not touch the database. Why was it slow?
- Run it again without `--server.tomcat.threads.max=10` and with 12 buyers. Which requests fail after 2 seconds, and what were they waiting for?

### 3. Fifty real buyers

```bash
curl -X PUT localhost:8082/api/stock/KB-1 -H 'Content-Type: application/json' -d '{"quantity":1}'
seq 50 | xargs -P 50 -I{} curl -s -o /dev/null -w '%{http_code}\n' -X POST localhost:8082/api/stock/KB-1/reservations -H 'Content-Type: application/json' -d '{"quantity":1}' | sort | uniq -c
```

## Finished?

- `./mvnw test` passes all 41 tests.
- Your notes at the end of `learning.md` are filled in.
- You can answer the Phase 2 questions in `interview.md` aloud.
- Ask for a review before you commit. Suggested message: `Phase 2: inventory service, reservations, and safe calls between services`
