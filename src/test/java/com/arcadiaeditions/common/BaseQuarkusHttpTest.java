package com.arcadiaeditions.common;

import io.quarkus.test.junit.QuarkusTest;
import java.net.URI;
import java.net.http.HttpClient;

/**
 * Real HTTP calls: requests run on server threads and commit, so a test transaction (the {@code transactional} option)
 * would roll nothing back. Tests create the data they need.
 */
@QuarkusTest
public abstract class BaseQuarkusHttpTest {

    protected final HttpClient httpClient = HttpClient.newHttpClient();

    protected URI resourceUri(URI endpoint, String path) {
        var base = endpoint.toString().replaceAll("/$", "");
        var suffix = path.startsWith("/") ? path : "/" + path;
        return URI.create(base + suffix);
    }
}
