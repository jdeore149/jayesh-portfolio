package com.jayesh.portfolio;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight, zero-dependency Java 23 HTTP server for Jayesh Vivek Deore's portfolio.
 * Serves static web assets from ./web and integrates with Supabase for storing inquiries.
 */
public class PortfolioServer {

    private static final int DEFAULT_PORT = 8080;
    private static final int MAX_BODY_BYTES = 16_384;
    private static final Map<String, String> MIME_TYPES = Map.of(
        ".html", "text/html; charset=utf-8",
        ".css", "text/css; charset=utf-8",
        ".js", "application/javascript; charset=utf-8",
        ".json", "application/json; charset=utf-8",
        ".svg", "image/svg+xml",
        ".png", "image/png",
        ".jpg", "image/jpeg",
        ".jpeg", "image/jpeg",
        ".ico", "image/x-icon"
    );

    private static final List<ContactMessage> LOCAL_FALLBACK_MESSAGES = new CopyOnWriteArrayList<>();
    private static SupabaseClient supabase;

    public record ContactMessage(String name, String email, String subject, String message, String receivedAt) {}

    public static void main(String[] args) throws IOException {
        int port = resolvePort(args);
        Path webRoot = Paths.get("web").toAbsolutePath().normalize();
        if (!Files.isDirectory(webRoot)) {
            System.err.println("Error: 'web' directory not found at " + webRoot);
            System.exit(1);
        }

        supabase = SupabaseClient.fromEnvironment();

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/api/health", PortfolioServer::handleHealth);
        server.createContext("/api/profile", PortfolioServer::handleProfile);
        server.createContext("/api/contact", PortfolioServer::handleContact);
        server.createContext("/api/inquiries", PortfolioServer::handleInquiries);
        server.createContext("/", exchange -> handleStatic(exchange, webRoot));
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.start();
        System.out.println("====================================================");
        System.out.println("  Jayesh Vivek Deore - Portfolio Server (Java " + Runtime.version() + ")");
        System.out.println("  Serving at: http://localhost:" + port);
        System.out.println("  Supabase DB: " + (supabase.isConfigured() ? "Configured" : "Not configured (.env missing)"));
        System.out.println("====================================================");
    }

    private static int resolvePort(String[] args) {
        if (args.length > 0) {
            try {
                return Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
                // Fall back to environment or default port.
            }
        }
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            try {
                return Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {
                // Fall back to default port.
            }
        }
        return DEFAULT_PORT;
    }

    private static void handleHealth(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        String dbState = supabase.isConfigured() ? "connected" : "not_configured";
        String payload = """
            {"status":"UP","runtime":"Java %s","supabase":"%s","timestamp":"%s"}
            """.formatted(
            escapeJson(Runtime.version().toString()),
            dbState,
            escapeJson(Instant.now().toString())
        );
        sendJson(exchange, 200, payload);
    }

    private static void handleProfile(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        String payload = """
            {
              "name": "Jayesh Vivek Deore",
              "role": "Computer Engineer & Freelancer",
              "focus": "Learning Java Backend",
              "education": [
                {
                  "institution": "KSE",
                  "program": "Current Studies",
                  "status": "In Progress"
                },
                {
                  "institution": "BVJNIOT College",
                  "program": "Diploma in Computer Technology",
                  "status": "Completed"
                }
              ],
              "contact": {
                "phone": "9356940299",
                "email": "jdeore149@gmail.com"
              }
            }
            """;
        sendJson(exchange, 200, payload);
    }

