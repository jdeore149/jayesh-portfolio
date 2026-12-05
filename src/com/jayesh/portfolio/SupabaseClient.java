package com.jayesh.portfolio;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Lightweight Supabase PostgREST client using Java's built-in HttpClient.
 * Persists and retrieves portfolio contact inquiries without external libraries.
 */
public class SupabaseClient {

    private final String supabaseUrl;
    private final String supabaseKey;
    private final String tableName;
    private final String adminToken;
    private final HttpClient httpClient;

    public record InsertResult(boolean persisted, int statusCode, String error) {}

    public record FetchResult(boolean ok, int statusCode, String body, String error) {}

    private SupabaseClient(String supabaseUrl, String supabaseKey, String tableName, String adminToken) {
        this.supabaseUrl = normalizeUrl(supabaseUrl);
        this.supabaseKey = supabaseKey == null ? "" : supabaseKey.trim();
        this.tableName = (tableName == null || tableName.isBlank()) ? "inquiries" : tableName.trim();
        this.adminToken = adminToken == null ? "" : adminToken.trim();
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    }

    public static SupabaseClient fromEnvironment() {
    String url = System.getenv("SUPABASE_URL");
    String key = System.getenv("SUPABASE_KEY");
    String table = System.getenv("SUPABASE_TABLE");
    String token = System.getenv("ADMIN_TOKEN");

    if (url == null) url = "";
    if (key == null) key = "";
    if (table == null || table.isBlank()) table = "inquiries";
    if (token == null) token = "";

    return new SupabaseClient(url, key, table, token);
}

    public boolean isConfigured() {
        if (supabaseUrl.isBlank() || supabaseKey.isBlank()) {
            return false;
        }
        return !supabaseUrl.contains("your-project-ref")
            && !supabaseKey.contains("your-supabase");
    }

    public String getAdminToken() {
        return adminToken;
    }

    public InsertResult insertInquiry(String name, String email, String subject, String message) {
        if (!isConfigured()) {
            return new InsertResult(false, 0, "Supabase not configured");
        }

        String jsonPayload = """
            {"name":"%s","email":"%s","subject":"%s","message":"%s"}
            """.formatted(
            escapeJson(name),
            escapeJson(email),
            escapeJson(subject),
            escapeJson(message)
        );

        URI endpoint = URI.create(supabaseUrl + "/rest/v1/" + tableName);
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(10))
            .header("apikey", supabaseKey)
            .header("Content-Type", "application/json")
            .header("Prefer", "return=minimal");
        if (supabaseKey.startsWith("eyJ")) {
            builder.header("Authorization", "Bearer " + supabaseKey);
        }
        HttpRequest request = builder
            .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
            .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return new InsertResult(true, response.statusCode(), "");
            }
            return new InsertResult(false, response.statusCode(), response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new InsertResult(false, 0, "Interrupted while connecting to Supabase");
        } catch (IOException e) {
            return new InsertResult(false, 0, e.getMessage());
        }
    }

    public FetchResult fetchInquiries() {
        if (!isConfigured()) {
            return new FetchResult(false, 503, "", "Supabase is not configured.");
        }

        URI endpoint = URI.create(
            supabaseUrl + "/rest/v1/" + tableName
                + "?select=id,name,email,subject,message,created_at&order=created_at.desc&limit=50"
        );
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(10))
            .header("apikey", supabaseKey)
            .header("Accept", "application/json");
        if (supabaseKey.startsWith("eyJ")) {
            builder.header("Authorization", "Bearer " + supabaseKey);
        }
        HttpRequest request = builder
            .GET()
            .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return new FetchResult(true, response.statusCode(), response.body(), "");
            }
            return new FetchResult(false, response.statusCode(), "", response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new FetchResult(false, 502, "", "Interrupted while reading from Supabase");
        } catch (IOException e) {
            return new FetchResult(false, 502, "", e.getMessage());
        }
    }

    private static String resolveConfig(String key, Map<String, String> envFile) {
        String envVal = System.getenv(key);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        return envFile.getOrDefault(key, "").trim();
    }

    private static Map<String, String> loadDotEnv(Path path) {
        Map<String, String> values = new HashMap<>();
        if (!Files.isRegularFile(path)) {
            return values;
        }
        try {
            for (String rawLine : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
                    v = v.substring(1, v.length() - 1);
                }
                values.put(k, v);
            }
        } catch (IOException ignored) {
            // Ignore unreadable .env and fall back to process environment.
        }
        return values;
    }

    private static String normalizeUrl(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String escapeJson(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t");
    }
}
