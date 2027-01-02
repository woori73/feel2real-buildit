package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import nz.net.ultraq.thymeleaf.layoutdialect.LayoutDialect;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.view.InternalResourceViewResolver;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class StudyRoomControllerTest {
  @Test
  @DisplayName("given 별빛포구에서 들어가는 쪽 넷 when 주소를 열면 then 쪽마다 제 칸의 정보를 담은 같은 화면이 나온다")
  void opensEachRoom() throws Exception {
    // given
    var mvc = MockMvcBuilders.standaloneSetup(new StudyRoomController())
        .setViewResolvers(new InternalResourceViewResolver("/", ".html")).build();
    assertThat(StudyRoomController.ROOMS).extracting(StudyRoomController.Room::path).containsExactly(
        "/study/high/ebs", "/study/middle/math", "/study/middle/toefl", "/study/high/sat-ap");
    for (var room : StudyRoomController.ROOMS) {
      // when & then
      mvc.perform(get(room.path())).andExpect(status().isOk())
          .andExpect(view().name("public/study/room")).andExpect(model().attribute("room", room));
    }
  }

  @Test
  @DisplayName("given 쪽 넷 when 화면을 그리면 then 쪽마다 제 칸 하나만 나오고, 제목과 대표 주소가 그 쪽 것이며, 별빛포구로 돌아가는 단추가 있다")
  void drawsOnlyItsOwnSection() {
    for (var room : StudyRoomController.ROOMS) {
      // given
      var model = new ExtendedModelMap();
      model.addAttribute("room", room);
      // when
      var page = render("public/study/room", model);
      // then
      assertThat(page.select("main > section").eachAttr("id")).as(room.path()).containsExactly(room.id());
      assertThat(page.title()).isEqualTo(room.title() + " | F2R");
      assertThat(page.select("link[rel=canonical]").attr("href")).isEqualTo("https://feel2real.co.kr" + room.path());
      assertThat(page.select("meta[name=description]").attr("content")).isEqualTo(room.about());
      assertThat(page.select("a.fb-back").attr("href")).isEqualTo("/#harbor");
      assertThat(page.select("main a[href=/codi/consult]").text()).contains("코디로 상담하기");
    }
  }

  private static Document render(String view, ExtendedModelMap model) {
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    engine.addDialect(new LayoutDialect());
    return Jsoup.parse(engine.process(view, new Context(null, model)));
  }
}
