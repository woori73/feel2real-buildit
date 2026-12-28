package f2r.tutor_solution.private_tutor_solution_back.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    classes = PageNotFoundRedirectIntegrationTest.TestApplication.class)
@TestPropertySource(properties = {
    "spring.profiles.active=test",
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class LectureModelResourceTest {
    private static final String BASE = "/models/supertonic-2/";
    private static final String ARCHIVE = "supertonic-2-75e6727618a0.tar.gz";
    @TempDir static Path modelFiles;
    @LocalServerPort int port;

    @DynamicPropertySource
    static void configureModelLocation(DynamicPropertyRegistry properties) {
        properties.add("buildit.lecture.model-location", () -> modelFiles.toUri().toString());
    }

    private HttpResponse<String> anonymousGet(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void givenReleaseArchive_whenRequestedAnonymously_thenGetReturnsItsContents() throws Exception {
        Files.writeString(modelFiles.resolve(ARCHIVE), "release fixture");
        var response = anonymousGet(BASE + ARCHIVE);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("release fixture");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/models/", "/models/supertonic-2/"})
    void givenPopulatedDirectory_whenRequested_thenNoListing(String directory) throws Exception {
        Files.writeString(modelFiles.resolve(ARCHIVE), "release fixture");
        var response = anonymousGet(directory);
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain(ARCHIVE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"supertonic-2-other.tar.gz", ARCHIVE + ".sha256", "other.txt"})
    void givenAnotherFileOnDisk_whenRequested_thenNotFound(String name) throws Exception {
        Files.writeString(modelFiles.resolve(name), "unpublished contents");
        var response = anonymousGet(BASE + name);
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain("unpublished contents");
    }
}
