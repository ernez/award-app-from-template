package pl.piomin.services.myaward.support;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Headless browser flow against a real Keycloak: authorization code with PKCE (S256), exactly the flow the web and
 * mobile apps run, with a JDK HttpClient that never follows redirects. Each sign-in uses a fresh cookie jar, so no
 * single sign-on session leaks from one login into the next. No password grant is used.
 *
 * <p>Cookies are kept by a minimal jar of this class, not by {@code java.net.CookieManager}: Keycloak writes
 * {@code Version=1} cookies, which the JDK jar does not return for the host name {@code localhost}, and the login
 * form then fails with "Restart login cookie not found".
 */
public final class KeycloakTokenClient {

    private static final Pattern FORM_TAG = Pattern.compile("<form[^>]*id=\"kc-form-login\"[^>]*>", Pattern.DOTALL);
    private static final Pattern ACTION = Pattern.compile("action=\"([^\"]+)\"");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String issuer;

    public KeycloakTokenClient(String issuer) {
        this.issuer = issuer;
    }

    /** Login was refused: wrong credentials, a required action, or a redirect that is not the registered one. */
    public static class LoginRefusedException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public LoginRefusedException(String message) {
            super(message);
        }
    }

    /** Signs in through the browser flow and returns the access token. */
    public String signIn(String clientId, String redirectUri, String username, String password) {
        return (String) signInForTokens(clientId, redirectUri, username, password).get("access_token");
    }

    /**
     * Refreshes with the refresh token and returns the HTTP status and the parsed token response. Used to prove that
     * a refresh token cannot be replayed.
     */
    public RefreshResult refresh(String clientId, String refreshToken) {
        try {
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
            String form = "grant_type=refresh_token&client_id=" + enc(clientId) + "&refresh_token=" + enc(refreshToken);
            HttpResponse<String> response = http.send(
                    HttpRequest.newBuilder(URI.create(issuer + "/protocol/openid-connect/token"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                    HttpResponse.BodyHandlers.ofString());
            Map<String, Object> body = JSON.readValue(response.body(), new TypeReference<Map<String, Object>>() { });
            return new RefreshResult(response.statusCode(), body);
        } catch (IOException e) {
            throw new IllegalStateException("Refresh failed: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Refresh interrupted", e);
        }
    }

    /** Status and parsed body of a refresh-token request. */
    public record RefreshResult(int status, Map<String, Object> body) { }

    /** Signs in through the browser flow and returns the token endpoint response (access, refresh and id tokens). */
    public Map<String, Object> signInForTokens(String clientId, String redirectUri, String username, String password) {
        try {
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
            Map<String, String> cookies = new LinkedHashMap<>();
            String verifier = randomUrlSafe(48);
            String challenge = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));

            String authUrl = issuer + "/protocol/openid-connect/auth?"
                    + "response_type=code"
                    + "&client_id=" + enc(clientId)
                    + "&redirect_uri=" + enc(redirectUri)
                    + "&scope=openid"
                    + "&state=" + enc(randomUrlSafe(16))
                    + "&code_challenge=" + enc(challenge)
                    + "&code_challenge_method=S256";
            HttpResponse<String> loginPage = send(http, cookies, HttpRequest.newBuilder(URI.create(authUrl)).GET());
            if (loginPage.statusCode() != 200) {
                throw new LoginRefusedException("Authorization endpoint answered HTTP " + loginPage.statusCode());
            }
            String action = loginAction(loginPage.body());

            String form = "username=" + enc(username) + "&password=" + enc(password) + "&credentialId=";
            HttpResponse<String> submitted = send(http, cookies, HttpRequest.newBuilder(URI.create(action))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)));
            String location = submitted.headers().firstValue("Location").orElse("");
            if (submitted.statusCode() != 302 || !location.startsWith(redirectUri)) {
                throw new LoginRefusedException("Login refused (HTTP " + submitted.statusCode() + ")");
            }
            String code = queryParameter(location, "code");
            if (code == null) {
                throw new LoginRefusedException("Redirect carried no authorization code");
            }

            String tokenForm = "grant_type=authorization_code"
                    + "&code=" + enc(code)
                    + "&redirect_uri=" + enc(redirectUri)
                    + "&client_id=" + enc(clientId)
                    + "&code_verifier=" + enc(verifier);
            HttpResponse<String> token = send(http, cookies,
                    HttpRequest.newBuilder(URI.create(issuer + "/protocol/openid-connect/token"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(tokenForm)));
            if (token.statusCode() != 200) {
                throw new LoginRefusedException("Token endpoint answered HTTP " + token.statusCode());
            }
            return JSON.readValue(token.body(), new TypeReference<Map<String, Object>>() { });
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Sign-in flow failed: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Sign-in flow interrupted", e);
        }
    }

    /** The decoded payload of a JWT (Base64URL, no signature check): for assertions only, never for trust. */
    public static Map<String, Object> payload(String jwt) {
        String[] parts = jwt.split("\\.");
        byte[] json = Base64.getUrlDecoder().decode(parts[1]);
        return JSON.readValue(new String(json, StandardCharsets.UTF_8), new TypeReference<Map<String, Object>>() { });
    }

    /** {@code realm_access.roles}, or an empty list when the claim is absent. */
    @SuppressWarnings("unchecked")
    public static List<String> roles(Map<String, Object> payload) {
        Object realmAccess = payload.get("realm_access");
        if (realmAccess instanceof Map<?, ?> map && map.get("roles") instanceof List<?> roles) {
            return (List<String>) roles;
        }
        return List.of();
    }

    /** The {@code aud} claim, which Keycloak writes as a string for one audience and as an array for several. */
    @SuppressWarnings("unchecked")
    public static List<String> audience(Map<String, Object> payload) {
        Object aud = payload.get("aud");
        if (aud instanceof String single) {
            return List.of(single);
        }
        if (aud instanceof List<?> many) {
            return (List<String>) many;
        }
        return List.of();
    }

    /** Sends the request with the jar's cookies and stores the cookies the response sets. */
    private static HttpResponse<String> send(HttpClient http, Map<String, String> cookies, HttpRequest.Builder request)
            throws IOException, InterruptedException {
        if (!cookies.isEmpty()) {
            StringBuilder header = new StringBuilder();
            cookies.forEach((name, value) -> header.append(header.isEmpty() ? "" : "; ").append(name).append('=').append(value));
            request.header("Cookie", header.toString());
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        for (String setCookie : response.headers().allValues("Set-Cookie")) {
            String pair = setCookie.split(";", 2)[0];
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = pair.substring(0, eq).trim();
            String value = pair.substring(eq + 1).trim();
            if (value.isEmpty() || setCookie.toLowerCase(java.util.Locale.ROOT).contains("max-age=0")) {
                cookies.remove(name);
            } else {
                cookies.put(name, value);
            }
        }
        return response;
    }

    private static String loginAction(String html) {
        Matcher form = FORM_TAG.matcher(html);
        if (!form.find()) {
            throw new LoginRefusedException("No login form in the authorization response");
        }
        Matcher action = ACTION.matcher(form.group());
        if (!action.find()) {
            throw new LoginRefusedException("The login form has no action");
        }
        return action.group(1).replace("&amp;", "&");
    }

    private static String queryParameter(String url, String name) {
        int query = url.indexOf('?');
        if (query < 0) {
            return null;
        }
        for (String pair : url.substring(query + 1).split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String randomUrlSafe(int bytes) {
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer);
    }
}
