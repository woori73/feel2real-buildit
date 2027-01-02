package f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.PublicSiteProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.dto.AcademyBlogPostResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.service.AcademyBlogService;
import java.io.StringReader;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;

class SitemapControllerTest {
  @Test void givenMigratedAndLegacyHomes_whenProductionSitemapBuilt_thenNoRedirectOrCrossHostEntries() throws Exception {
    // given: only the existing published + visible repository query may feed the sitemap.
    var repository = mock(AcademyRepository.class);
    var blogs = mock(AcademyBlogService.class);
    var migrated = mock(Academy.class);
    when(migrated.getSlug()).thenReturn("이전-주소"); when(migrated.getHandle()).thenReturn("new-home");
    var legacy = mock(Academy.class);
    when(legacy.getSlug()).thenReturn("학원&소개");
    when(repository.findPublicList(AcademyStatus.PUBLISHED, null, null, null, null))
        .thenReturn(List.of(migrated, legacy));
    // 공개 글은 '이전-주소' 학원에만 있다 — '학원&소개'는 글이 없어 글 목록 페이지가 빈 화면(Soft 404)이다.
    var post = mock(AcademyBlogPostResponse.class);
    when(post.academySlug()).thenReturn("이전-주소");
    when(post.publicUrl()).thenReturn("/academies/이전-주소/posts/첫-글");
    when(post.updatedAt()).thenReturn(java.time.LocalDateTime.of(2026, 11, 9, 10, 0));
    when(blogs.listPublishedForSitemap()).thenReturn(List.of(post));
    var study = new f2r.tutor_solution.private_tutor_solution_back.domain.study.StudyCatalog(tools.jackson.databind.json.JsonMapper.builder().build());
    // when
    String xml = new SitemapController(repository, new PublicSiteProperties("feel2real.co.kr"), blogs, study).sitemap();
    var factory = DocumentBuilderFactory.newInstance(); factory.setNamespaceAware(true);
    var document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    var locations = document.getElementsByTagNameNS("http://www.sitemaps.org/schemas/sitemap/0.9", "loc");
    var urls = new java.util.ArrayList<String>();
    for (int i = 0; i < locations.getLength(); i++) urls.add(locations.item(i).getTextContent());
    // then: 공개 학습관을 포함한 고정 공개 페이지 (/home 제외 — / 로 301, 학습 콘텐츠 모음 /learn 포함) + 1 non-redirecting legacy homepage
    //       + 글이 있는 학원의 글 목록 1개 + 공개 글 1개. 글이 없는 학원의 글 목록은 넣지 않는다.
    // 2026-11-23: 맞춤문제 판매 화면(/exam)은 내려 홈으로 보내므로 사이트맵에서 뺐다.
    // 2026-12-02: 학교별 시험범위(/naesintest + 학교 4곳 + 예비고1)·/testprep·/csat/2027-english 8개 추가
    // 2026-12-29: 로그인 없이 보는 SAT·AP 정보 화면(/testprep/sat) 추가, 「처음부터」(/testprep/sat/start) 추가
    assertThat(urls).contains("https://feel2real.co.kr/testprep/sat", "https://feel2real.co.kr/testprep/sat/start");
    assertThat(urls).hasSize(26 + study.canonicalDates().size()).doesNotHaveDuplicates()
        .contains("https://feel2real.co.kr/learn", "https://feel2real.co.kr/study/", "https://feel2real.co.kr/study/high/ebs", "https://feel2real.co.kr/study/middle/math", "https://feel2real.co.kr/codi/consult")
        .doesNotContain("https://feel2real.co.kr/exam", "https://feel2real.co.kr/wiki");
    assertThat(urls).contains("https://feel2real.co.kr/naesintest", "https://feel2real.co.kr/naesintest/school/apgujeong-m2",
        "https://feel2real.co.kr/naesintest/school/deokmyeong-m2", "https://feel2real.co.kr/naesintest/pre-high");
    assertThat(urls).doesNotContain("https://feel2real.co.kr/academies/학원&소개/posts");
    assertThat(urls).contains("https://feel2real.co.kr/academies/이전-주소/posts/첫-글");
    assertThat(urls).contains("https://feel2real.co.kr/study/apgujeong-m2/", "https://feel2real.co.kr/study/csat-math-derivative/", "https://feel2real.co.kr/study/ms-en-relative/2026-11-24");
    assertThat(urls).doesNotContain("https://feel2real.co.kr/home");
    // 2026-12-27: 공개 학원 목록과 글이 없는 학원 소개는 뺐다.
    assertThat(urls).contains("https://feel2real.co.kr/academies/이전-주소/posts")
        .doesNotContain("https://feel2real.co.kr/academies", "https://feel2real.co.kr/academies/학원&소개");
    assertThat(urls).doesNotContain("https://feel2real.co.kr/academies/이전-주소");
    assertThat(urls).allMatch(url -> url.startsWith("https://feel2real.co.kr/")
        && !url.contains("studio") && !url.contains("/admin") && !url.contains("/api/"));
    verify(repository).findPublicList(AcademyStatus.PUBLISHED, null, null, null, null);
    verifyNoMoreInteractions(repository);
    // Local routing has no subdomain migration; keep the path URL in that configuration.
    assertThat(new SitemapController(repository, new PublicSiteProperties(null), blogs, study).sitemap())
        .contains("<loc>https://feel2real.co.kr/academies/이전-주소</loc>");
  }

  @Test void givenLlmsFile_whenRequested_thenPlainTextWithAcademyFactsAndPages() throws Exception {
    // given
    var controller = new SitemapController(mock(AcademyRepository.class), new PublicSiteProperties("feel2real.co.kr"),
        mock(AcademyBlogService.class), null);
    // when
    String text = controller.llms();
    // then: 사이트 안내 텍스트(HTML 아님), 교습소 주소와 학교별 페이지가 들어 있다
    assertThat(text).startsWith("# F2R").doesNotContain("<html")
        .contains("언주로173길 12", "/naesintest/school/apgujeong-m2", "/naesintest/school/deokmyeong-m2");
  }
}
