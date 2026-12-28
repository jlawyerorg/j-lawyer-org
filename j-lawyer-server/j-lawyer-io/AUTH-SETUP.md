# Web-UI Authentication Setup (JWT Bearer, additive to HTTP Basic)

This documents the server-side setup for the browser login flow of the web UI
(OpenSpec change `add-web-client`, design.md **Decision 5**). It is **additive**: existing
HTTP Basic REST clients and the EJB-based Swing client keep working unchanged.

## How it fits together

```
SPA  --POST /j-lawyer-io/rest/v8/auth/login {user,password}-->  AuthenticationEndpointV8
                                                                   | verifies via SecurityService.authenticateAndGetRoles
                                                                   | signs RS256 JWT with the PRIVATE key (j-lawyer-jwt.p12)
     <-- 200 {accessToken} + Set-Cookie: JLAWYER_REFRESH (httpOnly) --
SPA  --GET /j-lawyer-io/rest/v8/... Authorization: Bearer <jwt>-->  Undertow/Elytron
                                                                   | token-realm verifies JWT with the PUBLIC key (same keystore)
                                                                   | establishes SecurityIdentity in jlawyer-security-domain
                                                                   | => getCallerPrincipal() + @RolesAllowed work in the EJBs
```

The access token is short-lived (15 min) and kept in memory by the SPA. The refresh token
is longer-lived (8 h) and delivered as an httpOnly cookie; `POST .../auth/refresh` mints a
new access token, `POST .../auth/logout` clears the cookie.

## 1. Generate the signing keystore

The **same** PKCS#12 keystore is used by the deployment (to sign, private key) and by
Elytron (to verify, public certificate). Create it in the WildFly config directory:

```bash
cd $JBOSS_HOME/standalone/configuration
keytool -genkeypair -alias jwt -keyalg RSA -keysize 2048 -sigalg SHA256withRSA \
  -dname "CN=j-lawyer" -validity 3650 -storetype PKCS12 \
  -keystore j-lawyer-jwt.p12 -storepass changeit
```

Defaults line up out of the box: `JwtKeyProvider` looks for
`${jboss.server.config.dir}/j-lawyer-jwt.p12`, alias `jwt`, password `changeit`, and the
Elytron `key-store jlawyer-jwt-keystore` in `standalone.xml` points at the same file.

**Production:** use a strong store password and override both sides:
- deployment: `-Djlawyer.jwt.keystore.password=<pw>` (and optionally
  `-Djlawyer.jwt.keystore` / `-Djlawyer.jwt.keystore.alias`)
- Elytron: change `<credential-reference clear-text="changeit"/>` on `jlawyer-jwt-keystore`.

## 2. Elytron configuration (already in `docker/wildfly/standalone.xml`)

The committed docker `standalone.xml` contains all of it; apply the **same** edits to your
local `$JBOSS_HOME/standalone/configuration/standalone.xml`:

1. `key-store name="jlawyer-jwt-keystore"` (PKCS12) under `elytron/tls/key-stores`.
2. `token-realm name="jlawyer-jwt-realm"` with `<jwt issuer="j-lawyer" audience="j-lawyer-web"
   key-store="jlawyer-jwt-keystore" certificate="jwt"/>` under `elytron/security-realms`.
