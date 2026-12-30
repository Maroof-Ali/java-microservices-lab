# Interview questions

Answer aloud before opening an answer. The calls were run against this code. Your ids and times will differ.

Start the service first:

```bash
docker compose up -d --wait
./mvnw -pl catalog-service spring-boot:run
```

## Phase 1. First service

### 1. How do you decide where one service ends and another begins?

<details><summary>Answer</summary>

- **Short:** split by business ability and by what changes together. Each service owns its data.
- **Follow-up: how do you know you got it wrong?** Two services are always released together, one request needs many calls between them, or they need a shared transaction. Then merge them.
- **Code:** [catalog-service](catalog-service). Stock is left out on purpose.
- **See it:** theory only.
</details>

### 2. Why does each service get its own database? Is one shared server cheating?

<details><summary>Answer</summary>

- **Short:** so that a team can change its tables without asking others.
- **Follow-up: one server or many?** Separate databases on one server protect the *data model*. They do not protect you from the server failing or from one service using all its power. Critical services should get their own server.
- **Code:** [01-catalog.sh](infra/mysql/01-catalog.sh)
- **See it:** `docker compose exec mysql sh -c 'mysql -ucatalog -p"$CATALOG_DB_PASSWORD" -e "SHOW DATABASES"'`
- **Expected:** `catalog_db` and MySQL's own `information_schema` and `performance_schema`. Nothing else.
</details>

### 3. Two requests create the same SKU at the same moment. What happens?

<details><summary>Answer</summary>

- **Short:** "check, then insert" lets both pass the check. A unique constraint lets exactly one win, and the loser gets 409.
- **Follow-up: why not `synchronized`?** It works inside one process only. A second copy of the service does not see it.
- **Follow-up: and a Redis lock?** More parts, and it can expire while you still hold it. The constraint is simpler and is always checked.
- **Code:** `create` in [ProductService.java](catalog-service/src/main/java/com/lab/catalog/service/ProductService.java), tested by `Task3ErrorsTest.twentyCreatesAtTheSameMomentGiveOneProductAndNo500s`
- **See it:** run this twice:

```bash
curl -i localhost:8081/api/products -H 'Content-Type: application/json' \
  -d '{"sku":"KB-1","name":"Mechanical keyboard","price":{"amount":"89.90","currency":"EUR"}}'
```

- **Expected:** `201` with `Location: /api/products/1`, then `409` with `{"detail":"SKU KB-1 already exists","status":409,"title":"Conflict"}`
</details>

### 4. How should an API report errors?

<details><summary>Answer</summary>

- **Short:** the right status code and one format everywhere, such as RFC 9457 problem details.
- **Follow-up: what must never be in it?** Stack traces, class names or SQL. Log those with an id, and return the id.
- **Code:** [ApiExceptionHandler.java](catalog-service/src/main/java/com/lab/catalog/exception/ApiExceptionHandler.java)
- **See it:** `curl -i localhost:8081/api/products/999`
- **Expected:** `404` with `{"detail":"Product 999 does not exist","status":404,"title":"Not Found"}`
</details>

### 5. Your list endpoint is fast on page 1 and slow on page 10,000. Why?

<details><summary>Answer</summary>

- **Short:** `OFFSET` makes MySQL read and throw away all earlier rows.
- **Follow-up: how do you fix it?** Page by the last id seen. You lose "jump to page N" and usually the total count.
- **Follow-up: page 1 is slow as well. Why?** Look at the count query, and at sorting on a column with no index.
- **Code:** `search` in [ProductService.java](catalog-service/src/main/java/com/lab/catalog/service/ProductService.java)
- **See it:** add the 200,000 rows from the [task sheet](docs/tasks/phase-1.md), then run `curl -s -o /dev/null -w '%{time_total}\n' 'localhost:8081/api/products?page=9999'` and compare it with `page=0` and `/api/products/1`
- **Measured once:** about 0.25 to 0.30 s for page 9999, 0.22 s for page 0, 0.01 s for one product. Page 0 is slow too, which is the second follow-up.
</details>

### 6. Why is `LIKE '%word%'` slow, and what do you use instead?

<details><summary>Answer</summary>

- **Short:** an index is sorted by the start of the text. With a leading `%` there is no start, so MySQL reads the whole table.
- **Follow-up: when is that fine?** Small tables. Beyond that, use a full-text index, or a search engine if you need ranking and typo handling. A search engine is a second copy of the data that you must keep up to date.
- **Code:** [ProductRepository.java](catalog-service/src/main/java/com/lab/catalog/repository/ProductRepository.java)
- **See it:** `EXPLAIN SELECT * FROM products WHERE name LIKE '%keyboard%'` in MySQL
- **Expected:** `Table scan on products`
</details>

