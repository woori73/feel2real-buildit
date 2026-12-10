package f2r.tutor_solution.private_tutor_solution_back.domain.user.google;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;

import f2r.tutor_solution.private_tutor_solution_back.config.security.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import jakarta.servlet.http.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.util.WebUtils;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
@Profile("google-accounts")
public class GoogleJoinController {
    static final String FLOW = "google.join.flow";
    record Flow(String kind, String nonce, Long userId, Instant expires) implements java.io.Serializable {}
    static final String INVITE = "google.enrolled.invite";
    private final EnrolledSignupApproval approvals;
    private final GoogleEnrollment enrollment;
    private final JwtTokenProvider tokens;
    private final CookieUtil cookies;
    private final AdminSessionValidator admins;
    public GoogleJoinController(GoogleEnrollment enrollment, JwtTokenProvider tokens, CookieUtil cookies, AdminSessionValidator admins, EnrolledSignupApproval approvals) {
        this.approvals=approvals;
        this.enrollment=enrollment; this.tokens=tokens; this.cookies=cookies; this.admins=admins;
    }

    private Flow begin(String kind, JwtTokenProvider.AuthenticatedPrincipal principal, HttpServletRequest req) {
        var session = req.getSession();
        session.removeAttribute("google.identity");
        session.removeAttribute(INVITE);
        var flow = new Flow(kind, UUID.randomUUID().toString(), principal == null ? null : principal.userId(),
                Instant.now().plusSeconds(600));
        session.setAttribute(FLOW, flow);
        return flow;
    }

    @GetMapping("/auth/google")
    public String entry(HttpServletRequest req, Model model) {
        model.addAttribute("failed", req.getParameter("failed") != null);
        model.addAttribute("unlinked", req.getParameter("unlinked") != null);
        model.addAttribute("existing", req.getParameter("existing") != null);
        return "auth/google-entry";
    }

    @GetMapping("/auth/google/options")
    public String options(@AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal,
                          HttpServletRequest req, Model model) {
        model.addAttribute("nonce", begin("entry", principal, req).nonce());
        return "auth/google-options";
    }

    @GetMapping("/auth/google/login")
    public String login(@AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal, HttpServletRequest req) {
        begin("login", principal, req);
        return "redirect:/oauth2/authorization/google-student";
    }

    @PostMapping("/auth/google/quick")
    public String quick(@RequestParam(defaultValue="false") boolean confirm14,
                        @AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal, HttpServletRequest req) {
        // The submit button expresses consent. Opening a link cannot start an automatic signup.
        if (!"same-origin".equals(req.getHeader("Sec-Fetch-Site"))
                && (req.getHeader("Origin") == null || !WebUtils.isSameOrigin(new ServletServerHttpRequest(req)))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!confirm14) return "auth/google-guardian";
        begin(principal == null ? "quick" : "login", principal, req);
        return "redirect:/oauth2/authorization/google-student";
    }

    static Flow flow(HttpServletRequest req) {
        var session=req.getSession(false);
        if(session==null || !(session.getAttribute(FLOW) instanceof Flow f) || Instant.now().isAfter(f.expires()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"가입 화면을 다시 열어 주세요.");
        return f;
    }

    @PostMapping("/auth/google/choose")
    public String choose(@RequestParam String nonce,@RequestParam String kind,@RequestParam(defaultValue="false") boolean age14,
                         @RequestParam(defaultValue="false") boolean agree,HttpServletRequest req) {
        Flow f=flow(req);
        if(!f.nonce().equals(nonce)||!"entry".equals(f.kind())||!Set.of("student","teacher","general","login").contains(kind))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if(!age14 && !kind.equals("login")) return "auth/google-guardian";
        if(!agree) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"수집 안내를 확인해 주세요.");
        req.getSession().setAttribute(FLOW,new Flow(kind,UUID.randomUUID().toString(),f.userId(),f.expires()));
        return "redirect:/oauth2/authorization/"+(kind.equals("student")||kind.equals("login")?"google-student":"google");
    }

    @GetMapping("/auth/google/enrolled")
    public String enrolledEntry(@AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal, HttpServletRequest req, Model model) {
        model.addAttribute("nonce", begin("entry", principal, req).nonce());
        return "auth/google-enrolled";
    }

    @PostMapping("/auth/google/enrolled")
    public String enrolledStart(@RequestParam String nonce,@RequestParam String code,
            @RequestParam(defaultValue="false") boolean agree,HttpServletRequest req) {
        Flow f=flow(req);
        if (!agree || !"entry".equals(f.kind()) || !f.nonce().equals(nonce) || f.userId()!=null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        approvals.checkCode(code);
        req.getSession().setAttribute(INVITE,code);
        req.getSession().setAttribute(FLOW,new Flow("student",UUID.randomUUID().toString(),null,f.expires()));
        return "redirect:/oauth2/authorization/google-student";
    }

    @GetMapping("/auth/google/complete")
    public String fields(HttpServletRequest req, Model model) {
        Flow f=flow(req);
        if(req.getSession().getAttribute("google.identity")==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        model.addAttribute("kind",f.kind()); model.addAttribute("nonce",f.nonce());
        return "auth/google-fields";
    }

    @PostMapping("/auth/google/complete")
    public String complete(@RequestParam Map<String,String> p, @AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal,
                           HttpServletRequest req, HttpServletResponse res) {
        Flow f=flow(req);
        if(!f.nonce().equals(p.get("nonce")) || !Objects.equals(principal==null?null:principal.userId(),f.userId())
            || !(req.getSession().getAttribute("google.identity") instanceof GoogleEnrollment.Identity id))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        // 원장 가입은 의뢰 자료 저장·이용(이용약관 제8조의2, 2026-12-02) 동의가 필수다.
        requireMaterialConsent(f.kind(), p);
        var form=new GoogleEnrollment.Form(f.kind(),p.get("school"),p.get("grade"),p.get("academy"),p.get("subject"),p.get("area"),p.get("contact"),p.get("business"));
        Object invite=req.getSession().getAttribute(INVITE);
        User user=invite instanceof String code ? approvals.enroll(code,id,form,enrollment) : enrollment.finish(id,form,f.userId());
        issue(user,res);
        req.getSession().invalidate();
        // 원장 가입은 바로 코디(클로드 커넥터) 연결 안내로 보낸다.
        if ("teacher".equals(f.kind()) && user.getRole()==Role.TUTOR) return "redirect:/mcp/connections";
        // 「코디 시작하기」 일반 가입은 바로 개인 코디로 간다(2026-12-10). 재원생 승인 코드 가입은 그대로 홈.
        return isCodiStart(f.kind(), invite) ? "redirect:/codi" : "redirect:/";
    }

    /** 승인 코드 없는 일반 가입(간편 가입·일반)이면 true. */
    static boolean isCodiStart(String kind, Object invite) {
        return invite == null && ("quick".equals(kind) || "general".equals(kind));
    }

    /** 원장 가입은 이용약관 제8조의2(의뢰 자료·제작물 저장·이용) 동의가 필수(2026-12-02). */
    static void requireMaterialConsent(String kind, Map<String,String> params) {
        if("teacher".equals(kind) && !"true".equals(params.get("materialConsent")))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "의뢰 자료 저장·이용 동의가 필요합니다.");
    }

    void issue(User user,HttpServletResponse res) {
        String role=user.getRole().name();
        cookies.writeAccessToken(res,tokens.issue(user.getUserId(),user.getLoginId(),role,
            role.equals("ADMIN")?admins.stampFor(user.getUserId()):null,user.isPasswordChangeRequired()));
    }
}
