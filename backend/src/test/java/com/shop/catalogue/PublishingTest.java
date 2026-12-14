package com.shop.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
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
class PublishingTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired ImageProperties imageProperties;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser admin;
  Map<String, Object> product;
  String path;

  @BeforeEach
  void createAGiftBox() throws Exception {
    admin = new Browser(mockMvc);
    admin.login("admin");
    product = json(send(admin, HttpMethod.POST, "/api/v1/admin/products", Map.of("name", "Gift box", "description", "Good",
        "keywords", "", "mrpPaise", 99_900, "discountPercent", 0, "sizes", List.of(Map.of("value", "Small")),
        "colours", List.of(), "variants", List.of(Map.of("size", "Small", "active", true)))));
    path = "/api/v1/admin/products/" + product.get("id");
  }

  @AfterEach
  void cleanUp() throws Exception {
    jdbcClient.sql("delete from catalogue.product_image").update();
    jdbcClient.sql("delete from catalogue.product_variant").update();
    jdbcClient.sql("delete from catalogue.product_option").update();
    jdbcClient.sql("delete from catalogue.product").update();
    FileSystemUtils.deleteRecursively(imageProperties.folder());
  }

  private MvcResult send(Browser browser, HttpMethod method, String url, Object body) throws Exception {
    var request = MockMvcRequestBuilders.request(method, url).contentType("application/json");
    if (body != null) {
      request.content(jsonMapper.writeValueAsString(body));
    }
    return browser.perform(browser.withCsrf(request));
  }

  private MvcResult publish(int version) throws Exception {
    return send(admin, HttpMethod.POST, path + "/publish", Map.of("version", version));
  }

  private MvcResult archive(int version) throws Exception {
    return send(admin, HttpMethod.POST, path + "/archive", Map.of("version", version));
  }

  private String addPhoto() throws Exception {
    MvcResult added = admin.perform(admin.withCsrf(MockMvcRequestBuilders.multipart(path + "/images")
        .file(new MockMultipartFile("file", "photo.jpg", "image/jpeg", TestPhotos.jpeg(400, 500)))));
    List<String> ids = at(added, "$[*].id");
    return ids.getLast();
  }

  private Map<String, Object> withVariantActive(Map<String, Object> form, boolean active) {
    Map<String, Object> changed = new HashMap<>(form);
    List<Object> variants = new ArrayList<>();
    for (Object v : (List<?>) form.get("variants")) {
      Map<String, Object> variant = new HashMap<>((Map<String, Object>) v);
      variant.put("active", active);
      variants.add(variant);
    }
    changed.put("variants", variants);
    return changed;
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
    assertThat(PublishingTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  private String status() {
    return jdbcClient.sql("select status::text from catalogue.product where name like 'Gift box%'")
        .query(String.class).single();
  }

  @Test
  void needsAPhotoAndAVariantOnSale() throws Exception {
    MvcResult noPhoto = publish(0);
    assertError(noPhoto, 409, "PRODUCT_NOT_READY");
    assertThat(PublishingTest.<List<String>>at(noPhoto, "$.details.missing")).containsExactly("IMAGE");

    send(admin, HttpMethod.PUT, path, withVariantActive(product, false));
    assertThat(PublishingTest.<List<String>>at(publish(1), "$.details.missing")).containsExactly("VARIANT", "IMAGE");
    addPhoto();
    assertThat(PublishingTest.<List<String>>at(publish(1), "$.details.missing")).containsExactly("VARIANT");
    assertThat(status()).isEqualTo("DRAFT");
  }

  @Test
  void draftPublishedArchivedPublished() throws Exception {
    addPhoto();
    assertError(archive(0), 409, "STATUS_CHANGED"); // a draft cannot be archived

    MvcResult published = publish(0);
    assertThat(published.getResponse().getStatus()).isEqualTo(200);
    assertThat(PublishingTest.<String>at(published, "$.status")).isEqualTo("PUBLISHED");
    assertThat(PublishingTest.<Integer>at(published, "$.version")).isEqualTo(1);
    Object firstPublished = jdbcClient.sql("select first_published_at from catalogue.product").query().singleValue();
    assertThat(firstPublished).isNotNull();

    assertError(publish(0), 409, "VERSION_CONFLICT");
    assertError(publish(1), 409, "STATUS_CHANGED");
    assertThat(PublishingTest.<String>at(archive(1), "$.status")).isEqualTo("ARCHIVED");
    assertThat(PublishingTest.<String>at(publish(2), "$.status")).isEqualTo("PUBLISHED");
    assertThat(jdbcClient.sql("select first_published_at from catalogue.product").query().singleValue())
        .isEqualTo(firstPublished);
  }

  @Test
  void aPublishedProductStaysReadyAfterEveryEdit() throws Exception {
    String first = addPhoto();
    Map<String, Object> published = json(publish(0));

    MvcResult noVariant = send(admin, HttpMethod.PUT, path, withVariantActive(published, false));
    assertError(noVariant, 409, "PRODUCT_NOT_READY");
    assertThat(PublishingTest.<List<String>>at(noVariant, "$.details.missing")).containsExactly("VARIANT");

    assertError(send(admin, HttpMethod.DELETE, path + "/images/" + first, null), 409, "LAST_IMAGE");
    String second = addPhoto();
    assertThat(send(admin, HttpMethod.DELETE, path + "/images/" + first, null).getResponse().getStatus()).isEqualTo(200);

    // Archived products may lose their last photo, but then cannot be published again.
    archive(1);
    assertThat(send(admin, HttpMethod.DELETE, path + "/images/" + second, null).getResponse().getStatus()).isEqualTo(200);
    assertError(publish(2), 409, "PRODUCT_NOT_READY");
  }

  @Test
  void thePageAddressIsFixedAfterFirstPublishing() throws Exception {
    product.put("name", "Gift box large");
    Map<String, Object> renamed = json(send(admin, HttpMethod.PUT, path, product));
    assertThat(renamed.get("slug")).isEqualTo("gift-box-large");
    addPhoto();
    Map<String, Object> published = json(publish(1));
    published.put("name", "Gift box for Diwali");
    Map<String, Object> again = json(send(admin, HttpMethod.PUT, path, published));
    assertThat(again.get("name")).isEqualTo("Gift box for Diwali");
    assertThat(again.get("slug")).isEqualTo("gift-box-large");
  }

  @Test
  void publishingAndDeletingTheLastPhotoTogetherNeverLeavesAPublishedProductWithoutPhoto() throws Exception {
    Browser other = new Browser(mockMvc);
    other.login("admin");
    other.get("/api/v1/me");
    int version = 0;
    try (var pool = Executors.newFixedThreadPool(2)) {
      for (int i = 0; i < 15; i++) {
        String photo = addPhoto();
        int current = version;
        List<Callable<MvcResult>> both = List.of(() -> publish(current),
            () -> send(other, HttpMethod.DELETE, path + "/images/" + photo, null));
        var results = pool.invokeAll(both);
        int published = results.get(0).get().getResponse().getStatus();
        int deleted = results.get(1).get().getResponse().getStatus();
        assertThat(List.of(published, deleted)).containsExactlyInAnyOrder(200, 409);
        if (published == 200) {
          archive(version + 1);
          version += 2;
          send(admin, HttpMethod.DELETE, path + "/images/" + photo, null);
        }
      }
    }
  }
}
