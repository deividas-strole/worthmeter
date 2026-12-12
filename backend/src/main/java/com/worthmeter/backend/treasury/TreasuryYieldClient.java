package com.worthmeter.backend.treasury;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.stereotype.Component;

@Component
final class TreasuryYieldClient {
    private static final String FEED = "https://home.treasury.gov/resource-center/data-chart-center/"
            + "interest-rates/pages/xml?data=daily_treasury_yield_curve&field_tdr_date_value=";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    static final int MAX_BODY_BYTES = 2 * 1024 * 1024;

    private final HttpClient http;
    private final Clock clock;

    TreasuryYieldClient(HttpClient http, Clock clock) {
        this.http = http;
        this.clock = clock;
    }

    Feed fetch(int year) {
        URI source = URI.create(FEED + year);
        HttpRequest request = HttpRequest.newBuilder(source)
                .header("Accept", "application/atom+xml, application/xml")
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        var pending = http.sendAsync(request, info -> info.statusCode() == 200
                ? new BoundedBody() : HttpResponse.BodySubscribers.replacing(new byte[0]));

        HttpResponse<byte[]> response;
        try {
            // Bound the entire download as well as the wait for response headers.
            response = pending.get(REQUEST_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new TreasuryYieldException("Treasury yield request was interrupted.", Instant.MIN, e);
        } catch (TimeoutException e) {
            pending.cancel(true);
            throw new TreasuryYieldException("Treasury yield request timed out.", Instant.MIN, e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof TreasuryYieldException failure) {
                throw failure;
            }
            throw new TreasuryYieldException("Treasury yield request failed.", Instant.MIN, e.getCause());
        }

        Instant receivedAt = clock.instant();
        if (response.statusCode() != 200) {
            Instant retryAt = response.headers().firstValue("Retry-After")
                    .map(value -> retryDeadline(value, receivedAt)).orElse(Instant.MIN);
            throw new TreasuryYieldException("Treasury yield feed returned HTTP " + response.statusCode() + ".",
                    retryAt, null);
        }
        return new Feed(source, receivedAt, response.body());
    }

    private static Instant retryDeadline(String header, Instant receivedAt) {
        String value = header.strip();
        if (value.matches("[0-9]+")) {
            try {
                return receivedAt.plusSeconds(Long.parseLong(value));
            } catch (DateTimeException | ArithmeticException | NumberFormatException e) {
                return Instant.MAX;
            }
        }
        try {
            return ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (DateTimeParseException e) {
            return Instant.MIN;
        }
    }

    record Feed(URI source, Instant retrievedAt, byte[] xml) {}

    static final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> delegate = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private long bytes;
        private boolean failed;

        @Override
        public CompletionStage<byte[]> getBody() {
            return delegate.getBody();
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            delegate.onSubscribe(subscription);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            if (failed) {
                return;
            }
            for (ByteBuffer buffer : buffers) {
                bytes += buffer.remaining();
                if (bytes > MAX_BODY_BYTES) {
                    failed = true;
                    delegate.onError(new TreasuryYieldException("Treasury XML exceeded the response size limit."));
                    subscription.cancel();
                    return;
                }
            }
            delegate.onNext(buffers);
        }

        @Override
        public void onError(Throwable error) {
            if (!failed) {
                delegate.onError(error);
            }
        }

        @Override
        public void onComplete() {
            if (!failed) {
                delegate.onComplete();
            }
        }
    }
}
