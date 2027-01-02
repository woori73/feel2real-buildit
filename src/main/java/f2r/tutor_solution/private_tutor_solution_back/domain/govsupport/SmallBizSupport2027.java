package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * 2027년 소상공인 대출·지원사업 가운데 학원 원장이 볼 만한 것(원장 지시 2026-12-30).
 * 중기부 공고 제2026-702호(지원사업 통합)와 제2026-705호(정책자금 융자)의 원문에 적힌 내용만 옮긴다.
 * 날짜가 없는 사업은 공고에 적힌 달만 보인다. 개별 공고가 나오면 여기를 고친다.
 */
public final class SmallBizSupport2027 {
  public static final String SUPPORT_NOTICE = "https://www.mss.go.kr/site/smba/ex/bbs/View.do?cbIdx=310&bcIdx=1073760";
  public static final String LOAN_NOTICE = "https://www.mss.go.kr/site/smba/ex/bbs/View.do?cbIdx=310&bcIdx=1073821";
  private static final String LOAN = "https://ols.semas.or.kr";
  private static final String SBIZ24 = "https://www.sbiz24.kr";

  /** @param start 공고에 날짜가 있을 때만. @param when 공고에 적힌 시기. */
  public record Item(String name, String gist, String who, String gives, LocalDate start, String when, String applyName,
      String apply, String call) {
    /** 접수 시작일이 있는 것만 남은 날을 말한다. 마감은 공고에 없어 「접수 중」이라고 하지 않는다. */
    public String badge(LocalDate today) {
      if (start == null) return when;
      long days = ChronoUnit.DAYS.between(today, start);
      return days > 0 ? start.getMonthValue() + "월 " + start.getDayOfMonth() + "일 시작 · " + days + "일 남음" : "접수 시작됨";
    }
  }

  private static final String LOAN_CALL = "1533-0100";

  private static final List<Item> LOANS = List.of(
      new Item("대환대출", "연 7% 이상 대출을 연 4.5%로 바꾸기",
          "신용점수(NCB) 919점 이하 소상공인. 2025년 12월 31일 이전에 받은 7% 이상 대출이나 은행 만기 연장이 어려운 대출이 있어야 해요.",
          "최대 5천만 원, 연 4.5% 고정, 10년", LocalDate.of(2027, 1, 4), "", "소상공인정책자금", LOAN, LOAN_CALL),
      new Item("일시적 경영애로 자금", "매출이 15% 이상 줄었을 때",
          "앞 기간보다 매출이 15% 이상 줄어든 것이 확인된 소상공인. 고용·산업위기지역 등은 직접대출로 1월 11일부터 받아요.",
          "최대 7천만 원, 정책자금 기준금리, 5년(처음 2년은 이자만)", LocalDate.of(2027, 1, 4), "", "소상공인정책자금", LOAN, LOAN_CALL),
      new Item("신용취약 소상공인 자금", "신용점수가 낮을 때",
          "신용점수(NCB) 839점 이하, 사업한 지 90일 이상. 소상공인지식배움터의 「신용관리교육」을 먼저 들어야 해요.",
          "최대 3천만 원, 기준금리 + 0.6%p(2027년 한시 인하), 5년(처음 2년은 이자만)", LocalDate.of(2027, 1, 11), "", "소상공인정책자금",
          LOAN, LOAN_CALL),
      new Item("재도전 특별자금", "다시 창업했거나 채무조정을 갚는 중일 때",
          "폐업한 뒤 다시 창업한 지 7년 미만이거나, 채무조정 뒤 6회 이상 밀리지 않고 낸 소상공인. 채무조정형은 재창업교육 20시간도 필요해요.",
          "최대 7천만 원, 기준금리 + 0.6%p, 5년(처음 2년은 이자만)", LocalDate.of(2027, 1, 11), "", "소상공인정책자금", LOAN, LOAN_CALL),
      new Item("성장촉진자금", "매출이나 직원이 늘었을 때", "지난해보다 매출이나 직원이 늘어난 소상공인.",
          "한 해 운전자금 2억 원, 시설자금 10억 원까지. 기준금리 + 0.4%p, 운전자금 5년·시설자금 8년", LocalDate.of(2027, 1, 26), "", "소상공인정책자금",
          LOAN, LOAN_CALL),
      new Item("소상공인 이차보전", "은행 대출 이자를 덜어 주는 자금", "업력과 관계없이 일반 소상공인.",
          "2조 원 규모. 자세한 조건은 따로 공고해요.", null, "3월 중 안내", "소상공인정책자금", LOAN, LOAN_CALL));

