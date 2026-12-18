package com.tandem.security;
import org.junit.jupiter.api.Test;import java.time.*;import static org.junit.jupiter.api.Assertions.*;
class LoginRateLimiterTest {
 @Test void throttlesIpAccountPairWithoutLockingAccountAcrossAddresses(){var l=new LoginRateLimiter(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"),ZoneId.of("UTC")));for(int i=0;i<4;i++)assertFalse(l.failed("member@example.test","192.0.2.1"));assertTrue(l.failed("member@example.test","192.0.2.1"));assertFalse(l.isBlocked("different@example.test","192.0.2.2"));assertFalse(l.isBlocked("member@example.test","192.0.2.2"));}
 @Test void ipHasHigherGlobalThreshold(){var l=new LoginRateLimiter(Clock.systemUTC());for(int i=0;i<19;i++)l.failed("user"+i+"@example.test","192.0.2.3");assertFalse(l.isBlocked("x","192.0.2.3"));l.failed("last@example.test","192.0.2.3");assertTrue(l.isBlocked("x","192.0.2.3"));}
}
