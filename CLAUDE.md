# Java Microservices Lab

An e-commerce system built to **learn** microservices and prepare for senior interviews (8 to 10 years of experience). Understanding matters more than finishing. The full plan is in `docs/PLAN.md`.

## Current state

- Phase: **2, second service and direct calls.** The tasks and failing tests are in place. The owner is writing the code.
- Tasks: `docs/tasks/phase-2.md`
- Phase 1 is committed. Its "Break it" steps 2 and 3 are still open.
- Update this section at the end of every phase.

## Working rules

- **The owner writes the main code of every phase. Claude does not.**
  - Claude writes: build files, Docker setup, settings, failing tests, task sheets, explanations and reviews.
  - The owner writes: tables, entities, business logic, endpoints, message handlers, SAGA steps.
  - Boring plumbing with nothing to learn may be written by Claude. Say which parts and why.
  - Exception: Claude finished Phase 1 at the owner's request. It is the reference structure for later phases, which the owner writes.
- **When the owner is stuck, give the smallest help that works:** first a question, then a hint, then pseudocode. Give real code only when they ask for the code.
- Check that every task can be solved before handing it over. Keep that solution out of the project, and say that it exists.
- When the owner says a task is done, run its tests, then review the code: what breaks, what is weak, what an interviewer would attack. Suggest fixes, but do not apply them.
- Never weaken a test to make it pass. If a test is wrong, explain why before changing it.
- Work on one phase at a time, in the order in `docs/PLAN.md`.
- Prepare the next phase only after the owner has finished and committed the current one.
- **Never run `git commit` or `git push`.** Suggest a commit message instead.
- Do not add code for later phases, even as placeholders.
- If the plan turns out to be wrong, say so and propose a change to `docs/PLAN.md` first.
- New ideas go to the backlog at the end of `docs/PLAN.md`, not into the current phase.

## How to explain things

- Use simple English and bullets. Explain a technical term the first time it appears.
- Be direct. Challenge weak ideas and name costs and risks. No praise.
- For each design choice, give the reason, the alternative, and when the alternative wins.

## Versions

Java 25, Spring Boot 4.2.1, Spring Cloud 2026.0.1, Kafka 4.4.0, MySQL 9.7.4, Redis 8.12.2, Maven 3.9.

- Check the web before adding or upgrading anything. Do not trust memory: many examples online are for Spring Boot 3.
- Let the Spring Boot and Spring Cloud version lists choose library versions where they can.
- Never use the `latest` image tag.

## Architecture rules

- A service reads and writes only its own database. No shared tables and no cross-database queries.
- Services share message formats, never entities or business code.
- Database changes go through Flyway scripts. Never edit a script that has been committed.
- Every remote call has a timeout. Retry only calls that are safe to repeat.
- From Phase 8, publish events through the outbox table, never straight after a database save.
- Every Kafka consumer must handle the same message twice without harm.
- One topic per kind of event and one consumer group per service. Use a topic for a single consumer only for commands and retries.
- Every Redis key has an expiry, unless `learning.md` says why not.
- Redis locks prevent wasted work. MySQL protects stock and money.
- Money is `BigDecimal` with a currency, never `double`.
- Failure switches and `/demo` endpoints exist only in the `demo` Spring profile.
- No secrets in the repository.

## Code layout

- Every service uses the packages of `catalog-service`:
  - `controller`: HTTP only. Paths, status codes, input checks.
  - `service`: decisions and transactions.
  - `repository`: database access.
  - `entity`: table rows. Never returned by the API.
  - `dto`: request and response types.
  - `client`: calls to other services, with their timeouts and fallbacks.
  - `exception`: our exceptions, and the one class that turns them into API errors.
- If a service grows several features, split it by feature first and use these packages inside each one.
- Constructor injection. Records for request, response and message types. Entities never leave the service.
- Errors use the standard problem format (RFC 9457).
- Tests that need MySQL, Redis or Kafka use Testcontainers, not H2 or mocks.

## Documents to maintain

Update both files in every phase.

`learning.md`, for each concept:
- Problem it solves
- How it works
- Where it is in the code (link)
- What it costs
- When not to use it

`interview.md`, for each question:
- Short answer
- Senior-level follow-up and answer
- Code link
- Endpoint or command that shows it, and the expected result

Run every endpoint before listing it. If a topic has no demo, label it "theory only".

## A phase is done when

- [ ] The owner has written the tasks, and all tests pass
- [ ] The owner can answer the phase questions in `interview.md` without looking
- [ ] The demo in the plan was run and its real output was shown
- [ ] `learning.md` and `interview.md` are updated
- [ ] Commands and current state in this file are updated
- [ ] The owner did the "break it" steps and wrote down what they saw
- [ ] Claude reviewed the code and suggested a commit message

## Commands

```bash
cp .env.example .env                                         # once
docker compose up -d --wait                                  # start MySQL
./mvnw -pl catalog-service test -Dtest=Task1SchemaTest       # one task
./mvnw test                                                  # all tests, needs Docker
./mvnw -pl catalog-service spring-boot:run                   # http://localhost:8081
./mvnw -pl inventory-service spring-boot:run                 # http://localhost:8082
```
