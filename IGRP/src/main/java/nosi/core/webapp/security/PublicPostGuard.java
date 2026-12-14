package nosi.core.webapp.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import nosi.core.config.ConfigCommonMainConstants;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.logging.Logger;

/**
 * Protects POST requests that anonymous visitors send to public pages.
 * <ul>
 *   <li><b>Signed page value</b>: every public page carries a short-lived value signed by the server
 *   (HMAC, no Google call). With {@code igrp.recaptcha.enforce=true} a POST without a valid one is refused.</li>
 *   <li><b>Verified session</b>: when Google accepts a reCAPTCHA token, the visitor's session counts as verified
 *   for {@link #VERIFIED_TTL_MS}. While it is, further POSTs (remote calls and submits) need no new token,
 *   so Google is asked about once per visit instead of once per request.</li>
 *   <li><b>Limit</b>: with enforce on, a session may send at most {@code igrp.recaptcha.max_posts_per_minute}
 *   POSTs a minute (default 30), counted on the server only.</li>
 * </ul>
 * The browser sends the values as headers ({@link #PAGE_TOKEN_HEADER}, {@link #RECAPTCHA_TOKEN_HEADER}) or as
 * form fields ({@link #PAGE_TOKEN_PARAM}, {@link Recaptcha#TOKEN_PARAM}). The header X-IGRP-REMOTE is not trusted.
 */
public final class PublicPostGuard {

	public static final String PAGE_TOKEN_PARAM = "igrp-page-token";
	public static final String PAGE_TOKEN_HEADER = "X-IGRP-Page-Token";
	public static final String RECAPTCHA_TOKEN_HEADER = "X-IGRP-Recaptcha-Token";
	/** Sent back with value "required" when the browser must get a new reCAPTCHA token and try again. */
	public static final String RECAPTCHA_REQUIRED_HEADER = "X-IGRP-Recaptcha";

	static final long PAGE_TOKEN_TTL_MS = 4L * 60 * 60 * 1000;
	static final long VERIFIED_TTL_MS = 10L * 60 * 1000;
	static final int DEFAULT_MAX_POSTS_PER_MINUTE = 30;

	private static final String VERIFIED_UNTIL_ATTRIBUTE = "igrp.recaptcha.verified_until";
	private static final String RATE_ATTRIBUTE = "igrp.public.post_rate";
	private static final String SIGN_PREFIX = "igrp-public-page|";
	private static final Logger LOG = Logger.getLogger(PublicPostGuard.class.getName());

	public enum Result { ALLOW, FORBIDDEN, RECAPTCHA_REQUIRED, TOO_MANY_REQUESTS }

	private PublicPostGuard() {
	}

	/** Checks a request from an anonymous visitor to a public page. */
	public static Result check(HttpServletRequest request) {
		if (!"POST".equalsIgnoreCase(request.getMethod()))
			return Result.ALLOW;
		final long now = System.currentTimeMillis();
		final boolean enforce = Recaptcha.isEnforced();
		final boolean recaptchaOn = Recaptcha.isEnabled();
		final String route = request.getParameter("r");

		final boolean pageTokenOk = isPageTokenValid(
				firstNonBlank(request.getHeader(PAGE_TOKEN_HEADER), request.getParameter(PAGE_TOKEN_PARAM)), now);
		if (enforce && !pageTokenOk) {
			LOG.warning("Public POST refused: missing or invalid page value (" + route + ")");
			return Result.FORBIDDEN;
		}

		boolean sessionVerified = isSessionVerified(request.getSession(false), now);
		Recaptcha.Verdict verdict = null;
		final String token = firstNonBlank(request.getHeader(RECAPTCHA_TOKEN_HEADER), request.getParameter(Recaptcha.TOKEN_PARAM));
		// a verified session needs no Google call, even if the browser sent an (old) token
		if (recaptchaOn && !sessionVerified && token != null) {
			verdict = Recaptcha.verify(token, request.getRemoteAddr());
			if (verdict == Recaptcha.Verdict.PASSED) {
				request.getSession(true).setAttribute(VERIFIED_UNTIL_ATTRIBUTE, now + VERIFIED_TTL_MS);
				sessionVerified = true;
			}
		}
		// no verdict from Google (quota used up, outage): treated as if reCAPTCHA were off, the session stays unverified
		if (sessionVerified || verdict == Recaptcha.Verdict.UNAVAILABLE)
			request.setAttribute(Recaptcha.VALID_ATTRIBUTE, Boolean.TRUE);

		final int max = maxPostsPerMinute();
		final boolean overLimit = enforce && max > 0 && rateOf(request.getSession(true)).countAndCheck(now, max);

		final Result result = decide(enforce, recaptchaOn, pageTokenOk, verdict, sessionVerified, overLimit);
		if (result != Result.ALLOW)
			LOG.warning("Public POST refused: " + result + " (" + route + ")");
		return result;
	}

