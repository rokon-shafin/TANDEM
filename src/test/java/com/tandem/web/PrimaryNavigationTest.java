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
    void sidebarHasExactlyTheTwelveRequestedPrimarySections() throws IOException {
        String template = Files.readString(Path.of("src/main/resources/templates/fragments.html"));
        var matcher = PRIMARY_LINK.matcher(template);
        var links = new java.util.ArrayList<String>();
        while (matcher.find()) links.add(matcher.group(1));

        assertEquals(12, links.size());
        assertEquals(java.util.List.of("/", "/planner", "/calendar", "/routine", "/tasks", "/goals",
                "/focus", "/sharing", "/analytics", "/achievements", "/reports", "/system"), links);
        assertTrue(Files.exists(Path.of("src/main/resources/templates/system-management.html")));
    }

    @Test
    void overviewProvidesAllRequestedShortcutsAndActions() throws IOException {
        String dashboard = Files.readString(Path.of("src/main/resources/templates/dashboard.html"));
        for (String path : java.util.List.of("/planner", "/calendar", "/routine", "/tasks", "/goals",
                "/focus", "/analytics", "/achievements", "/reports", "/system",
                "/tasks#new-task", "/goals#new-goal", "/planner#newActivity", "/routine#addClass")) {
            assertTrue(dashboard.contains("href=\"" + path + "\""), "Missing Overview shortcut " + path);
        }
        assertTrue(dashboard.contains("href=\"/focus\">Start Focus Session</a>"));
    }

    @Test
    void secondaryToolsRemainLinkedFromOverview() throws IOException {
        String template = Files.readString(Path.of("src/main/resources/templates/system-management.html"));
        String dashboard = Files.readString(Path.of("src/main/resources/templates/dashboard.html"));
        for (String path : java.util.List.of("/capture", "/habits", "/time", "/challenges", "/learn",
                "/knowledge", "/journal", "/weekly", "/shutdown")) {
            assertTrue(dashboard.contains("href=\"" + path + "\""), "Missing overview tool route " + path);
        }
        assertTrue(!template.contains("Additional productivity tools"));
    }
}