  private static final List<Item> SUPPORTS = List.of(
      new Item("고용보험료 지원", "낸 보험료의 50~80% 돌려받기", "자영업자 고용보험에 가입한 소상공인.",
          "한 달 31,590원~38,025원, 최대 5년. 처음 가입하는 분은 근로복지공단에서 가입과 함께 신청해요.", null, "1월부터", "소상공인24", SBIZ24, LOAN_CALL),
      new Item("희망리턴패키지", "폐업, 취업, 다시 사업하기", "경영이 어렵거나 폐업했거나 폐업할 예정인 소상공인.",
          "점포 철거비 최대 600만 원, 재기사업화 자금 최대 2천만 원. 새출발기금 약정자 전용 100건이 따로 있어요.", null, "1~2월 공고", "소상공인24", SBIZ24,
          LOAN_CALL),
      new Item("스마트 기술 보급", "키오스크 같은 기기와 프로그램 비용", "스마트 기술을 들이려는 소상공인.",
          "기기 값의 70%, 경영 프로그램 구독료의 80%", null, "3월 공고", "스마트상점", "https://www.sbiz.or.kr/smst/index.do", "1600-6185"),
      new Item("인공지능 활용 지원", "인공지능으로 새 서비스 만들기", "소상공인 2,000명 안팎.", "활용 계획부터 사업 모델까지 단계별 지원", null, "3월 공고",
          "소상공인24", SBIZ24, "1357"),
      new Item("산재보험료 지원", "낸 보험료의 50~80% 돌려받기", "중소기업 사업주 산재보험에 가입한 소상공인.", "최대 5년. 금액은 3월 공고에서 정해요.", null,
          "3월 공고", "소상공인24", SBIZ24, LOAN_CALL),
      new Item("온라인 판로 지원", "콘텐츠 제작과 온라인 판매", "온라인에서 파는 소상공인.", "디지털 콘텐츠 제작과 온라인 판매 지원", null, "3월부터", "판판대로",
          "https://fanfandaero.kr", "1899-0309"),
      new Item("소상공인 교육", "경영, 마케팅, 인공지능 교육", "소상공인과 예비 창업자.", "온라인 강의는 연중, 현장 교육은 4월부터", null, "연중 · 4월",
          "소상공인지식배움터", "https://edu.sbiz.or.kr", "1357"),
      new Item("건강돌봄비", "건강검진 받으면 10만 원", "2027년 국가 일반건강검진을 받은 소상공인. 업종·매출 기준은 7월 공고에서 정해요.", "한 사람에 한 해 한 번 10만 원",
          null, "7월 공고", "소상공인24", SBIZ24, "1357"),
      new Item("청년창업 안심보험료", "휴업·폐업에 대비하는 보험", "창업 5년 미만 청년 소상공인. 자세한 기준은 7월 공고에서 정해요.",
          "보험료의 80%(1~2년 차), 60%(3~5년 차)", null, "7월 공고", "소상공인24", SBIZ24, "1357"));

  private SmallBizSupport2027() {}

  public static List<Item> loans() {
    return LOANS;
  }

  public static List<Item> supports() {
    return SUPPORTS;
  }

  /** 회원 앱: 빚을 정리하고 다시 시작하는 분에게 먼저 필요한 것을 맨 위에 둔다. */
  public static List<Item> firstFor(List<Item> items, String name) {
    return items.stream().sorted(Comparator.comparing(i -> !i.name().equals(name))).toList();
  }

  /** 앞으로 접수를 시작할 가장 가까운 것. 다 시작했으면 null. */
  public static Item next(LocalDate today) {
    return LOANS.stream().filter(i -> i.start() != null && i.start().isAfter(today)).min(Comparator.comparing(Item::start)).orElse(null);
  }
}
