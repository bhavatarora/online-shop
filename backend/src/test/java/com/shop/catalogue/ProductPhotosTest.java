package com.shop.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.json.JsonMapper;

@ShopTest
@AutoConfigureMockMvc
class ProductPhotosTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired ImageProperties imageProperties;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser admin;
  Map<String, Object> shirt;
  String path;

  @BeforeEach
  void createAShirt() throws Exception {
    admin = new Browser(mockMvc);
    admin.login("admin");
    shirt = create("Cotton shirt");
    path = "/api/v1/admin/products/" + shirt.get("id");
  }

  @AfterEach
  void cleanUp() throws Exception {
    jdbcClient.sql("delete from catalogue.product_image").update();
    jdbcClient.sql("delete from catalogue.product_variant").update();
    jdbcClient.sql("delete from catalogue.product_option").update();
    jdbcClient.sql("delete from catalogue.product").update();
    FileSystemUtils.deleteRecursively(imageProperties.folder());
  }

  private Map<String, Object> create(String name) throws Exception {
    return json(send(HttpMethod.POST, "/api/v1/admin/products", Map.of("name", name, "description", "Good",
        "keywords", "", "mrpPaise", 99_900, "discountPercent", 15, "sizes", List.of(),
        "colours", List.of(Map.of("value", "White"), Map.of("value", "Navy")),
        "variants", List.of(Map.of("colour", "White", "active", true), Map.of("colour", "Navy", "active", true)))));
  }

  private MvcResult send(HttpMethod method, String url, Object body) throws Exception {
    var request = MockMvcRequestBuilders.request(method, url).contentType("application/json");
    if (body != null) {
      request.content(jsonMapper.writeValueAsString(body));
    }
    return admin.perform(method == HttpMethod.GET ? request : admin.withCsrf(request));
  }

  private MvcResult upload(byte[] content, String colourId) throws Exception {
    var request = MockMvcRequestBuilders.multipart(path + "/images")
        .file(new MockMultipartFile("file", "photo.jpg", "image/jpeg", content));
    if (colourId != null) {
      request.param("colourId", colourId);
    }
    return admin.perform(admin.withCsrf(request));
  }

  private String uploadOne() throws Exception {
    List<String> ids = at(upload(TestPhotos.jpeg(900, 1200), null), "$[*].id");
    return ids.getLast();
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> json(MvcResult r) throws Exception {
    return jsonMapper.readValue(r.getResponse().getContentAsString(), Map.class);
  }

  private static <T> T at(MvcResult r, String jsonPath) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(), jsonPath);
  }

  private static void assertError(MvcResult r, int status, String code) throws Exception {
    assertThat(r.getResponse().getStatus()).isEqualTo(status);
    assertThat(ProductPhotosTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  private String colourId(int i) {
    return ((Map<?, ?>) ((List<?>) shirt.get("colours")).get(i)).get("id").toString();
  }

  private Path folder(String imageId) {
    return imageProperties.folder().resolve("products/" + shirt.get("id") + "/" + imageId);
  }

  @Test
  void aPhotoIsStoredAndShownToEveryone() throws Exception {
    MvcResult added = upload(TestPhotos.jpeg(2000, 2500), colourId(1));
    assertThat(added.getResponse().getStatus()).isEqualTo(200);
    String id = at(added, "$[0].id");
    String baseUrl = at(added, "$[0].baseUrl");
    assertThat(baseUrl).isEqualTo("/api/v1/media/products/" + shirt.get("id") + "/" + id);
    assertThat(ProductPhotosTest.<String>at(added, "$[0].alt")).isEqualTo("Cotton shirt");
    assertThat(ProductPhotosTest.<Integer>at(added, "$[0].width")).isEqualTo(1600);
    assertThat(ProductPhotosTest.<Integer>at(added, "$[0].height")).isEqualTo(2000);
    assertThat(ProductPhotosTest.<String>at(added, "$[0].colourId")).isEqualTo(colourId(1));

    for (String width : List.of("400", "800", "1600")) {
      var response = new Browser(mockMvc).get(baseUrl + "/" + width + ".jpg").getResponse();
      assertThat(response.getStatus()).isEqualTo(200);
      assertThat(response.getContentType()).isEqualTo("image/jpeg");
      assertThat(response.getHeader("Cache-Control")).contains("max-age=31536000").contains("public");
      assertThat(response.getContentAsByteArray()).startsWith(0xFF, 0xD8, 0xFF);
    }
    assertThat(new Browser(mockMvc).get(baseUrl + "/500.jpg").getResponse().getStatus()).isEqualTo(404);

    // The form and the product list show it too.
    assertThat(ProductPhotosTest.<String>at(admin.get(path), "$.images[0].id")).isEqualTo(id);
    assertThat(ProductPhotosTest.<String>at(admin.get("/api/v1/admin/products"), "$.items[0].image.baseUrl"))
        .isEqualTo(baseUrl);
  }

  @Test
  void badPhotosAreRefusedAndLeaveNothingBehind() throws Exception {
    assertError(upload("not a photo".getBytes(), null), 422, "IMAGE_NOT_ACCEPTED");
    assertError(upload(TestPhotos.jpeg(900, 900), UUID.randomUUID().toString()), 422, "VALIDATION_FAILED");
    assertError(admin.perform(admin.withCsrf(MockMvcRequestBuilders.multipart(path + "/images"))), 400, "BAD_REQUEST");
    assertThat(ProductPhotosTest.<List<?>>at(admin.get(path), "$.images")).isEmpty();
    assertThat(Files.exists(imageProperties.folder().resolve("products"))).isFalse();

    path = "/api/v1/admin/products/" + UUID.randomUUID();
    assertError(upload(TestPhotos.jpeg(900, 900), null), 404, "NOT_FOUND");
  }

  @Test
  void aProductHasAtMost20Photos() throws Exception {
    byte[] small = TestPhotos.jpeg(40, 50);
    for (int i = 0; i < 20; i++) {
      assertThat(upload(small, null).getResponse().getStatus()).isEqualTo(200);
    }
    assertError(upload(small, null), 422, "VALIDATION_FAILED");
    try (var folders = Files.list(imageProperties.folder().resolve("products/" + shirt.get("id")))) {
      assertThat(folders.count()).isEqualTo(20);
    }
  }

  @Test
  void changesOrderColourAndDescription() throws Exception {
    String first = uploadOne();
    String second = uploadOne();
    MvcResult arranged = send(HttpMethod.PUT, path + "/images", List.of(
        Map.of("id", second, "colourId", colourId(0), "alt", " White shirt, front "),
        Map.of("id", first, "alt", "Label")));
    assertThat(arranged.getResponse().getStatus()).isEqualTo(200);
    assertThat(ProductPhotosTest.<List<String>>at(arranged, "$[*].id")).containsExactly(second, first);
    assertThat(ProductPhotosTest.<List<String>>at(arranged, "$[*].alt")).containsExactly("White shirt, front", "Label");
    assertThat(ProductPhotosTest.<String>at(arranged, "$[0].colourId")).isEqualTo(colourId(0));

    assertError(send(HttpMethod.PUT, path + "/images", List.of(Map.of("id", first, "alt", "x"))), 409, "VERSION_CONFLICT");
    MvcResult bad = send(HttpMethod.PUT, path + "/images", List.of(
        Map.of("id", first, "alt", " "), Map.of("id", second, "alt", "x", "colourId", UUID.randomUUID().toString())));
    assertError(bad, 422, "VALIDATION_FAILED");
    assertThat(ProductPhotosTest.<List<String>>at(bad, "$.fieldErrors[*].field")).containsExactly("[0].alt", "[1].colourId");
    assertThat(ProductPhotosTest.<List<String>>at(admin.get(path), "$.images[*].id")).containsExactly(second, first);
  }

  @Test
  void aNewPhotoGoesLastAlsoAfterADeletion() throws Exception {
    List<String> ids = new ArrayList<>(List.of(uploadOne(), uploadOne(), uploadOne()));
    MvcResult deleted = send(HttpMethod.DELETE, path + "/images/" + ids.removeFirst(), null);
    assertThat(deleted.getResponse().getStatus()).isEqualTo(200);
    assertThat(ProductPhotosTest.<List<String>>at(deleted, "$[*].id")).isEqualTo(ids);
    ids.add(uploadOne());
    assertThat(ProductPhotosTest.<List<String>>at(admin.get(path), "$.images[*].id")).isEqualTo(ids);
  }

  @Test
  void deletingAPhotoDeletesItsFiles() throws Exception {
    String id = uploadOne();
    assertThat(folder(id)).isDirectoryContaining("glob:**/1600.jpg");
    Map<String, Object> other = create("Other shirt");
    assertError(send(HttpMethod.DELETE, "/api/v1/admin/products/" + other.get("id") + "/images/" + id, null), 404, "NOT_FOUND");
    assertThat(folder(id)).exists();
    assertThat(send(HttpMethod.DELETE, path + "/images/" + id, null).getResponse().getStatus()).isEqualTo(200);
    assertThat(folder(id)).doesNotExist();
  }

  @Test
  void theOpenFormCanStillBeSavedAfterAddingPhotos() throws Exception {
    uploadOne();
    MvcResult saved = send(HttpMethod.PUT, path, shirt);
    assertThat(saved.getResponse().getStatus()).isEqualTo(200);
    assertThat(ProductPhotosTest.<List<?>>at(saved, "$.images")).hasSize(1);
  }

  @Test
  void aColourUsedByAPhotoCannotBeRemoved() throws Exception {
    Map<String, Object> form = new HashMap<>(shirt);
    List<Object> colours = new ArrayList<>((List<?>) shirt.get("colours"));
    colours.add(Map.of("value", "Green"));
    form.put("colours", colours);
    Map<String, Object> saved = json(send(HttpMethod.PUT, path, form));
    List<Map<String, Object>> savedColours = new ArrayList<>((List<Map<String, Object>>) saved.get("colours"));
    upload(TestPhotos.jpeg(400, 500), savedColours.get(2).get("id").toString());

    savedColours.removeLast();
    saved.put("colours", Collections.unmodifiableList(savedColours));
    MvcResult refused = send(HttpMethod.PUT, path, saved);
    assertError(refused, 422, "VALIDATION_FAILED");
    assertThat(ProductPhotosTest.<String>at(refused, "$.fieldErrors[0].message")).contains("used by a photo");
  }
}
