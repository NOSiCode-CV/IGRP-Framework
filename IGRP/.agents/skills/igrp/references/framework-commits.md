# Committing to the IGRP framework repository

Applies to the framework itself (`igrp-web-framework`, module `IGRP`), not to projects built on it.

## Version and message go together

Every commit message starts with the version, and **the same commit sets that version in the code**:

- Message: `v<VERSION>: <what changed>`, e.g. `v2.1.1.261214: Let public POSTs through when Google gives no reCAPTCHA verdict ...; update version to 261214.`
- Code: `IGRP/src/main/java/nosi/core/config/Config.java`, constant `public static final String VERSION = "<VERSION>";`
- `<VERSION>` is `<line>.<YYMMDD>` with today's date:
  - 2.x, branch `igrp-horizon-dev` (Java 17, `jakarta.servlet`): `2.1.1.YYMMDD`
  - 1.x, branch `develop` (Java 8, `javax.servlet`): `1.9.1.YYMMDD`
- Before committing, read `Config.VERSION`. If its date is not today, change it to today's date in the same commit and end the message with `update version to YYMMDD.` If several commits are made on the same day, they share that version and only the first one changes `Config.java`.
- The message must never name a version that `Config.VERSION` does not have after the commit. Check with `git show HEAD -- IGRP/src/main/java/nosi/core/config/Config.java`.

## Both release lines

A fix made on one line is usually ported to the other (adapted to Java 8 / `javax.servlet` on 1.x). Each line gets its own commit, with its own version prefix and its own `Config.VERSION` change.

## What not to commit

Developers' working copies often hold local settings. Stage only the files of the change (`git add <paths>`, never `git add -A` / `git commit -a`), and look at the staged diff before committing:

- `config/common/main.xml`: local tokens (`Bearer ...`), service URLs, `igrp.pwdRecover`, `ids.oauth2-openid.*` values. If the change needs a `main.xml` edit (e.g. a commented example block), stage only that part.
- `pom.xml`: local TomEE ports (`tomeeHttpPort`, `debugPort`), logging dependencies or scopes changed for local runs.
- `hibernate-igrp-core.cfg.xml`: `hibernate.hbm2ddl.auto` changed for local runs.
- `.gitignore` files with personal app paths, IDE or agent files.
- Real secrets anywhere (reCAPTCHA secret, `igrp.secret.key`, passwords): use placeholders in examples.

If unsure whether a modified file belongs to the change, leave it out and say so.
