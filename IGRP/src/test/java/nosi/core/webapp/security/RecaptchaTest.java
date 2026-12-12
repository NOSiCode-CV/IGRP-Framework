package nosi.core.webapp.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecaptchaTest {

	@Test
	void acceptsSuccessWithScoreAtOrAboveMinimum() {
		assertTrue(Recaptcha.evaluate("{\"success\":true,\"score\":0.9,\"action\":\"submit\",\"hostname\":\"eservices.inps.cv\"}", 0.5));
		assertTrue(Recaptcha.evaluate("{\"success\":true,\"score\":0.5}", 0.5));
	}

	@Test
	void rejectsLowScore() {
		assertFalse(Recaptcha.evaluate("{\"success\":true,\"score\":0.1}", 0.5));
	}

	@Test
	void rejectsUnsuccessfulOrBrokenAnswers() {
		assertFalse(Recaptcha.evaluate("{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}", 0.5));
		assertFalse(Recaptcha.evaluate("{\"score\":0.9}", 0.5));
		assertFalse(Recaptcha.evaluate("not json", 0.5));
		assertFalse(Recaptcha.evaluate("", 0.5));
	}

	@Test
	void acceptsSuccessWithoutScore() {
		// v2 keys answer without a score
		assertTrue(Recaptcha.evaluate("{\"success\":true}", 0.5));
	}
}
