package nosi.core.webapp.security;

import nosi.core.webapp.security.PublicPostGuard.Result;
import nosi.core.webapp.security.Recaptcha.Verdict;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicPostGuardTest {

	private static final byte[] KEY = "test-key-32-bytes-long-..........".getBytes(StandardCharsets.US_ASCII);
	private static final byte[] OTHER_KEY = "other-key-32-bytes-long-........".getBytes(StandardCharsets.US_ASCII);
	private static final long NOW = 1_800_000_000_000L;

	@Test
	void pageTokenIsValidUntilItExpires() {
		final String token = PublicPostGuard.newPageToken(NOW, KEY);
		assertTrue(PublicPostGuard.isPageTokenValid(token, NOW, KEY));
		assertTrue(PublicPostGuard.isPageTokenValid(token, NOW + PublicPostGuard.PAGE_TOKEN_TTL_MS - 1, KEY));
		assertFalse(PublicPostGuard.isPageTokenValid(token, NOW + PublicPostGuard.PAGE_TOKEN_TTL_MS + 1, KEY));
	}

	@Test
	void pageTokenRejectsTamperingOtherKeysAndGarbage() {
		final String token = PublicPostGuard.newPageToken(NOW, KEY);
		final String expires = token.substring(0, token.indexOf('.'));
		final String signature = token.substring(token.indexOf('.') + 1);
		assertFalse(PublicPostGuard.isPageTokenValid(token, NOW, OTHER_KEY));
		assertFalse(PublicPostGuard.isPageTokenValid((Long.parseLong(expires) + 1000) + "." + signature, NOW, KEY));
		assertFalse(PublicPostGuard.isPageTokenValid(expires + ".x" + signature, NOW, KEY));
		assertFalse(PublicPostGuard.isPageTokenValid(null, NOW, KEY));
		assertFalse(PublicPostGuard.isPageTokenValid("", NOW, KEY));
		assertFalse(PublicPostGuard.isPageTokenValid("abc.def", NOW, KEY));
		// signed but too far in the future
		final String farFuture = PublicPostGuard.newPageToken(NOW + 24L * 60 * 60 * 1000, KEY);
		assertFalse(PublicPostGuard.isPageTokenValid(farFuture, NOW, KEY));
	}

	@Test
	void withoutEnforceOnlyARejectedTokenIsRefused() {
		assertEquals(Result.ALLOW, PublicPostGuard.decide(false, true, false, null, false, false));
		assertEquals(Result.ALLOW, PublicPostGuard.decide(false, true, true, Verdict.PASSED, true, false));
		assertEquals(Result.RECAPTCHA_REQUIRED, PublicPostGuard.decide(false, true, true, Verdict.FAILED, false, false));
	}

	@Test
	void enforceNeedsPageTokenAndVerifiedSession() {
		assertEquals(Result.FORBIDDEN, PublicPostGuard.decide(true, true, false, Verdict.PASSED, true, false));
		assertEquals(Result.RECAPTCHA_REQUIRED, PublicPostGuard.decide(true, true, true, null, false, false));
		assertEquals(Result.ALLOW, PublicPostGuard.decide(true, true, true, null, true, false));
		assertEquals(Result.ALLOW, PublicPostGuard.decide(true, true, true, Verdict.PASSED, true, false));
	}

	@Test
	void enforceWithoutRecaptchaKeysStillChecksPageTokenAndLimit() {
		assertEquals(Result.ALLOW, PublicPostGuard.decide(true, false, true, null, false, false));
		assertEquals(Result.FORBIDDEN, PublicPostGuard.decide(true, false, false, null, false, false));
		assertEquals(Result.TOO_MANY_REQUESTS, PublicPostGuard.decide(true, false, true, null, false, true));
	}

	@Test
	void overLimitIsRefusedEvenWhenVerified() {
		assertEquals(Result.TOO_MANY_REQUESTS, PublicPostGuard.decide(true, true, true, null, true, true));
	}

	@Test
	void rateWindowCountsPerMinute() {
		final PublicPostGuard.RateWindow window = new PublicPostGuard.RateWindow();
		for (int i = 0; i < 3; i++)
			assertFalse(window.countAndCheck(NOW + i, 3));
		assertTrue(window.countAndCheck(NOW + 10, 3));
		assertFalse(window.countAndCheck(NOW + 60_000, 3), "a new minute starts a new count");
	}

	@Test
	void googleWithoutVerdictDoesNotBlockPeople() {
		// quota used up or Google down: allowed even with enforce, like reCAPTCHA off
		assertEquals(Result.ALLOW, PublicPostGuard.decide(true, true, true, Verdict.UNAVAILABLE, false, false));
		assertEquals(Result.ALLOW, PublicPostGuard.decide(false, true, true, Verdict.UNAVAILABLE, false, false));
		// the page value and the POST limit still apply
		assertEquals(Result.FORBIDDEN, PublicPostGuard.decide(true, true, false, Verdict.UNAVAILABLE, false, false));
		assertEquals(Result.TOO_MANY_REQUESTS, PublicPostGuard.decide(true, true, true, Verdict.UNAVAILABLE, false, true));
	}

	@Test
	void reuseTimeFollowsSessionIdleTimeout() {
		assertEquals(590, PublicPostGuard.reuseSeconds(null));
	}
}