3. Add that realm to `security-domain jlawyer-security-domain` with
   `role-decoder="from-roles-attribute"` (roles come from the token's `roles` claim).
4. `http-authentication-factory name="jlawyer-http-authentication"` offering **BASIC + BEARER_TOKEN**
   against `jlawyer-security-domain`.
5. Point the **undertow** `application-security-domain jlawyer-application-security-domain`
   at `http-authentication-factory="jlawyer-http-authentication"` with
   `override-deployment-config="true"`. Leave the **ejb3** subsystem mapping on
   `security-domain="jlawyer-security-domain"` so the identity propagates to the EJB tier.

## 3. Public login path

`web.xml` marks `/rest/v8/auth/*` as a public (no auth-constraint) path so the SPA can log
in before it has a token; all other paths stay behind the `loginRole` constraint. A failed
login returns a plain `401` with **no** `WWW-Authenticate: Basic` header, so browsers never
raise the native Basic dialog.

## 4. Keep the refresh token out of the access log

**Check this before enabling the web UI on an existing WildFly.** The committed docker
`standalone.xml` has no access log and is not affected. A customized `standalone.xml` is
affected if its Undertow `<access-log>` pattern records cookies, for example:

```xml
<access-log pattern="... Cookie: &quot;%{i,COOKIE}&quot; Set-Cookie: &quot;%{o,SET-COOKIE}&quot; ..." use-server-log="true"/>
```

### What is exposed

| Pattern element | Logged on | Content |
|---|---|---|
| `%{o,SET-COOKIE}` | `POST .../auth/login`, `POST .../auth/refresh` | newly issued refresh token |
| `%{i,COOKIE}` | every request to `/j-lawyer-io/rest/v8/auth/*` that sends the cookie | current refresh token |

The `JLAWYER_REFRESH` value is written in clear text. `HttpOnly`, `Secure` and `SameSite`
do not help here: they protect the cookie in the browser, not in server-side logs.

Never log the `Authorization` request header (`%{i,Authorization}`) either. It contains the
access token, or for Basic clients the Base64-encoded user name and password.

### Why it matters

- Anyone who can read the log (other OS users, backups, log shipping, support bundles) can
  send the token to `POST .../auth/refresh` and gets a valid access token for that user,
  without knowing the password.
- A refresh token is valid for up to 8 h. Each refresh issues another one, so a session can
  be continued for up to 12 h after the original login.
- Tokens are stateless. Neither logout nor a refresh invalidates a token issued earlier; it
  stays usable until it expires.

### Check

```bash
cd $JBOSS_HOME/standalone
# pattern: any hit needs to be fixed
grep -niE '<access-log.*(cookie|authorization)' configuration/standalone.xml
# logs: lists the files that already contain refresh tokens
grep -lE 'JLAWYER_REFRESH=ey' log/*
```

### Fix

Remove the `Cookie:` and `Set-Cookie:` parts from the pattern and keep the rest. Either edit
`standalone.xml` while WildFly is stopped, or use the CLI on the running server (adjust the
server and host names and the pattern to your configuration):

```bash
cat > access-log.cli <<'EOF'
/subsystem=undertow/server=default-server/host=default-host/setting=access-log:write-attribute(name=pattern,value="%h %l %u %t \"%r\" %s %b \"%{i,Referer}\" \"%{i,User-Agent}\" Thread: \"%I\" TimeTaken: %T")
reload
EOF
$JBOSS_HOME/bin/jboss-cli.sh --connect --file=access-log.cli
```

The reload briefly interrupts all connected clients. Afterwards log in once through the web
UI and repeat the log check: no new entries may appear.

### If tokens have already been logged

1. Fix the pattern first, otherwise new tokens keep being written.
2. Restrict access to the log files (e.g. `chmod 640`), and delete or redact the affected
   ones, including rotated files, backups and copies in central log systems.
3. The logged tokens expire after 8 h at the latest. If you cannot wait, e.g. because the
   log has left the server, replace the signing key: back up and remove `j-lawyer-jwt.p12`,
   generate a new one (section 1) and restart WildFly. This invalidates **all** web UI
   tokens, so every web UI user has to log in again. Basic and Swing clients are not
   affected, apart from the restart.

## 5. Verify

```bash
# login (public) — expect 200 + JLAWYER_REFRESH cookie
curl -i -c cookies.txt -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"a"}' \
  http://localhost:8080/j-lawyer-io/rest/v8/auth/login

# call a protected endpoint with the returned access token — expect 200
curl -i -H "Authorization: Bearer <accessToken>" \
  http://localhost:8080/j-lawyer-io/rest/v1/cases/list/active

# refresh (sends the cookie) — expect 200 + new access token
curl -i -b cookies.txt -X POST http://localhost:8080/j-lawyer-io/rest/v8/auth/refresh

# existing Basic clients must still work unchanged — expect 200
curl -i -u admin:a http://localhost:8080/j-lawyer-io/rest/v1/cases/list/active
```

## Known limitations (v1)

- **No server-side access-token revocation.** Tokens are stateless; logout clears the
  refresh cookie but an already-issued access token remains valid until it expires (15 min).
- **Role changes are not immediate.** Roles are re-read from the database on every refresh, so
  a role change or a revoked `loginRole` takes effect with the next refresh. An access token
  issued before the change keeps its old roles until it expires (15 min).
- **2FA** (`otp` field) is accepted but not yet enforced — owned by the `add-two-factor-auth`
  change.
