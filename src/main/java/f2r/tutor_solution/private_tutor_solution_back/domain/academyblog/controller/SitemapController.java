package f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.PublicSiteProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.dto.AcademyBlogPostResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.service.AcademyBlogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequiredArgsConstructor
public class SitemapController {
  private final AcademyRepository academyRepository;
  private final PublicSiteProperties publicSite;
  private final AcademyBlogService academyBlogService;

  private final f2r.tutor_solution.private_tutor_solution_back.domain.study.StudyCatalog studyCatalog;

  @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
  public String sitemap() {
    StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
    xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
    append(xml, "/", null);
    append(xml, "/faq", null);
    append(xml, "/newstart", null);
    append(xml, "/codi/consult", null);
    append(xml, "/admissions/articles", null);
    append(xml, "/learn", null);
    // 2026-12-02 SEO 점검: 검색 2위인 학교별 시험범위 페이지가 사이트맵에 없던 문제
    append(xml, "/naesintest", null);
    for (var school : f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller.NaesinTestPageController.SCHOOLS) {
      append(xml, "/naesintest/school/" + school.slug(), null);
    }
    append(xml, "/naesintest/pre-high", null);
    append(xml, "/testprep", null);
    append(xml, "/testprep/sat", null);
    append(xml, "/testprep/sat/start", null);
    append(xml, "/csat/2027-english", null);
    append(xml, "/study/", null);
    append(xml, "/study/archive/", null);
    for (var room : f2r.tutor_solution.private_tutor_solution_back.domain.study.StudyRoomController.ROOMS) append(xml, room.path(), null);
    studyCatalog.canonicalDates().forEach((path, date) -> append(xml, path, date.atStartOfDay()));
    append(xml, "/privacy", null);
    append(xml, "/academy-posts", null);
    List<AcademyBlogPostResponse> posts = academyBlogService.listPublishedForSitemap();
    // 공개 글이 하나도 없는 학원의 글 목록은 "글을 불러오는 중..."만 있는 빈 화면이라 Google이 Soft 404로 본다 — 글이 있는 학원만 넣는다.
    Set<String> slugsWithPosts = new HashSet<>();
    for (AcademyBlogPostResponse post : posts) slugsWithPosts.add(post.academySlug());
    for (Academy academy : academyRepository.findPublicList(AcademyStatus.PUBLISHED, null, null, null, null)) {
      // 글이 없는 학원 소개(시험으로 만든 학원 포함)는 검색에 알리지 않는다.
      if (!slugsWithPosts.contains(academy.getSlug())) continue;
      // Match AcademyPathRedirectInterceptor: migrated home URLs are 301 aliases.
      // Subdomain URLs need their own verified property/sitemap; keep this sitemap on the apex.
      if (!publicSite.hasBaseDomain() || academy.getHandle() == null || academy.getHandle().isBlank()) {
        append(xml, "/academies/" + academy.getSlug(), null);
      }
      append(xml, "/academies/" + academy.getSlug() + "/posts", null);
    }
    for (AcademyBlogPostResponse post : posts) {
      append(xml, post.publicUrl(), post.updatedAt());
    }
    xml.append("</urlset>\n");
    return xml.toString();
  }

  /** AI용 사이트 안내(llms.txt). 정적 파일 대신 UTF-8 text/plain으로 고정해 보낸다. */
  @GetMapping(value = "/llms.txt", produces = "text/plain;charset=UTF-8")
  public String llms() throws java.io.IOException {
    try (var in = new org.springframework.core.io.ClassPathResource("seo/llms.txt").getInputStream()) {
      return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }
  }

  private void append(StringBuilder xml, String path, LocalDateTime updatedAt) {
    xml.append("  <url><loc>https://feel2real.co.kr").append(escape(path)).append("</loc>");
    if (updatedAt != null) {
      xml.append("<lastmod>").append(updatedAt.toLocalDate().format(DateTimeFormatter.ISO_DATE)).append("</lastmod>");
    }
    xml.append("</url>\n");
  }

  private String escape(String value) {
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