	/**
	 * The rules, without side effects.
	 * @param verdict null when no reCAPTCHA token was checked
	 */
	static Result decide(boolean enforce, boolean recaptchaOn, boolean pageTokenOk, Recaptcha.Verdict verdict,
						 boolean sessionVerified, boolean overLimit) {
		if (enforce && !pageTokenOk)
			return Result.FORBIDDEN;
		// a rejected token (bot, or an old token left in the form) asks the browser for a fresh one
		if (verdict == Recaptcha.Verdict.FAILED)
			return Result.RECAPTCHA_REQUIRED;
		// Google gave no verdict (quota used up, outage): do not block people for it; page value and limit still apply
		if (enforce && recaptchaOn && !sessionVerified && verdict != Recaptcha.Verdict.UNAVAILABLE)
			return Result.RECAPTCHA_REQUIRED;
		if (overLimit)
			return Result.TOO_MANY_REQUESTS;
		return Result.ALLOW;
	}

	/** A new signed page value, valid for {@link #PAGE_TOKEN_TTL_MS}. */
	public static String newPageToken() {
		return newPageToken(System.currentTimeMillis(), KeyHolder.KEY);
	}

	static String newPageToken(long now, byte[] key) {
		final long expires = now + PAGE_TOKEN_TTL_MS;
		return expires + "." + sign(expires, key);
	}

	static boolean isPageTokenValid(String token, long now) {
		return isPageTokenValid(token, now, KeyHolder.KEY);
	}

	static boolean isPageTokenValid(String token, long now, byte[] key) {
		if (token == null)
			return false;
		final int dot = token.indexOf('.');
		if (dot <= 0)
			return false;
		final long expires;
		try {
			expires = Long.parseLong(token.substring(0, dot));
		} catch (NumberFormatException e) {
			return false;
		}
		if (expires < now || expires > now + PAGE_TOKEN_TTL_MS + 60_000)
			return false;
		return MessageDigest.isEqual(sign(expires, key).getBytes(StandardCharsets.US_ASCII),
				token.substring(dot + 1).getBytes(StandardCharsets.US_ASCII));
	}

	/**
	 * How long (seconds) the browser may keep using a verified session before it asks Google again:
	 * the shorter of the verified period and the session's idle timeout, less a 10 s margin.
	 */
	public static int reuseSeconds(HttpSession session) {
		final int ttl = (int) (VERIFIED_TTL_MS / 1000);
		int idle = session != null ? session.getMaxInactiveInterval() : ttl;
		if (idle <= 0)
			idle = ttl;
		return Math.max(0, Math.min(ttl, idle) - 10);
	}

	static boolean isSessionVerified(HttpSession session, long now) {
		if (session == null)
			return false;
		final Object until = session.getAttribute(VERIFIED_UNTIL_ATTRIBUTE);
		return until instanceof Long && (Long) until > now;
	}

	static int maxPostsPerMinute() {
		final String value = trim(Recaptcha.setting(ConfigCommonMainConstants.IGRP_RECAPTCHA_MAX_POSTS_PER_MINUTE));
		if (value.isEmpty())
			return DEFAULT_MAX_POSTS_PER_MINUTE;
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			LOG.warning("Invalid igrp.recaptcha.max_posts_per_minute '" + value + "', using " + DEFAULT_MAX_POSTS_PER_MINUTE);
			return DEFAULT_MAX_POSTS_PER_MINUTE;
		}
	}

	private static RateWindow rateOf(HttpSession session) {
		Object rate = session.getAttribute(RATE_ATTRIBUTE);
		if (!(rate instanceof RateWindow)) {
			rate = new RateWindow();
			session.setAttribute(RATE_ATTRIBUTE, rate);
		}
		return (RateWindow) rate;
	}

	/** POST counter for one session over a fixed one-minute window. */
	static final class RateWindow implements Serializable {
		private static final long serialVersionUID = 1L;
		private long windowStart;
		private int count;

		/** Counts one request; true when the limit is now exceeded. */
		synchronized boolean countAndCheck(long now, int max) {
			if (now - windowStart >= 60_000) {
				windowStart = now;
				count = 0;
			}
			count++;
			return count > max;
		}
	}

	private static String sign(long expires, byte[] key) {
		try {
			final Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key, "HmacSHA256"));
			final byte[] sig = mac.doFinal((SIGN_PREFIX + expires).getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("HmacSHA256 not available", e);
		}
	}

	/** Loaded on first use, so the configuration is read only when a page value is needed. */
	private static final class KeyHolder {
		static final byte[] KEY = signingKey();
	}

	/**
	 * Signing key: derived from igrp.secret.key when it is set (same on every node of a cluster),
	 * otherwise random per start (page values then stop working after a restart, and across nodes).
	 */
	private static byte[] signingKey() {
		final String secret = trim(Recaptcha.setting(ConfigCommonMainConstants.IGRP_SECRET_KEY));
		try {
			if (!secret.isEmpty())
				return MessageDigest.getInstance("SHA-256").digest(("igrp-page-token|" + secret).getBytes(StandardCharsets.UTF_8));
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("SHA-256 not available", e);
		}
		final byte[] key = new byte[32];
		new SecureRandom().nextBytes(key);
		return key;
	}

	private static String firstNonBlank(String a, String b) {
		if (a != null && !a.trim().isEmpty())
			return a.trim();
		if (b != null && !b.trim().isEmpty())
			return b.trim();
		return null;
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}
}
