package com.tandem.web;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ConfirmationCoverageTest {
    @Test
    void sharedDialogCoversSubmitPathsAndLegacyInlineConfirmationsAreRemovedFromInScopePages() throws Exception {
        String script = Files.readString(Path.of("src/main/resources/static/js/confirm-actions.js"));
        assertTrue(script.contains("addEventListener('submit'"));
        assertTrue(script.contains("showModal()"));
        assertTrue(script.contains("requestSubmit"));
        assertTrue(script.contains("data-confirm"));

        try (Stream<Path> templates = Files.list(Path.of("src/main/resources/templates"))) {
            for (Path template : templates.filter(path -> path.toString().endsWith(".html")).toList()) {
                if (template.getFileName().toString().equals("planner.html")
                        || template.getFileName().toString().equals("time-tracking.html")) continue;
                String html = Files.readString(template);
                assertFalse(html.contains("onclick=\"return confirm("), template.toString());
            }
        }
    }
}
