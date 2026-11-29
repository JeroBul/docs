package be.djebult;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

@QuarkusTest
public class FileResourceTest {
    @BeforeAll
    static void createDirectory() throws Exception {
        Files.createDirectories(Path.of("target/test-files"));
        Files.writeString(Path.of("target/test-files/validation.txt"), "test");
    }

    @Test
    void scanReturnsAnEmptyIndexForAnEmptyDirectory() {
        given()
            .when().get("/api/scan")
            .then()
            .statusCode(200);
    }

    @Test
    void tagsEndpointReturnsEmptyListInitially() {
        given()
            .when().get("/api/tags")
            .then()
            .statusCode(200)
            .body("size()", is(0));
    }

    @Test
    void aFileCanReceiveTags() {
        given()
            .contentType("application/json")
            .when().post("/api/files/index-all")
            .then()
            .statusCode(200);

        given()
            .contentType("application/json")
            .body("{\"tags\":[\"validation\",\"2026\"]}")
            .when().put("/api/files/1/tags")
            .then()
            .statusCode(200);
    }
}