### 7. MySQL stops. What happens to your service?

<details><summary>Answer</summary>

- **Short:** each request waits for a connection from the pool. The default wait is 30 seconds, and then it fails.
- **Follow-up: why is slow failure worse than fast failure?** Waiting requests hold threads and memory, so callers pile up and the failure spreads. Use short timeouts.
- **Follow-up: should a dead database fail the liveness check?** No. Restarting your service does not fix MySQL, and it adds load when MySQL returns.
- **Code:** [application.yaml](catalog-service/src/main/resources/application.yaml). The timeout is left at its default so you can see this.
- **See it:** `docker compose stop mysql`, then `curl -i -w '%{time_total}\n' localhost:8081/api/products/1`
- **Expected:** `500` after about 30 seconds.
</details>

### 8. How do you change a production table safely?

<details><summary>Answer</summary>

- **Short:** small numbered scripts, never edited after they run.
- **Follow-up: how do you rename a column with no downtime?** Not in one step. Add the new column, write to both, copy the old data, read from the new one, then drop the old one in a later release. Phase 13 builds this.
- **Code:** [V1__create_product_table.sql](catalog-service/src/main/resources/db/migration/V1__create_product_table.sql)
- **See it:** edit your applied script and restart.
- **Expected:** the service refuses to start with `Migration checksum mismatch for migration version 1`
</details>

### 9. Why test against a real MySQL and not H2?

<details><summary>Answer</summary>

- **Short:** the bugs that matter are in locking, types and constraint errors, where H2 differs.
- **Follow-up: is that not slow?** Start one container and share it. Keep pure logic in plain unit tests.
- **Code:** [MySqlTestConfiguration.java](catalog-service/src/test/java/com/lab/catalog/MySqlTestConfiguration.java)
- **See it:** `./mvnw -pl catalog-service test -Dtest=SetupTest`
- **Expected:** one test passes, with a MySQL 9.7.4 container started for it.
</details>

### 10. The update method never calls `save()`. Why does it work?

<details><summary>Answer</summary>

- **Short:** the product was loaded inside a transaction, so Hibernate tracks it and writes the changes when the transaction ends.
- **Follow-up: what if you remove `@Transactional`?** The object changes in memory and the row does not. There is no error, which is what makes it dangerous.
- **Follow-up: two people save the same product at once?** The last one wins and the first is never told. Optimistic locking fixes it, in Phase 2.
- **Code:** `update` in [ProductService.java](catalog-service/src/main/java/com/lab/catalog/service/ProductService.java)
- **See it:** create the product from question 3, then:

```bash
curl -i -X PUT localhost:8081/api/products/1 -H 'Content-Type: application/json' \
  -d '{"name":"Quiet keyboard","price":{"amount":"75.50","currency":"EUR"}}'
curl localhost:8081/api/products/1
```

- **Expected:** `200`, and the second call shows the new name and price.
</details>

## Phase 2. Second service and direct calls

These calls need both services running. Results come from a private solution, so names of classes and exact texts may differ in yours. Set the stock before each one:

```bash
curl -X PUT localhost:8082/api/stock/KB-1 -H 'Content-Type: application/json' -d '{"quantity":1}'
```

### 11. Fifty people buy the last item at the same moment. How do you sell it once?

<details><summary>Answer</summary>

- **Short:** make the check and the subtraction one step in the database: `UPDATE ... WHERE available >= 1`, or lock the row first.
- **Follow-up: why not optimistic locking?** It is correct, but with 50 buyers on one row most attempts fail and must retry. Without a retry you turn buyers away while items are left.
- **Follow-up: why not a Redis lock?** It can expire while you still think you hold it. The database must have the last word.
- **Code:** `Task2ReservationTest`
- **See it:**

```bash
seq 50 | xargs -P 50 -I{} curl -s -o /dev/null -w '%{http_code}\n' -X POST localhost:8082/api/stock/KB-1/reservations \
  -H 'Content-Type: application/json' -d '{"quantity":1}' | sort | uniq -c
```

- **Expected:** `1 201` and `49 409`
</details>

### 12. Optimistic or pessimistic locking: how do you choose?

<details><summary>Answer</summary>

