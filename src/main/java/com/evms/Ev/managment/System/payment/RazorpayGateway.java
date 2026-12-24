package com.evms.Ev.managment.System.payment;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.StreamSupport;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
final class RazorpayGateway implements PaymentGateway {
    private final HttpClient client;
    private final Duration requestTimeout;
    private final ObjectMapper json;
    private final String key;
    private final String secret;
    private final String webhookSecret;
    private final boolean enabled;

    RazorpayGateway(ObjectMapper json, @Value("${PAYMENTS_ENABLED:false}") boolean enabled,
            @Value("${RAZORPAY_KEY_ID:}") String key, @Value("${RAZORPAY_KEY_SECRET:}") String secret,
            @Value("${RAZORPAY_WEBHOOK_SECRET:}") String webhookSecret,
            @Value("${PAYMENTS_CONNECT_SECONDS:4}") int connect,
            @Value("${PAYMENTS_REQUEST_SECONDS:10}") int request,
            @Value("${PAYMENTS_WEBHOOK_SECONDS:5}") int webhook) {
        if (connect < 1 || connect > request || request > 60 || webhook < 1 || webhook > 30) {
            throw new IllegalStateException("Invalid payment connection, request or webhook timeout.");
        }
        if (enabled && (!key.matches("rzp_test_[A-Za-z0-9]+") || secret.isBlank()
                || webhookSecret.isBlank() || secret.equals(webhookSecret))) {
            throw new IllegalStateException("Payments require a test key and distinct API and webhook secrets.");
        }
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(connect)).build();
        requestTimeout = Duration.ofSeconds(request);
        this.json = json;
        this.key = key;
        this.secret = secret;
        this.webhookSecret = webhookSecret;
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public String checkoutKey() {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payments are unavailable.");
        }
        return key;
    }

    public Order createOrder(String receipt, long amount) {
        return order(call("orders", Map.of("receipt", receipt, "amount", amount, "currency", "INR"), null));
    }

    public Optional<Order> findOrder(String receipt) {
        return items("orders?receipt=" + receipt).stream()
                .filter(n -> receipt.equals(n.path("receipt").asString(""))).map(this::order).findFirst();
    }

    public List<Attempt> attempts(String orderId) {
        var attempts = items("orders/" + orderId + "/payments").stream().map(this::attempt).toList();
        if (attempts.stream().anyMatch(payment -> !orderId.equals(payment.orderId()))) {
            throw mismatch();
        }
        return attempts;
    }

    public Attempt verifyCheckout(String orderId, String paymentId, String signature) {
        checkoutKey();
        verify(secret, (orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8), signature);
        var payment = attempt(call("payments/" + paymentId, null, null));
        if (!orderId.equals(payment.orderId()) || !paymentId.equals(payment.id())) {
            throw mismatch();
        }
        return payment;
    }

    public Refund refund(String paymentId, String receipt, long amount) {
        return refundData(call("payments/" + paymentId + "/refund",
                Map.of("receipt", receipt, "amount", amount, "speed", "normal"), receipt));
    }

    public Optional<Refund> findRefund(String paymentId, String receipt) {
        // Bound each lookup. A missing match leaves the reservation unresolved.
        for (int skip = 0; skip < 500; skip += 100) {
            var page = items("payments/" + paymentId + "/refunds?count=100&skip=" + skip);
            for (var node : page) {
                if (receipt.equals(node.path("receipt").asString(""))) {
                    var refund = refundData(node);
                    if (!paymentId.equals(refund.paymentId())) {
                        throw mismatch();
                    }
                    return Optional.of(refund);
                }
            }
            if (page.size() < 100) {
                break;
            }
        }
        return Optional.empty();
    }

    public Refund fetchRefund(String refundId) {
        return refundData(call("refunds/" + refundId, null, null));
    }

    public Event verifyEvent(byte[] raw, String signature) {
        if (webhookSecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Webhook configuration required.");
        }
        verify(webhookSecret, raw, signature);
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payment processing paused.");
        }
        JsonNode root;
        try {
            root = json.readTree(raw);
        } catch (tools.jackson.core.JacksonException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed event.");
        }
        if (root == null || !root.isObject() || !root.path("event").isString()
                || root.path("event").asString().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing event type.");
        }
        String type = root.path("event").asString();
        var payload = root.path("payload");
        String hash;
        try {
            hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
        Event event = switch (type) {
            case "payment.authorized", "payment.captured", "payment.failed", "order.paid" ->
                    new Event(type, hash, attempt(payload.path("payment").path("entity")), null);
            case "refund.created", "refund.processed", "refund.failed" ->
                    new Event(type, hash, null, refundData(payload.path("refund").path("entity")));
            default -> new Event(type, hash, null, null);
        };
        boolean consistent = switch (type) {
            case "order.paid", "payment.captured" -> "CAPTURED".equals(event.payment().state());
            case "payment.authorized" -> "AUTHORIZED".equals(event.payment().state());
            case "payment.failed" -> "FAILED".equals(event.payment().state());
            case "refund.processed" -> "PROCESSED".equals(event.refund().state());
            case "refund.failed" -> "FAILED".equals(event.refund().state());
            default -> true;
        };
        if (!consistent) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event and entity state disagree.");
        }
        return event;
    }

    private static void verify(String secret, byte[] body, String signature) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            if (signature == null || !signature.matches("[0-9a-fA-F]{64}")
                    || !MessageDigest.isEqual(mac.doFinal(body), HexFormat.of().parseHex(signature))) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid payment signature.");
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private Order order(JsonNode node) {
        return new Order(id(node, "id", "order_"), node.path("receipt").asString(""), amount(node));
    }

    private Attempt attempt(JsonNode node) {
        String state = node.path("status").asString("").toUpperCase(Locale.ROOT);
        if ("REFUNDED".equals(state)) {
            state = "CAPTURED";
        }
        if (!List.of("CREATED", "AUTHORIZED", "FAILED", "CAPTURED").contains(state)
                || ("CAPTURED".equals(state) && !node.path("captured").asBoolean(false))) {
            throw mismatch();
        }
        return new Attempt(id(node, "id", "pay_"), id(node, "order_id", "order_"), amount(node), state,
                code(node, "method", 64), code(node, "error_code", 100));
    }

    private static String code(JsonNode node, String field, int maxLength) {
        String value = node.path(field).asString(null);
        return value != null && value.length() <= maxLength && value.matches("[a-zA-Z0-9_-]+") ? value : null;
    }

    private Refund refundData(JsonNode node) {
        String state = node.path("status").asString("").toUpperCase(Locale.ROOT);
        if (!List.of("PENDING", "PROCESSED", "FAILED").contains(state)) {
            throw mismatch();
        }
        return new Refund(id(node, "id", "rfnd_"), id(node, "payment_id", "pay_"),
                node.path("receipt").asString(null), amount(node), state);
    }

    private static String id(JsonNode node, String field, String prefix) {
        String value = node.path(field).asString("");
        if (!value.matches(prefix + "[a-zA-Z0-9]{1,55}")) {
            throw mismatch();
        }
        return value;
    }

    private static long amount(JsonNode node) {
        var amount = node.path("amount");
        if (!"INR".equals(node.path("currency").asString("")) || !amount.isIntegralNumber()
                || !amount.canConvertToLong() || amount.asLong() <= 0) {
            throw mismatch();
        }
        return amount.asLong();
    }

    private List<JsonNode> items(String path) {
        var items = call(path, null, null).path("items");
        if (!items.isArray()) {
            throw mismatch();
        }
        return StreamSupport.stream(items.spliterator(), false).toList();
    }

    private JsonNode call(String path, Map<String, Object> body, String refundKey) {
        String basic = Base64.getEncoder().encodeToString((checkoutKey() + ":" + secret)
                .getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(URI.create("https://api.razorpay.com/v1/" + path))
                .timeout(requestTimeout).header("Authorization", "Basic " + basic);
        if (body != null) {
            request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
        }
        if (refundKey != null) {
            request.header("X-Refund-Idempotency", refundKey);
        }
        try {
            var result = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (body != null && (result.statusCode() == 400 || result.statusCode() == 401
                    || result.statusCode() == 403)) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Gateway rejected the request.");
            }
            if (result.statusCode() / 100 != 2) {
                throw unavailable();
            }
            return json.readTree(result.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException | tools.jackson.core.JacksonException ex) {
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Gateway result pending. Retry later.");
    }

    private static ResponseStatusException mismatch() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected gateway response.");
    }
}
