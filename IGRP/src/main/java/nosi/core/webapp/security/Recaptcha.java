package nosi.core.webapp.security;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javax.servlet.http.HttpServletRequest;
import nosi.core.config.ConfigApp;
import nosi.core.config.ConfigCommonMainConstants;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Google reCAPTCHA v3 support for public pages.
 * <p>
 * The keys come from the server configuration (config/common/main.xml or, with
 * IGRP_ENV_VARIABLE_SCAN=true, environment variables), never from the page:
 * <ul>
 *   <li>{@code igrp.recaptcha.site_key} / {@code IGRP_RECAPTCHA_SITE_KEY}: public key, sent to the browser</li>
 *   <li>{@code igrp.recaptcha.secret_key} / {@code IGRP_RECAPTCHA_SECRET_KEY}: secret, used only here</li>
 *   <li>{@code igrp.recaptcha.min_score} / {@code IGRP_RECAPTCHA_MIN_SCORE}: lowest accepted score, default 0.5</li>
 *   <li>{@code igrp.recaptcha.enforce} / {@code IGRP_RECAPTCHA_ENFORCE}: when true, public POSTs need a signed page value
 *   and a verified session, and are rate limited (see {@link PublicPostGuard})</li>
 *   <li>{@code igrp.recaptcha.max_posts_per_minute} / {@code IGRP_RECAPTCHA_MAX_POSTS_PER_MINUTE}: limit per session, default 30, 0 = no limit</li>
 * </ul>
 * reCAPTCHA is off when the site key or the secret is missing.
 */
public final class Recaptcha {

	public static final String TOKEN_PARAM = "recaptcha-token";
	public static final String VALID_ATTRIBUTE = "igrp.recaptcha.valid";
	public static final double DEFAULT_MIN_SCORE = 0.5;

	private static final String VERIFY_URL = "https://www.google.com/recaptcha/api/siteverify";
	private static final int TIMEOUT_MS = 5000;
	private static final Logger LOG = Logger.getLogger(Recaptcha.class.getName());

	private Recaptcha() {
	}

	/** A value from main.xml, or from the environment when IGRP_ENV_VARIABLE_SCAN=true. */
	static String setting(ConfigCommonMainConstants key) {
		if (ConfigCommonMainConstants.isEnvironmentVariableScanActive()) {
			final String env = key.getEnvironmentVariable();
			if (env != null)
				return env;
		}
		return ConfigApp.getInstance().getMainSettings().getProperty(key.value());
	}

	public static String siteKey() {
		return trimToEmpty(setting(ConfigCommonMainConstants.IGRP_RECAPTCHA_SITE_KEY));
	}

	private static String secretKey() {
		return trimToEmpty(setting(ConfigCommonMainConstants.IGRP_RECAPTCHA_SECRET_KEY));
	}

	public static boolean isEnabled() {
		return !siteKey().isEmpty() && !secretKey().isEmpty();
	}

	public static boolean isEnforced() {
		return Boolean.parseBoolean(trimToEmpty(setting(ConfigCommonMainConstants.IGRP_RECAPTCHA_ENFORCE)));
	}

	public static double minScore() {
		final String value = trimToEmpty(setting(ConfigCommonMainConstants.IGRP_RECAPTCHA_MIN_SCORE));
		if (value.isEmpty())
			return DEFAULT_MIN_SCORE;
		try {
			return Double.parseDouble(value);
		} catch (NumberFormatException e) {
			LOG.warning("Invalid igrp.recaptcha.min_score '" + value + "', using " + DEFAULT_MIN_SCORE);
			return DEFAULT_MIN_SCORE;
		}
	}

	/**
	 * For application code that must only run after a human check (e.g. a public "save" action):
	 * true when reCAPTCHA is off, or when this request carried a token Google accepted or came from a verified session.
	 */
	public static boolean isRequestValid(HttpServletRequest request) {
		return !isEnabled() || Boolean.TRUE.equals(request.getAttribute(VALID_ATTRIBUTE));
	}

	/** Asks Google whether the token is valid, then applies {@link #evaluate}. */
	public static boolean verify(String token, String remoteIp) {
		try {
			final String body = "secret=" + enc(secretKey()) + "&response=" + enc(token)
					+ (remoteIp != null ? "&remoteip=" + enc(remoteIp) : "");
			final HttpURLConnection conn = (HttpURLConnection) new URL(VERIFY_URL).openConnection();
			conn.setRequestMethod("POST");
			conn.setConnectTimeout(TIMEOUT_MS);
			conn.setReadTimeout(TIMEOUT_MS);
			conn.setDoOutput(true);
			conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
			try (OutputStream out = conn.getOutputStream()) {
				out.write(body.getBytes(StandardCharsets.UTF_8));
			}
			final int status = conn.getResponseCode();
			final String json;
			try (InputStream in = status < 400 ? conn.getInputStream() : conn.getErrorStream()) {
				json = in == null ? "" : readAll(in);
			}
			if (status != 200) {
				LOG.warning("reCAPTCHA siteverify returned HTTP " + status);
				return false;
			}
			return evaluate(json, minScore());
		} catch (IOException | RuntimeException e) {
			LOG.log(Level.WARNING, "reCAPTCHA siteverify call failed", e);
			return false;
		}
	}

	/** Decides from Google's siteverify JSON: success must be true and, for v3, score >= minScore. */
	public static boolean evaluate(String json, double minScore) {
		final JsonObject obj;
		try {
			obj = JsonParser.parseString(json).getAsJsonObject();
		} catch (RuntimeException e) {
			LOG.warning("reCAPTCHA siteverify answer is not JSON");
			return false;
		}
		final JsonElement success = obj.get("success");
		if (success == null || !success.getAsBoolean()) {
			LOG.warning("reCAPTCHA rejected: " + obj.get("error-codes"));
			return false;
		}
		final JsonElement score = obj.get("score");
		if (score != null && score.getAsDouble() < minScore) {
			LOG.warning("reCAPTCHA score " + score.getAsDouble() + " below " + minScore
					+ " (host " + obj.get("hostname") + ", action " + obj.get("action") + ")");
			return false;
		}
		return true;
	}

	private static String enc(String value) throws IOException {
		return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
	}

	private static String readAll(InputStream in) throws IOException {
		final ByteArrayOutputStream buf = new ByteArrayOutputStream();
		final byte[] chunk = new byte[4096];
		int n;
		while ((n = in.read(chunk)) != -1)
			buf.write(chunk, 0, n);
		return new String(buf.toByteArray(), StandardCharsets.UTF_8);
	}

	private static String trimToEmpty(String value) {
		return value == null ? "" : value.trim();
	}
}
