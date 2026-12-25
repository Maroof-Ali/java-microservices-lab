# Java Microservices Lab: Plan

Status: **approved on 23 December 2026.** Phase 0 is done. Phase 1 is written and waiting for your review.

Items marked **[Added]** were not in your request. They are proposed for an engineer with 8 to 10 years of experience. Strike out any you do not want.

## 1. Goal

- Learn why each microservices part exists, what it costs, and how it fails.
- Be able to answer senior interview questions by pointing at running code.
- A working shop is only the vehicle. It is not the goal.

## 2. Domain: e-commerce

Why it fits:

| You want to learn | Where e-commerce needs it |
|---|---|
| SAGA | An order touches stock and payment, which sit in different databases |
| Redis cache | Products are read far more often than they change |
| Redis beyond caching | Carts, rate limits, best-seller ranking |
| Kafka fan-out | One "order confirmed" event interests several services |
| Concurrency | Two people buy the last item at the same moment |

- **Why not banking:** the core of banking is a ledger, which works best inside one database transaction. Splitting it to practise SAGA teaches a bad habit. Caching balances is also a weak example.
- **What we borrow from banking:** safe repeat of payment requests, and an append-only payment ledger.
- **Weakness of e-commerce:** it is the most common demo project, so the domain itself will not impress an interviewer. Your value is in showing the failure cases in section 7.

## 3. Services

| Service | Port | Own MySQL database | Job |
|---|---|---|---|
| `catalog-service` | 8081 | `catalog_db` | Products, prices, best-sellers |
| `inventory-service` | 8082 | `inventory_db` | Stock, reservations |
| `order-service` | 8083 | `order_db` | Cart, orders, SAGA coordinator |
| `payment-service` | 8084 | `payment_db` | Fake payment provider, ledger, refunds |
| `notification-service` | 8085 | `notification_db` | Fake emails, record of handled messages |
| `api-gateway` | 8080 | none | Single entry point, routing, rate limits, login check |
| `discovery-server` | 8761 | none | Service registry (Eureka) |
| `config-server` | 8888 | none | Central settings |

Choices to check:

- **The cart lives inside `order-service`, stored in Redis.** A separate cart service would add a deployment without a new lesson.
- **There is no user service.** Login is handled by Keycloak, an existing identity server. Writing your own login system is a mistake to avoid.
- **One MySQL server with five databases.** Each service gets its own database user that cannot read the others.
  - This enforces "database per service" at the data level and saves laptop memory.
  - It does not isolate failures: if that server stops, all services stop. In production, critical services would get their own server.

## 4. Main flow

```mermaid
flowchart LR
  U[Client] --> G[api-gateway]
  G --> C[catalog-service]
  G --> O[order-service]
  C -->|HTTP: is it in stock?| I[inventory-service]
  O -->|commands| K[(Kafka)]
  K --> I
  K --> P[payment-service]
  I -->|results| K
  P -->|results| K
  K -->|order events| N[notification-service]
  K -->|order events| C
  C --> R[(Redis)]
  O --> R
  G --> R
```

## 5. Versions

Checked on 23 December 2026. Exact patch versions are checked again when a phase first uses them.

| Part | Version | Note |
|---|---|---|
| Java | 25 | Current long-term release. The next is planned for September 2027 |
| Spring Boot | 4.2.1 | Released 17 December 2026 |
| Spring Cloud | 2026.0.1 | Built against Spring Boot 4.2.1 |
| Kafka | 4.4.0 | Same version as the client library in Spring Boot 4.2.1. Runs without ZooKeeper |
| MySQL | 9.7.4 | Long-term release. 26.10 is newer but is a short-support release |
| Redis | 8.12.2 | Newest version on Docker Hub |
| Testcontainers | 2.0.5 | Set by Spring Boot |
| Maven | 3.9.16 | Maven 4 is still a release candidate |

- **Risk:** Spring Boot 4.2 is about a month old, so some outside libraries may lag behind it. Each one is tested before we rely on it.
- **Interview gap:** many companies still run Spring Boot 3. `learning.md` will note where version 3 differs.

