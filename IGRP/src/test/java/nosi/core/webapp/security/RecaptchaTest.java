package nosi.core.webapp.security;

import nosi.core.webapp.security.Recaptcha.Verdict;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecaptchaTest {

	@AfterEach
	void forgetPause() {
		Recaptcha.resetPause();
	}

	@Test
	void acceptsSuccessWithScoreAtOrAboveMinimum() {
		assertEquals(Verdict.PASSED, Recaptcha.evaluate("{\"success\":true,\"score\":0.9,\"action\":\"submit\",\"hostname\":\"eservices.inps.cv\"}", 0.5));
		assertEquals(Verdict.PASSED, Recaptcha.evaluate("{\"success\":true,\"score\":0.5}", 0.5));
	}

	@Test
	void rejectsLowScore() {
		assertEquals(Verdict.FAILED, Recaptcha.evaluate("{\"success\":true,\"score\":0.1}", 0.5));
	}

	@Test
	void rejectsBadTokens() {
		assertEquals(Verdict.FAILED, Recaptcha.evaluate("{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}", 0.5));
		assertEquals(Verdict.FAILED, Recaptcha.evaluate("{\"success\":false,\"error-codes\":[\"timeout-or-duplicate\"]}", 0.5));
		assertEquals(Verdict.FAILED, Recaptcha.evaluate("{\"success\":false,\"error-codes\":[\"invalid-input-secret\",\"invalid-input-response\"]}", 0.5));
		assertEquals(Verdict.FAILED, Recaptcha.evaluate("{\"success\":false}", 0.5));
		assertEquals(Verdict.FAILED, Recaptcha.evaluate("{\"score\":0.9}", 0.5));
	}

	@Test
	void answersThatSayNothingAboutTheVisitorAreUnavailable() {
		assertEquals(Verdict.UNAVAILABLE, Recaptcha.evaluate("{\"success\":false,\"error-codes\":[\"invalid-input-secret\"]}", 0.5));
		assertEquals(Verdict.UNAVAILABLE, Recaptcha.evaluate("{\"success\":false,\"error-codes\":[\"missing-input-secret\",\"bad-request\"]}", 0.5));
		assertEquals(Verdict.UNAVAILABLE, Recaptcha.evaluate("not json", 0.5));
		assertEquals(Verdict.UNAVAILABLE, Recaptcha.evaluate("", 0.5));
	}

	@Test
	void acceptsSuccessWithoutScore() {
		// v2 keys answer without a score
		assertEquals(Verdict.PASSED, Recaptcha.evaluate("{\"success\":true}", 0.5));
	}

	@Test
	void quotaErrorPausesLongerThanOtherFailures() {
		assertEquals(Recaptcha.QUOTA_PAUSE_MS, Recaptcha.pauseFor(429));
		assertEquals(Recaptcha.OUTAGE_PAUSE_MS, Recaptcha.pauseFor(503));
		assertEquals(Recaptcha.OUTAGE_PAUSE_MS, Recaptcha.pauseFor(400));
	}

	@Test
	void whilePausedGoogleIsNotAsked() {
		Recaptcha.pause(60_000, "test");
		// no network call: the answer comes from the pause
		assertEquals(Verdict.UNAVAILABLE, Recaptcha.verify("any-token", "127.0.0.1"));
	}
}
