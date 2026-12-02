package io.github.adityabsd.casetriage.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RedactorTest {

    private final Redactor redactor = new Redactor();

    @Test
    void removesEmailsTokensAndSecrets() {
        String out = redactor.redact("Mail sam.k@example.com, password=Hunter2! key sk-live-9f8e7d6c5b4a3f2e1d "
                + "auth Bearer abc.def.ghi aws AKIAABCDEFGHIJKLMNOP");
        assertFalse(out.contains("sam.k@example.com"));
        assertFalse(out.contains("Hunter2"));
        assertFalse(out.contains("sk-live-9f8e7d6c5b4a3f2e1d"));
        assertFalse(out.contains("abc.def.ghi"));
        assertFalse(out.contains("AKIAABCDEFGHIJKLMNOP"));
        assertTrue(out.contains("[REDACTED_EMAIL]"));
        assertTrue(out.contains("password=[REDACTED_SECRET]"));
    }

    @Test
    void leavesOrdinaryTextAlone() {
        String text = "My account is locked after failed login attempts.";
        assertEquals(text, redactor.redact(text));
    }
}
