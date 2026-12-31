package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.identity.internal.SignInSites;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.catalina.Valve;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.RemoteIpValve;
import org.apache.catalina.valves.ValveBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** The address of a login comes from the website, which forwards the one of the browser (spec 005). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ForwardedAddressTest extends CourseApiTest {

    private static final String BROWSER = "203.0.113.9";
    private static final String FAKED = "198.51.100.1";

    @LocalServerPort
    private int port;

    @Autowired
    private ServletWebServerApplicationContext context;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void storesTheAddressForwardedFromThePrivateNetwork() throws Exception {
        transaction.executeWithoutResult(
                _ -> findStudent(otherStudent).setPassword(passwordEncoder.encode("secret-1")));
        HttpRequest login = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .header(SignInSites.HEADER, STUDENT_SITE)
                .header("User-Agent", otherStudent)
                // The browser sent the first address itself. The proxy in front of the website added the second.
                .header("X-Forwarded-For", FAKED + ", " + BROWSER)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email": "%s", "password": "secret-1"}""".formatted(otherStudent)))
                .build();

        try (HttpClient client = HttpClient.newHttpClient()) {
            assertThat(client.send(login, HttpResponse.BodyHandlers.ofString()).body())
                    .contains("\"token\"");
        }

        assertThat(jdbcTemplate.queryForObject(
                        "select ip_address from session where user_agent = ?", String.class, otherStudent))
                .isEqualTo(BROWSER);
    }

    @Test
    void ignoresAnAddressForwardedFromAPublicOne() throws Exception {
        assertThat(addressSeenByTheApplication("10.0.0.5")).isEqualTo(FAKED);
        assertThat(addressSeenByTheApplication(BROWSER)).isEqualTo(BROWSER);
    }

    /** Runs the address filter of the real server, because a test cannot send a request from a public address. */
    private String addressSeenByTheApplication(String sender) throws Exception {
        RemoteIpValve configured = findRemoteIpValve();
        RemoteIpValve valve = new RemoteIpValve();
        valve.setRemoteIpHeader(configured.getRemoteIpHeader());
        valve.setInternalProxies(configured.getInternalProxies());
        AtomicReference<String> seen = new AtomicReference<>();
        valve.setNext(new ValveBase() {
            @Override
            public void invoke(Request request, Response response) {
                seen.set(request.getRemoteAddr());
            }
        });
        org.apache.coyote.Request coyoteRequest = new org.apache.coyote.Request();
        coyoteRequest.getMimeHeaders().addValue("X-Forwarded-For").setString(FAKED);
        Request request = new Request(new Connector(), coyoteRequest);
        request.setRemoteAddr(sender);
        valve.invoke(request, null);
        return seen.get();
    }

    private RemoteIpValve findRemoteIpValve() {
        for (Valve valve : ((TomcatWebServer) context.getWebServer())
                .getTomcat()
                .getEngine()
                .getPipeline()
                .getValves()) {
            if (valve instanceof RemoteIpValve remoteIpValve) {
                return remoteIpValve;
            }
        }
        throw new AssertionError("Forwarded headers are not configured");
    }
}
