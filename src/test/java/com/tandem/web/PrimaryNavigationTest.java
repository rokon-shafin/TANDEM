package com.tandem.web;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimaryNavigationTest {
    private static final Pattern PRIMARY_LINK = Pattern.compile("<a class=\"nav-link\" href=\"([^\"]+)\"");

    @Test
    void sidebarHasExactlyTheElevenRequestedPrimarySections() throws IOException {
        String template = Files.readString(Path.of("src/main/resources/templates/fragments.html"));
        var matcher = PRIMARY_LINK.matcher(template);
        var links = new java.util.ArrayList<String>();
        while (matcher.find()) links.add(matcher.group(1));

        assertEquals(11, links.size());
        assertEquals(java.util.List.of("/", "/planner", "/calendar", "/routine", "/tasks", "/goals",
                "/focus", "/analytics", "/achievements", "/reports", "/system"), links);
        assertTrue(Files.exists(Path.of("src/main/resources/templates/system-management.html")));
    }

    /**
     * The Overview page was rebuilt into a compact "toolkit" layout. The sidebar keeps all
     * primary sections; the Overview body links a subset of them plus the quick-create actions.
     */
    @Test
    void overviewLinksPrimarySectionsAndQuickCreateActions() throws IOException {
        String dashboard = Files.readString(Path.of("src/main/resources/templates/dashboard.html"));
        for (String path : java.util.List.of("/tasks", "/goals", "/planner", "/calendar", "/routine",
                "/focus", "/analytics", "/notifications", "/profile",
                "/tasks#new-task", "/goals#new-goal", "/planner#newActivity")) {
            assertTrue(dashboard.contains("href=\"" + path + "\""), "Missing Overview shortcut " + path);
        }
        assertTrue(dashboard.contains("href=\"/focus\""));
    }

    /**
     * The Overview "Your toolkit" grid surfaces the five most-used secondary modules.
     */
    @Test
    void overviewToolkitLinksSecondaryTools() throws IOException {
        String dashboard = Files.readString(Path.of("src/main/resources/templates/dashboard.html"));
        for (String path : java.util.List.of("/planner", "/routine", "/habits", "/time", "/journal")) {
            assertTrue(dashboard.contains("href=\"" + path + "\""), "Missing overview tool route " + path);
        }
    }

    /**
     * Secondary tools that the Overview no longer lists must still be reachable from the
     * System Management hub so that no workspace module becomes unreachable.
     */
    @Test
    void secondaryToolsRemainLinkedFromSystemManagement() throws IOException {
        String template = Files.readString(Path.of("src/main/resources/templates/system-management.html"));
        for (String path : java.util.List.of("/capture", "/weekly", "/challenges", "/learn",
                "/knowledge", "/shutdown")) {
            assertTrue(template.contains("href=\"" + path + "\""), "Missing system-management tool route " + path);
        }
    }

    /**
     * The Overview greeting script must stay external so the page satisfies the
     * `script-src 'self'` Content-Security-Policy.
     */
    @Test
    void overviewHasNoInlineScriptBlock() throws IOException {
        String dashboard = Files.readString(Path.of("src/main/resources/templates/dashboard.html"));
        assertTrue(!dashboard.contains("<script>"), "Overview must not contain an inline <script> block.");
        assertTrue(dashboard.contains("src=\"/js/overview-greeting.js\""));
    }
}
