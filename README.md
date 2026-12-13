# omen-demo

A small demo of [Omen](https://github.com/fasteque/omen-http). Omen reads HTTP response headers such as
`Deprecation`, `Sunset` and `RateLimit` and logs a warning when an API you call is being retired or throttled.

The demo uses the published artifacts from Maven Central:

- `ch.fasteque.omen:omen-okhttp:0.3.0` (brings OkHttp 5)
- `ch.fasteque.omen:omen-spring:0.3.0`, with `org.springframework:spring-web:7.1.0` for `RestClient`
- `ch.fasteque.omen:omen-micrometer:0.3.0`, with `io.micrometer:micrometer-core:1.18.0`

## Requirements

- JDK 17 or newer. The code is compiled for Java 17 (`--release 17`); CI builds on Java 25.
- Internet access: the demo calls `https://httpbin.org`.

## Run

```sh
./gradlew -q run
```

`./gradlew build` compiles the project without running the demo; CI runs only that.

The demo calls httpbin.org, so a network error there can occasionally make a run fail; just run it again.

## What it does

All the code is in [`OmenDemo.java`](src/main/java/ch/fasteque/omen/demo/OmenDemo.java). It calls
`https://httpbin.org/response-headers`, which echoes its query parameters back as response headers. The demo
uses this to get a `Deprecation` date in 2023 (the API is already deprecated) and a `Sunset` date in 2031.

1. **Build Omen** with the `Presets.deprecation()` and `Presets.rateLimit()` presets.
2. **Call the URL** once with OkHttp (`OmenInterceptor`) and once with Spring `RestClient`
   (`OmenClientHttpRequestInterceptor`). Each call logs a deprecation warning.
3. **Call the URL twice** with the same Omen. Only the first call warns: Omen reports each notice once per
   rule, level and endpoint.
4. **Strict mode** (`.strict()`): the same call fails. OkHttp throws `OmenStrictModeIOException` and
   `RestClient` throws `OmenStrictModeException`.
5. **Metrics**: register `OmenMetrics` with a Micrometer `SimpleMeterRegistry` as a match listener
   (`.matchListener(...)`) and call the URL three times. The log warns once, but the `omen.matches` counter
   reaches 3: metrics count every call.

Each step builds a new Omen instance. Omen remembers what it has already reported, so a shared instance would
stay silent after the first warning.

## Expected output

```
== Step 2a: OkHttp call
    [WARNING] ch.fasteque.omen: omen[deprecation] API deprecated since 2023-06-30T23:59:59Z; sunset at 2031-12-31T23:59:59Z on GET httpbin.org/response-headers (status 200)
    response: 200

== Step 2b: Spring RestClient call
    [WARNING] ch.fasteque.omen: omen[deprecation] API deprecated since 2023-06-30T23:59:59Z; sunset at 2031-12-31T23:59:59Z on GET httpbin.org/response-headers (status 200)
    response: 200 OK

== Step 3: two calls, one Omen -> warns only once
  call 1:
    [WARNING] ch.fasteque.omen: omen[deprecation] API deprecated since 2023-06-30T23:59:59Z; sunset at 2031-12-31T23:59:59Z on GET httpbin.org/response-headers (status 200)
    response: 200
  call 2:
    response: 200

== Step 4: strict mode
    OkHttp threw OmenStrictModeIOException: Omen strict mode: 1 notice(s): [deprecation WARN] API deprecated since 2023-06-30T23:59:59Z; sunset at 2031-12-31T23:59:59Z
    RestClient threw OmenStrictModeException: Omen strict mode: 1 notice(s): [deprecation WARN] API deprecated since 2023-06-30T23:59:59Z; sunset at 2031-12-31T23:59:59Z

== Step 5: metrics -> logs once, counts every call
  call 1:
    [WARNING] ch.fasteque.omen: omen[deprecation] API deprecated since 2023-06-30T23:59:59Z; sunset at 2031-12-31T23:59:59Z on GET httpbin.org/response-headers (status 200)
    response: 200
  call 2:
    response: 200
  call 3:
    response: 200
    omen.matches count: 3
```

The rate-limit preset is active but logs nothing here, because httpbin sends no rate-limit headers.

Omen logs through `System.Logger`, which uses `java.util.logging` unless a bridge to SLF4J or Log4j is on the
classpath. The demo sets a one-line log format so each warning fits on one line.

## License

Apache License 2.0. See [LICENSE](LICENSE).