- **Short:** by how often people collide. Rarely: optimistic. Constantly on the same row: pessimistic or one atomic statement.
- **Follow-up: can you hold a database lock while a user edits a form?** No. It would keep a connection and a lock for minutes. Send the version to the user and compare it on save.
- **Follow-up: is `@Version` enough for that?** No. It compares with the version you just loaded, not the one the user saw.
- **Code:** `Phase2Task3LostUpdateTest`
- **See it:** create a new product, then run this twice with its id:

```bash
curl -X PUT localhost:8081/api/products/1 -H 'Content-Type: application/json' \
  -d '{"name":"Quiet","price":{"amount":"75.50","currency":"EUR"},"version":0}'
```

- **Expected:** `200` with `"version":1`, then `409`
</details>

### 13. A service you depend on becomes slow. What happens to yours?

<details><summary>Answer</summary>

- **Short:** your threads wait for it. When all of them wait, even pages that do not need it stop answering. The failure spreads.
- **Follow-up: how do you prevent it?** Timeouts first. Then a bulkhead, so it cannot take every thread, and a circuit breaker, so you stop asking.
- **Follow-up: why is slow worse than down?** Down fails in milliseconds. Slow holds your threads for the whole timeout.
- **Code:** `Phase2Task4AvailabilityTest`
- **See it:** step 1 of "Break it" in the [Phase 2 task sheet](docs/tasks/phase-2.md)
- **Expected:** a few answers after about 1 second, then answers in about 0.01 s, all with `"availability":"UNKNOWN"`
- **Why 1 second:** two attempts of 500 ms, plus 50 ms between them.
</details>

### 14. Explain a circuit breaker. How is it different from a retry?

<details><summary>Answer</summary>

- **Short:** a retry hopes the problem is short. A breaker assumes it is not, and stops asking for a while.
- **Follow-up: in what order do they go?** In Resilience4j the retry is on the outside by default, so the breaker counts every attempt. A fallback placed on the inner one hides the failure, and the retry never happens.
- **Follow-up: what should not count as a failure?** 404 and other answers that are the caller's fault.
- **Code:** `Phase2Task5ResilienceTest`
- **See it:** the same call as question 13. After it, unfreeze inventory and wait 5 seconds.
- **Expected:** the product page shows real stock again without a restart.
</details>

### 15. Your Hikari `connection-timeout` is 2 seconds. Can a request still take 10?

<details><summary>Answer</summary>

- **Short:** yes. It limits the wait for a *free connection*, not the query. Once you have the connection, the query can run or wait for a lock much longer.
- **Follow-up: so what limits the query?** A query or transaction timeout. For row locks, MySQL's `innodb_lock_wait_timeout`, 50 seconds by default.
- **Follow-up: would a bigger pool help?** Only if MySQL has spare capacity. If everyone waits for the same lock, more connections means more waiters.
- **Code:** the pool uses its defaults in [application.yaml](inventory-service/src/main/resources/application.yaml)
- **See it:** step 2 of "Break it" in the [Phase 2 task sheet](docs/tasks/phase-2.md)
- **Measured once, with 12 buyers and a 2-second limit:** 10 succeeded after 6.7 s, because they had a connection and waited for the lock. 2 failed after 2.0 s, because no connection was free.
</details>

### 16. Why should you not call another service inside `@Transactional`?

<details><summary>Answer</summary>

- **Short:** the transaction keeps a database connection until it ends. With 10 connections, 10 slow calls block the whole service.
- **Follow-up: and if the call changes something in the other service?** A rollback on your side does not undo it. That is the problem SAGA solves, in Phase 9.
- **Code:** `Phase2Task4AvailabilityTest.noDatabaseConnectionIsHeldWhileWaitingForInventory`
- **See it:** `./mvnw -pl catalog-service test -Dtest=Phase2Task4AvailabilityTest`
- **Expected:** 5 tests pass.
</details>

### 17. Which calls can you retry safely?

<details><summary>Answer</summary>

- **Short:** calls that have the same effect once or many times. `GET` and `PUT` normally are. `POST /reservations` is not.
- **Follow-up: the POST timed out. Did it work?** You cannot know. The request may have been lost, or only the answer.
- **Follow-up: how do you make it safe?** The client sends a unique key and the server remembers it. That is an idempotency key, in Phase 5.
- **See it:** send the same reservation twice with stock for two. The stock drops twice.
</details>

### 18. Should the search page also show availability?

<details><summary>Answer</summary>

- **Short:** not with one call per product. 100 products would mean 100 calls for one page.
- **Follow-up: how would you do it?** One call that takes many SKUs, or keep a copy of the stock status in catalog, updated by events. The copy is a little out of date but does not depend on inventory being up.
- **Code:** theory only. Kafka events arrive in Phase 6.
</details>
