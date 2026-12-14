package be.djebult;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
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

    @Test
    void relatedTagsAndSearchUseEverySelectedTag() throws Exception {
        Files.writeString(Path.of("target/test-files/cohort-1.txt"), "one");
        Files.writeString(Path.of("target/test-files/cohort-2.txt"), "two");
        Files.writeString(Path.of("target/test-files/cohort-3.txt"), "three");

        given().when().post("/api/files/index-all").then().statusCode(200);
        assignTags("cohort-1.txt", List.of("cohort-invoice", "cohort-home", "cohort-2026"));
        assignTags("cohort-2.txt", List.of("cohort-invoice", "cohort-energy", "cohort-electricity", "cohort-2026"));
        assignTags("cohort-3.txt", List.of("cohort-invoice", "cohort-energy", "cohort-gas", "cohort-2025"));

        given()
            .queryParam("selected", "cohort-invoice")
            .when().get("/api/tags/related")
            .then()
            .statusCode(200)
            .body("$",
                containsInAnyOrder(
                    "cohort-home", "cohort-2026", "cohort-energy",
                    "cohort-electricity", "cohort-gas", "cohort-2025"));

        given()
            .queryParam("tag", "cohort-invoice")
            .queryParam("tag", "cohort-energy")
            .when().get("/api/files")
            .then()
            .statusCode(200)
            .body("size()", is(2));

        given()
            .queryParam("selected", "cohort-invoice")
            .queryParam("selected", "cohort-energy")
            .when().get("/api/tags/related")
            .then()
            .statusCode(200)
            .body("$",
                containsInAnyOrder("cohort-electricity", "cohort-2026", "cohort-gas", "cohort-2025"));

        given()
            .queryParam("selected", "cohort-invoice")
            .queryParam("selected", "cohort-energy")
            .queryParam("q", "tricity")
            .when().get("/api/tags/related")
            .then()
            .statusCode(200)
            .body("$", containsInAnyOrder("cohort-electricity"));

        given()
            .queryParam("q", "tricity")
            .when().get("/api/tags/related")
            .then()
            .statusCode(200)
            .body("$", containsInAnyOrder("cohort-electricity"));
    }

    private void assignTags(String relativePath, List<String> tags) {
        List<Map<String, Object>> files = given()
            .when().get("/api/files")
            .then()
            .statusCode(200)
            .extract().jsonPath().getList("$");
        Number id = (Number) files.stream()
            .filter(file -> relativePath.equals(file.get("relativePath")))
            .findFirst()
            .orElseThrow()
            .get("id");

        given()
            .contentType("application/json")
            .body(Map.of("tags", tags))
            .when().put("/api/files/{id}/tags", id.longValue())
            .then()
            .statusCode(200);
    }
}
