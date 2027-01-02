package com.tandem.web;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SharingPageBehaviorTest {
    @Test
    void accountPickerSubmitsFromSharingJavascriptWithoutInlineHandlers() throws IOException {
        String page = Files.readString(Path.of("src/main/resources/templates/sharing.html"));
        String script = Files.readString(Path.of("src/main/resources/static/js/sharing.js"));

        assertTrue(page.contains("id=\"sharing-account-form\""));
        assertTrue(page.contains("id=\"sharing-account-select\""));
        assertFalse(Pattern.compile("\\bonchange\\s*=").matcher(page).find(),
                "Sharing page interactions should be registered from sharing.js");
        assertTrue(script.contains("getElementById('sharing-account-select')"));
        assertTrue(script.contains("addEventListener('change'"));
        assertTrue(script.contains("accountSelect.form?.requestSubmit()"));
    }
}