Sources: [Spring Boot 4.2.1](https://spring.io/blog/2026/12/17/spring-boot-4-2-1-available-now/), [Spring Cloud 2026.0.1](https://docs.spring.io/spring-cloud-release/reference/2026.0/index.html), [Kafka downloads](https://kafka.apache.org/community/downloads/), [Java roadmap](https://oracle.com/java/technologies/java-se-support-roadmap.html), [MySQL 9.7](https://tecadmin.net/software/mysql/8-4-vs-9-7/). Redis, Maven and Testcontainers versions came from Docker Hub and Maven Central.

## 6. Phases

**You write the main code. Claude prepares the ground.** In each phase, "Build" describes what *you* build.

| Claude provides | You write |
|---|---|
| Build files, Docker setup, settings | Tables, entities, queries |
| Failing tests that describe the behaviour | Business logic and endpoints |
| Task sheet with hints in `docs/tasks/` | Kafka producers and consumers, SAGA steps |
| Explanations, then a critical code review | Notes on what you saw when you broke things |

- The order is: read the concept, write the code, make the tests pass, break it, get a review, commit.
- A phase ends when the tests pass and you can explain it without looking. The next phase is prepared after you commit.
- **The cost:** this is much slower than having the code written for you. That is the price of being able to explain it.

### Core track: everything you asked for

**Phase 0. Basic setup**
- Claude builds: Maven project, MySQL in Docker, one empty service, one test that proves the setup works.
- You make the Initial Commit.
- See it: `GET /actuator/health` on port 8081 says `UP` for the service and for MySQL.

**Phase 1. First service**
- Build: project skeleton, MySQL in Docker, `catalog-service` with create, read, update and paged search.
- Learn: service boundaries, database change scripts (Flyway), one error format, tests against a real MySQL.
- See it: `GET /api/products?page=0`

**Phase 2. Second service and direct calls**
- Build: `inventory-service`. The product page asks it for stock over HTTP.
- Learn: timeouts, retries, circuit breaker, limiting parallel calls, optimistic and pessimistic locking.
- See it: stop inventory, and the product page still loads with "stock unknown". Send 50 parallel requests for the last item, and exactly one succeeds.

**Phase 3. Gateway, registry, central settings**
- Build: `api-gateway`, `discovery-server`, `config-server`, and two copies of inventory.
- Learn: routing, client-side load balancing, changing settings without a rebuild.
- See it: repeated calls through the gateway show different instance ids.
- Note: Kubernetes replaces much of this. Phase 14 shows what survives.

**Phase 4. Redis as a cache**
- Build: caching in `catalog-service`.
- Learn: the first six Redis use cases in section 8.
- See it: the first call reads MySQL and the second reads Redis. A demo endpoint reports hits and misses.

**Phase 5. Redis beyond caching**
- Build: `order-service` with the cart and a basic "place order", plus rate limits at the gateway.
- Learn: the remaining Redis use cases, except best-sellers.
- See it: send the same order twice with one `Idempotency-Key`, and only one order exists.

**Phase 6. Kafka basics**
- Build: order events, `notification-service`, and a best-seller list fed by the same events.
- Learn: topics, partitions, keys, ordering, consumer groups, offsets, rebalancing, lag, and the "topic per consumer" question in section 9.
- See it: one order reaches two services independently. Start a second copy of one service and watch the partitions split.

**Phase 7. Seeing what happens [Added: moved ahead of SAGA]**
- Build: traces, metrics and logs with OpenTelemetry, Prometheus and Grafana.
- Learn: following one request across HTTP and Kafka.
- Why here: debugging a SAGA without traces wastes time.
- See it: one order appears as one trace across three services.

**Phase 8. Reliable Kafka**
- Build: outbox table, duplicate protection in consumers, retry topics, dead-letter topic, versioned message formats.
- Learn: at-least-once delivery, what "exactly once" really covers, the dual-write problem, replication and acknowledgements with three brokers.
- See it: kill `order-service` right after it saves an order, restart it, and the event still goes out. Send a bad message, and the others keep flowing.

**Phase 9. SAGA with a coordinator**
- Build: `payment-service`. `order-service` drives reserve stock, take payment, confirm.
- Learn: undo steps, timeouts, saved SAGA state, the point of no return, half-finished states users can see.
- See it: force a payment failure, and the stock is released. `GET /api/orders/{id}/saga` lists every step.

**Phase 10. SAGA without a coordinator**
- Build: cancel and refund, where each service reacts to events.
- Learn: both SAGA styles side by side in one codebase, and when each becomes a mess.
- See it: cancel an order, and the refund and the restock happen with nobody in charge.

**Phase 11. Security**
- Build: Keycloak login, token checks at the gateway and in each service, service-to-service identity.
- Learn: OAuth2, OpenID Connect, token checks, why "inside the network" is not safe.
- See it: a customer cannot read another customer's order.

### Senior track [Added]

**Phase 12. Tests and delivery**
- Contract tests between services, architecture rules as tests, load tests, a GitHub Actions build.
- Why: senior interviews ask how teams release separately without breaking each other.

**Phase 13. Moving data between services**
- Reading database changes with Debezium, a separate read model for order history (CQRS), rebuilding it by replaying Kafka, changing a table with no downtime.
- Event sourcing is explained but not built. It would change every service for one lesson.

**Phase 14. Kubernetes**
- Local cluster, health checks, rolling updates, clean shutdown, automatic scaling.
- Removes Eureka and shows what replaces it.

**Phase 15. Failure drills and mock interviews**
- Scripted outages that you diagnose from dashboards alone.
- System design questions answered from this codebase, including "when should you not use microservices?"

**A fair place to stop:** Phase 11 covers your full request. Phases 12 to 15 are what separate a senior answer from a mid-level one, so cut them for lack of time, not because they look optional.

## 7. Failure cases you will be able to show

- Overselling the last item
- Slow or dead downstream service
- Popular cache key expiring under load
- Duplicate request and duplicate message
- Crash between saving to MySQL and sending to Kafka
- One bad message blocking a partition
- Payment fails after stock is reserved
- Payment times out, but the money was actually taken

## 8. Redis use cases

| Use case | Where | Main question answered | Phase |
|---|---|---|---|
| Cache-aside | Product details | Why delete the cached value instead of updating it? | 4 |
| Expiry with random spread | Product details | What if 10,000 keys expire together? | 4 |
| Cache stampede protection | Popular product | How do you stop 500 requests hitting MySQL at once? | 4 |
| Caching "not found" | Unknown product ids | How do you stop requests for fake ids? | 4 |
| Write-through and write-behind | Small comparison lab | What can you lose with each? | 4 |
| Memory limit and eviction | Redis settings | Which keys go first when memory is full? | 4 |
| Hash with expiry | Cart | When is Redis the main store, and what is the risk? | 5 |
| Idempotency key | Place order | How do you make a retry safe? | 5 |
| Rate limiting | Gateway | Token bucket or fixed window? | 5 |
| Distributed lock | Expired cart cleanup job | Why is a Redis lock not enough to protect money or stock? | 5 |
| Pub/Sub and Streams | Small comparison lab | When is Redis enough, and when do you need Kafka? | 5 |
| Sorted set | Best-sellers | Why not `ORDER BY` in MySQL? | 6 |

Persistence, replication, Sentinel and Cluster are explained in `learning.md`. They are not run locally.

## 9. Kafka use cases

**You confirmed that you meant one consumer group per service.** That is the normal pattern. A topic per consumer is a different thing, and interviewers do ask about it.

- **Normal:** one topic per kind of event, and one *consumer group* per service. Every group gets every message.
- **Why not a topic per consumer:** the producer would need to know every consumer and write each event several times. That brings back the tight coupling Kafka is meant to remove.
- **Where it is right:** commands meant for one service, such as "reserve this stock", and the retry topics that belong to one consumer.
- You will build both and compare them.

| Use case | Where | Phase |
|---|---|---|
| Publish and subscribe with several groups | `orders.events` to notification and catalog | 6 |
| Sharing work inside one group | Two copies of notification | 6 |
| Order kept by key | All events for one order in one partition | 6 |
| Idle consumers when copies exceed partitions | Lab, including share groups | 6 |
| Rebalancing and manual offset commits | Lab with a slow consumer | 6 |
| Outbox | `order-service` | 8 |
| Retry topics and dead-letter topic | `notification-service` | 8 |
| Changing message formats safely | `orders.events` version 2 | 8 |
| Acknowledgements and replicas | Stop one of three brokers | 8 |
| Kafka transactions and their limits | Lab | 8 |
| Commands to one service | `inventory.commands`, `payment.commands` | 9 |
| Event reactions with no coordinator | Cancel and refund | 10 |
| Replay and compacted topics | Rebuild the read model | 13 |

## 10. How each document is used

- **`learning.md`**, for each concept: the problem, how it works, where it is in the code, what it costs, when not to use it.
- **`interview.md`**, for each question: short answer, senior-level follow-up, link to the code, the endpoint or command that shows it, and the expected result.
- An endpoint goes into `interview.md` only after it has been run. Topics with no demo are labelled "theory only".
- Both files start in Phase 1.

Interview areas: service boundaries, communication, data consistency, SAGA, Kafka, Redis, MySQL locking and isolation, resilience, security, tracing, testing, deployment, Java concurrency including virtual threads, and system design.

## 11. Risks in this approach

- **Reading finished code feels like learning, but is not.** You will recognise the code and still fail to explain it.
  - This is why you write the main code in every phase.
- **The tests give away the target.** Real work does not come with tests that tell you what to build. From Phase 9, you write some of the tests yourself.
- **"All components" and "all interview topics" have no natural end.** This plan is the limit. New topics go to the backlog in section 13.
- **Laptop memory.** The full stack will need roughly 8 to 10 GB for Docker. That is an estimate and will be measured.
  - Your Mac has a Colima folder. If you use Colima, check its memory with `colima list`, since its default is small.
  - Tools are grouped so each phase starts only what it needs.
- **Eight deployables is too many for one developer in real life.** Say so in interviews. We accept it here to practise the problems.

## 12. Decisions

Made by you on 23 December 2026:

1. You write the main code in every phase. On 24 December you asked Claude to finish Phase 1, so that later phases can follow its structure.
2. One MySQL server with a separate database and user per service.
3. The senior track stays. It is looked at again after Phase 11.
4. New topics go to the backlog, not into the current phase.

## 13. Backlog

Empty. Add one line per idea: the topic, why it matters, and which phase it might fit.
