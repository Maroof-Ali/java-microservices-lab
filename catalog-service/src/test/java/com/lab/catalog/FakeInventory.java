package com.lab.catalog;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** Pretends to be inventory-service, so the tests can make it slow, broken or healthy on demand. */
@TestConfiguration(proxyBeanMethods = false)
class FakeInventory {

    private static final HttpServer SERVER = start();

    private static final AtomicInteger CALLS = new AtomicInteger();
    private static final AtomicInteger RUNNING = new AtomicInteger();
    private static final AtomicInteger MOST_AT_ONCE = new AtomicInteger();
    private static final AtomicInteger FAILURES_LEFT = new AtomicInteger();

    private static volatile int status = 200;
    private static volatile int available = 5;
    private static volatile Duration delay = Duration.ZERO;

    @Bean
    DynamicPropertyRegistrar inventoryUrl() {
        return properties -> properties.add("inventory.url", () -> "http://localhost:" + SERVER.getAddress().getPort());
    }

    static void hasStock(int quantity) {
        answers(200);
        available = quantity;
    }

    static void answers(int newStatus) {
        status = newStatus;
        delay = Duration.ZERO;
        FAILURES_LEFT.set(0);
        resetCounters();
    }

    static void failsOnceThenHasStock(int quantity) {
        hasStock(quantity);
        FAILURES_LEFT.set(1);
    }

    static void takes(Duration newDelay) {
        hasStock(5);
        delay = newDelay;
    }

    static void resetCounters() {
        CALLS.set(0);
        MOST_AT_ONCE.set(0);
    }

    static int calls() {
        return CALLS.get();
    }

    static int running() {
        return RUNNING.get();
    }

    static int mostAtOnce() {
        return MOST_AT_ONCE.get();
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 200);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/api/stock/", FakeInventory::answer);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void answer(HttpExchange exchange) throws IOException {
        CALLS.incrementAndGet();
        MOST_AT_ONCE.accumulateAndGet(RUNNING.incrementAndGet(), Math::max);
        try (exchange) {
            Thread.sleep(delay);
            int answer = FAILURES_LEFT.getAndUpdate(left -> Math.max(0, left - 1)) > 0 ? 503 : status;
            String sku = exchange.getRequestURI().getPath().substring("/api/stock/".length());
            String body = answer == 200
                    ? "{\"sku\":\"%s\",\"available\":%d}".formatted(sku, available)
                    : "{\"status\":%d}".formatted(answer);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type",
                    answer == 200 ? "application/json" : "application/problem+json");
            exchange.sendResponseHeaders(answer, bytes.length);
            exchange.getResponseBody().write(bytes);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } finally {
            RUNNING.decrementAndGet();
        }
    }
}
