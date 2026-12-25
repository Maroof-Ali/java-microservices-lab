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
