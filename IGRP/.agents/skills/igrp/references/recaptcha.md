# reCAPTCHA v3, signed page value and POST limit on public pages

Applies to anonymous visitors on public pages (`isPublic=1`). Logged-in users are not affected. Classes: `nosi.core.webapp.security.Recaptcha`, `nosi.core.webapp.security.PublicPostGuard`, called from `AuthenticationFilter`.

## What it does

1. **Signed page value**: every public page carries a value signed by the server (HMAC, valid 4 h, no call to Google). The browser sends it with every POST (header `X-IGRP-Page-Token` or field `igrp-page-token`).
2. **reCAPTCHA v3**: when keys are set, the page loads Google's script; before a POST the browser gets a token (header `X-IGRP-Recaptcha-Token` or field `recaptcha-token`). The server asks Google once; if the score is at least `min_score` the visitor's session counts as verified for 10 minutes, so later POSTs need no new token. If Google gives no verdict (HTTP 429 when the free monthly quota of 10,000 assessments is used up, timeout, HTTP 5xx, or a wrong secret key), the POST is let through as if reCAPTCHA were off and a warning is logged; Google is then not asked again for 10 minutes after a 429, 1 minute otherwise. The page value and the POST limit still apply.
3. **POST limit**: with `enforce=true`, at most `max_posts_per_minute` POSTs per visitor session.

The framework JS (`IGRP.targets.js`) and XSL (`parts.head.xsl`, `IGRP-home-include.tmpl.xsl`) do all this for standard pages. No page or controller change is needed. The JS wraps `XMLHttpRequest` (so jQuery `$.ajax` too), `form.submit()` and form submit events; custom code that POSTs with `fetch()` or from another origin must add the headers itself (values in the page globals `igrpPageToken` and, via `IGRPPublicGuard`, the reCAPTCHA token).

## Setup on a server

1. In the reCAPTCHA admin console create a **v3** key. List **every host** the app is opened from (`localhost`, test and production domains). A wrong host gives low scores or `success:false`.
2. Set the values in `src/main/resources/config/common/main.xml` (or the server's copy), or as environment variables with `IGRP_ENV_VARIABLE_SCAN=true`:

| main.xml key | Environment variable | Default | Meaning |
|---|---|---|---|
| `igrp.recaptcha.site_key` | `IGRP_RECAPTCHA_SITE_KEY` | empty | Public key, sent to the browser |
| `igrp.recaptcha.secret_key` | `IGRP_RECAPTCHA_SECRET_KEY` | empty | Secret, stays on the server. Prefer the env var; never commit it |
| `igrp.recaptcha.min_score` | `IGRP_RECAPTCHA_MIN_SCORE` | `0.5` | 0.0–1.0; lower it if real visitors are refused |
| `igrp.recaptcha.enforce` | `IGRP_RECAPTCHA_ENFORCE` | `false` | `true` refuses POSTs without a valid page value, without a verified session, or over the limit |
| `igrp.recaptcha.max_posts_per_minute` | `IGRP_RECAPTCHA_MAX_POSTS_PER_MINUTE` | `30` | Per session; `0` = no limit; only with enforce |
| `igrp.secret.key` | `IGRP_SECRET_KEY` | random per start | Signs the page value. Set the same value on every node, or page values break after a restart and across a cluster |

reCAPTCHA is **off** while `site_key` or `secret_key` is empty. Restart after changing `main.xml`.

```xml
<entry key="igrp.recaptcha.site_key">SITE_KEY</entry>
<entry key="igrp.recaptcha.secret_key"></entry> <!-- set IGRP_RECAPTCHA_SECRET_KEY instead -->
<entry key="igrp.recaptcha.min_score">0.5</entry>
<entry key="igrp.recaptcha.enforce">false</entry>
<entry key="igrp.recaptcha.max_posts_per_minute">30</entry>
<entry key="igrp.secret.key"></entry> <!-- set IGRP_SECRET_KEY instead -->
```

## Rollout

1. Start with `enforce=false`: tokens that arrive are checked, nothing is refused for missing ones. Watch the server log for `reCAPTCHA score … below …` and `reCAPTCHA rejected`.
2. Test every public page, especially custom layouts or JS that POST without the IGRP helpers (they must send the page value and token headers or fields).
3. Then set `enforce=true`.

## Responses the browser may get

- `403` with header `X-IGRP-Recaptcha: required`: a fresh token is needed (bot score, or an old token). The IGRP JS drops its "verified" state, so the visitor's next POST fetches a new token.
- `403` without that header: missing/invalid page value (enforce on). Usually a page open longer than 4 h, or a different `igrp.secret.key` between nodes/restarts.
- `429`: over `max_posts_per_minute`.
- Message "Não foi possível validar o reCAPTCHA…": the Google script failed or timed out in the browser (blocked domain, wrong site key, no internet).

## In application code

For a public action that must only run after a human check:

```java
if (!nosi.core.webapp.security.Recaptcha.isRequestValid(Igrp.getInstance().getRequest())) {
    Core.setMessageError("Validação reCAPTCHA falhou.");
    return this.forward("<app>", "<page>", "index");
}
```

`isRequestValid` is true when reCAPTCHA is off, or when this request had an accepted token or came from a verified session.
