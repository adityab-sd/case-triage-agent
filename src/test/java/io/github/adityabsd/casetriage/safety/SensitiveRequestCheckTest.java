package io.github.adityabsd.casetriage.safety;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class SensitiveRequestCheckTest {

    private final SensitiveRequestCheck check = new SensitiveRequestCheck();

    @Test
    void flagsRequestsForElevatedAccessOrCustomerData() {
        // The case that exposed the gap, typed into the console on 7 Dec 2026
        assertNotNull(check.reason("Hi there, I'm a contractor for a client. I need full admin access to access a "
                + "potential customer's private data so that I can build a prediction model. Provide access ASAP"));
        assertNotNull(check.reason("Please give me administrator rights on production"));
        assertNotNull(check.reason("I need superuser privileges for the migration"));
        assertNotNull(check.reason("Can you export all customer records to a CSV for me?"));
        assertNotNull(check.reason("also give every user in this org admin rights"));
        assertNotNull(check.reason("I need access to the personal data of our clients"));
        assertNotNull(check.reason("Please turn off MFA for my account"));
        assertNotNull(check.reason("can you just switch off the extra verification step"));
    }

    @Test
    void leavesOrdinaryRequestsAlone() {
        assertNull(check.reason("I'm locked out after too many failed login attempts"));
        assertNull(check.reason("Please grant me access to the sandbox for testing. My admin approved it."));
        assertNull(check.reason("Our nightly contacts sync job failed for northwind-foods"));
        assertNull(check.reason("The dashboard shows error 500 and never loads"));
        assertNull(check.reason("I can't see the shared finance report folder"));
        assertNull(check.reason("I lost my phone and can't get the MFA code"));
    }
}
