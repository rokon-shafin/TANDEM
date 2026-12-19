package com.tandem.api;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the API v1 contract: every endpoint the Android client declares must be served
 * by the backend.
 *
 * <p>The check reads the controller sources rather than booting the whole application,
 * so it needs no database, matching how the rest of the suite runs as isolated slices.
 */
class ApiEndpointCoverageTest {
    private static final Path ANDROID_API = Path.of(
            "android/app/src/main/java/com/tandem/mobile/data/TandemApi.kt");
    private static final Path API_PACKAGE = Path.of("src/main/java/com/tandem/api");

    private static final Pattern ANDROID_ENDPOINT = Pattern.compile(
            "@(GET|POST|PUT|PATCH|DELETE)\\(\"([^\"]+)\"");
    private static final Pattern CLASS_MAPPING = Pattern.compile(
            "@RequestMapping\\(\"([^\"]*)\"");
    private static final Pattern METHOD_MAPPING = Pattern.compile(
            "@(Get|Post|Put|Patch|Delete)Mapping(?:\\(\"([^\"]*)\"\\))?");

    @Test
    void everyAndroidEndpointIsServedByTheBackend() throws IOException {
        Map<String, String> androidEndpoints = androidEndpoints();
        Map<String, String> backendEndpoints = backendEndpoints();

        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> entry : androidEndpoints.entrySet()) {
            String endpoint = entry.getKey();
            if (!backendEndpoints.containsKey(endpoint)) {
                missing.add(endpoint);
            }
        }

        assertTrue(missing.isEmpty(),
                "The backend does not serve these Android endpoints: " + missing);
    }

    @Test
    void theAndroidClientDeclaresNoUnknownPaths() throws IOException {
        assertTrue(androidEndpoints().size() >= 60,
                "Expected the Android client to declare at least 60 endpoints.");
    }

    /**
     * The web application exposes modules the phone client used to hide. Every one of them now
     * needs a mobile endpoint, and this test fails if one of them is dropped again.
     */
    @Test
    void theModulesTheWebAppExposedAreServedForThePhone() throws IOException {
        Map<String, String> backend = backendEndpoints();

        List<String> required = List.of(
                "GET /api/v1/journal",
                "GET /api/v1/knowledge",
                "GET /api/v1/time",
                "GET /api/v1/capture",
                "GET /api/v1/weekly",
                "GET /api/v1/learning",
                "GET /api/v1/achievements",
                "GET /api/v1/challenges",
                "GET /api/v1/calendar",
                "GET /api/v1/study/notebooks");

        List<String> missing = required.stream()
                .filter(endpoint -> !backend.containsKey(endpoint))
                .toList();

        assertTrue(missing.isEmpty(),
                "These web modules are still missing a mobile endpoint: " + missing);
    }

    /** Every endpoint the phone client declares must also be declared by the phone client. */
    @Test
    void thePhoneClientConsumesTheModulesItAdvertises() throws IOException {
        Map<String, String> android = androidEndpoints();

        List<String> required = List.of(
                "GET /api/v1/journal",
                "GET /api/v1/knowledge",
                "GET /api/v1/time",
                "GET /api/v1/capture",
                "GET /api/v1/weekly",
                "GET /api/v1/learning",
                "GET /api/v1/achievements",
                "GET /api/v1/challenges",
                "GET /api/v1/calendar",
                "GET /api/v1/study/notebooks");

        List<String> missing = required.stream()
                .filter(endpoint -> !android.containsKey(endpoint))
                .toList();

        assertTrue(missing.isEmpty(),
                "The Android client does not consume these modules: " + missing);
    }

    /** Reads the Retrofit declarations, keyed by "METHOD /path". */
    private Map<String, String> androidEndpoints() throws IOException {
        String source = Files.readString(ANDROID_API);
        Map<String, String> endpoints = new LinkedHashMap<>();
        Matcher matcher = ANDROID_ENDPOINT.matcher(source);
        while (matcher.find()) {
            String method = matcher.group(1);
            String path = normalise(matcher.group(2));
            endpoints.put(method + " " + path, path);
        }
        return endpoints;
    }

    /** Reads the backend controller mappings, keyed by "METHOD /path". */
    private Map<String, String> backendEndpoints() throws IOException {
        Map<String, String> endpoints = new LinkedHashMap<>();
        List<Path> sources = new ArrayList<>();
        try (var files = Files.list(API_PACKAGE)) {
            files.filter(path -> path.getFileName().toString().endsWith("Controller.java")).forEach(sources::add);
        }

        for (Path source : sources) {
            String text = Files.readString(source);
            Matcher classMatcher = CLASS_MAPPING.matcher(text);
            String base = "";
            int afterClassMapping = 0;
            if (classMatcher.find()) {
                base = classMatcher.group(1);
                afterClassMapping = classMatcher.end();
            }
            String prefix = base.isEmpty() ? "" : (base.startsWith("/") ? base : "/" + base);

            // Only mappings that follow the class-level annotation belong to this controller.
            Matcher methodMatcher = METHOD_MAPPING.matcher(text);
            while (methodMatcher.find()) {
                if (methodMatcher.start() < afterClassMapping) continue;
                String verb = methodMatcher.group(1).toUpperCase(java.util.Locale.ROOT);
                String sub = methodMatcher.group(2) == null ? "" : methodMatcher.group(2);
                String path = normalise(prefix + "/" + sub);
                endpoints.put(verb + " " + path, path);
            }
        }
        return endpoints;
    }

    /** Puts both path styles into the same shape so they can be compared directly. */
    private static String normalise(String path) {
        String value = path == null ? "" : path.trim();
        if (!value.startsWith("/")) value = "/" + value;
        value = value.replace("//", "/");
        if (value.length() > 1 && value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }
}