    private static void handleContact(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        String body = readBody(exchange.getRequestBody());
        if (body == null) {
            sendJson(exchange, 413, "{\"error\":\"Request body too large\"}");
            return;
        }

        String name = extractJsonField(body, "name");
        String email = extractJsonField(body, "email");
        String subject = extractJsonField(body, "subject");
        String message = extractJsonField(body, "message");

        if (name.isBlank() || email.isBlank() || message.isBlank()) {
            sendJson(exchange, 400, "{\"error\":\"Name, email, and message are required.\"}");
            return;
        }
        if (!email.contains("@") || !email.contains(".")) {
            sendJson(exchange, 400, "{\"error\":\"Please enter a valid email address.\"}");
            return;
        }

        String cleanName = name.trim();
        String cleanEmail = email.trim();
        String cleanSubject = subject.isBlank() ? "Portfolio Inquiry" : subject.trim();
        String cleanMessage = message.trim();

        if (supabase.isConfigured()) {
            SupabaseClient.InsertResult result = supabase.insertInquiry(
                cleanName, cleanEmail, cleanSubject, cleanMessage
            );
            if (!result.persisted()) {
                System.err.printf("[Supabase Error] HTTP %d: %s%n", result.statusCode(), result.error());
                sendJson(
                    exchange,
                    502,
                    "{\"error\":\"Could not save inquiry to Supabase. Verify SUPABASE_URL, SUPABASE_KEY, and the inquiries table.\"}"
                );
                return;
            }
            System.out.printf("[Supabase Inquiry Saved] From %s <%s> - %s%n",
                cleanName, cleanEmail, cleanSubject);
            String response = """
                {"ok":true,"storage":"supabase","message":"Thank you, %s! Your inquiry has been saved to Jayesh's Supabase database."}
                """.formatted(escapeJson(cleanName));
            sendJson(exchange, 200, response);
            return;
        }

        ContactMessage entry = new ContactMessage(
            cleanName, cleanEmail, cleanSubject, cleanMessage, Instant.now().toString()
        );
        LOCAL_FALLBACK_MESSAGES.add(entry);
        System.out.printf("[Local Inquiry #%d] From %s <%s> - %s%n",
            LOCAL_FALLBACK_MESSAGES.size(), entry.name(), entry.email(), entry.subject());

        String response = """
            {"ok":true,"storage":"memory","message":"Thank you, %s! Received by Jayesh's Java server (add .env Supabase keys to store in DB)."}
            """.formatted(escapeJson(cleanName));
        sendJson(exchange, 200, response);
    }

    private static void handleInquiries(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        String expectedToken = supabase.getAdminToken();
        if (expectedToken.isBlank() || "change-this-secret-token".equals(expectedToken)) {
            sendJson(exchange, 403, "{\"error\":\"Set a strong ADMIN_TOKEN in .env to access inquiries.\"}");
            return;
        }

        String providedToken = exchange.getRequestHeaders().getFirst("X-Admin-Token");
        if (providedToken == null
            || !MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8),
                providedToken.trim().getBytes(StandardCharsets.UTF_8))) {
            sendJson(exchange, 401, "{\"error\":\"Unauthorized\"}");
            return;
        }

        SupabaseClient.FetchResult result = supabase.fetchInquiries();
        if (!result.ok()) {
            sendJson(exchange, result.statusCode() > 0 ? result.statusCode() : 502,
                "{\"error\":\"" + escapeJson(result.error()) + "\"}");
            return;
        }
        sendJson(exchange, 200, result.body());
    }

    private static void handleStatic(HttpExchange exchange, Path webRoot) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }

        String rawPath = exchange.getRequestURI().getRawPath();
        String decodedPath = URLDecoder.decode(rawPath == null ? "/" : rawPath, StandardCharsets.UTF_8);
        if ("/".equals(decodedPath)) {
            decodedPath = "/index.html";
        }

        String relative = decodedPath.startsWith("/") ? decodedPath.substring(1) : decodedPath;
        Path resolved = webRoot.resolve(relative).normalize();
        if (!resolved.startsWith(webRoot) || !Files.isRegularFile(resolved)) {
            sendText(exchange, 404, "404 - Page Not Found");
            return;
        }

        String contentType = detectMimeType(resolved.getFileName().toString());
        byte[] content = Files.readAllBytes(resolved);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Cache-Control", "no-cache");

        if ("HEAD".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(200, -1);
        } else {
            exchange.sendResponseHeaders(200, content.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(content);
            }
        }
    }

    private static String detectMimeType(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0) {
            String ext = fileName.substring(dot).toLowerCase();
            return MIME_TYPES.getOrDefault(ext, "application/octet-stream");
        }
        return "application/octet-stream";
    }

    private static String readBody(InputStream is) throws IOException {
        byte[] data = is.readNBytes(MAX_BODY_BYTES + 1);
        if (data.length > MAX_BODY_BYTES) {
            return null;
        }
        return new String(data, StandardCharsets.UTF_8);
    }

    private static String extractJsonField(String json, String key) {
        Pattern pattern = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
        Matcher matcher = pattern.matcher(json);
        if (!matcher.find()) {
            return "";
        }
        return matcher.group(1)
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")
            .replace("\\\\", "\\");
    }

    private static String escapeJson(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        headers.set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
