package ch.fasteque.omen.demo;

import ch.fasteque.omen.Omen;
import ch.fasteque.omen.OmenStrictModeException;
import ch.fasteque.omen.okhttp.OmenInterceptor;
import ch.fasteque.omen.okhttp.OmenStrictModeIOException;
import ch.fasteque.omen.preset.Presets;
import ch.fasteque.omen.micrometer.OmenMetrics;
import ch.fasteque.omen.spring.OmenClientHttpRequestInterceptor;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Omen watches HTTP response headers (Deprecation, Sunset, RateLimit...) and logs a notice
 * when an API you call is being retired or throttled. This demo shows it in five steps.
 */
public class OmenDemo {

    // httpbin.org/response-headers echoes every query parameter back as a response header,
    // so this URL returns "Deprecation: @1688169599" (deprecated since 2023)
    // and "Sunset: <a date in 2031>" (shutdown announced for later).
    static final String URL = "https://httpbin.org/response-headers"
            + "?Deprecation=" + encode("@1688169599")
            + "&Sunset=" + encode("Wed, 31 Dec 2031 23:59:59 GMT");

    public static void main(String[] args) throws IOException {
        // Omen logs through System.Logger (java.util.logging by default). One line per notice.
        // java.util.logging writes to stderr, so the demo prints there too: one stream keeps the order.
        System.setProperty("java.util.logging.SimpleFormatter.format", "    [%4$s] %3$s: %5$s%n");

        // Step 1: an Omen instance with the two built-in presets.
        // Omen remembers what it already reported, so each step builds its own instance
        // to start with a clean memory.
        Omen omen = newOmen();

        // Step 2a: OkHttp. The interceptor only reads response headers; it changes nothing.
        System.err.println("\n== Step 2a: OkHttp call");
        OkHttpClient okHttp = new OkHttpClient.Builder()
                .addInterceptor(new OmenInterceptor(omen))
                .build();
        callWithOkHttp(okHttp);

        // Step 2b: Spring RestClient, with a fresh Omen so its warnings are shown again.
        System.err.println("\n== Step 2b: Spring RestClient call");
        RestClient restClient = RestClient.builder()
                .requestInterceptor(new OmenClientHttpRequestInterceptor(newOmen()))
                .build();
        String status = restClient.get().uri(java.net.URI.create(URL))
                .retrieve().toBodilessEntity().getStatusCode().toString();
        System.err.println("    response: " + status);

        // Step 3: same URL twice on the same Omen. Notices are kept once per
        // rule, level and endpoint, so only the first call logs.
        System.err.println("\n== Step 3: two calls, one Omen -> warns only once");
        OkHttpClient once = new OkHttpClient.Builder()
                .addInterceptor(new OmenInterceptor(newOmen()))
                .build();
        System.err.println("  call 1:");
        callWithOkHttp(once);
        System.err.println("  call 2:");
        callWithOkHttp(once);

        // Step 4: strict mode turns a WARN or ERROR notice into a failed call.
        // Handy in tests: the build breaks as soon as you call a deprecated API.
        System.err.println("\n== Step 4: strict mode");
        Omen strictOmen = Omen.builder()
                .preset(Presets.deprecation())
                .preset(Presets.rateLimit())
                .strict()
                .build();

        // OkHttp fails with OmenStrictModeIOException (an IOException).
        OkHttpClient strictOkHttp = new OkHttpClient.Builder()
                .addInterceptor(new OmenInterceptor(strictOmen))
                .build();
        try {
            callWithOkHttp(strictOkHttp);
        } catch (OmenStrictModeIOException e) {
            System.err.println("    OkHttp threw " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }

        // RestClient fails with OmenStrictModeException, thrown as-is.
        RestClient strictRestClient = RestClient.builder()
                .requestInterceptor(new OmenClientHttpRequestInterceptor(Omen.builder()
                        .preset(Presets.deprecation())
                        .strict()
                        .build()))
                .build();
        try {
            strictRestClient.get().uri(java.net.URI.create(URL)).retrieve().toBodilessEntity();
        } catch (OmenStrictModeException e) {
            System.err.println("    RestClient threw " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }

        // Step 5: metrics. OmenMetrics is a match listener: it increments the "omen.matches"
        // counter on every match, including the repeats the log leaves out.
        System.err.println("\n== Step 5: metrics -> logs once, counts every call");
        MeterRegistry registry = new SimpleMeterRegistry();
        OkHttpClient measured = new OkHttpClient.Builder()
                .addInterceptor(new OmenInterceptor(Omen.builder()
                        .preset(Presets.deprecation())
                        .preset(Presets.rateLimit())
                        .matchListener(new OmenMetrics(registry))
                        .build()))
                .build();
        for (int call = 1; call <= 3; call++) {
            System.err.println("  call " + call + ":");
            callWithOkHttp(measured);
        }
        // The counter is tagged by rule, level and host; add up all its series.
        double matches = registry.find(OmenMetrics.METRIC_NAME).counters().stream()
                .mapToDouble(Counter::count).sum();
        System.err.println("    " + OmenMetrics.METRIC_NAME + " count: " + (long) matches);
    }

    /** Step 1: deprecation preset (Deprecation, Sunset, Link) + rate-limit preset (RateLimit...). */
    static Omen newOmen() {
        return Omen.builder()
                .preset(Presets.deprecation())
                .preset(Presets.rateLimit())
                .build();
    }

    static void callWithOkHttp(OkHttpClient client) throws IOException {
        try (Response response = client.newCall(new Request.Builder().url(URL).build()).execute()) {
            System.err.println("    response: " + response.code());
        }
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
