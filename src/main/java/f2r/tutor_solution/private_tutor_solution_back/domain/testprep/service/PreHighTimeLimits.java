package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

/**
 * 예비고1 디지털 모의고사 부별 제한 시간(초).
 * 고1·수능 대비(1~4부)는 처음 값의 1.5배, 고2(5·7부)는 1.3배(초 단위 올림), 6부 고2 실전 독해는 50분.
 */
public final class PreHighTimeLimits {
  /** 1부 독해: 6문항 × 135초(13분 30초). */
  public static final int GRADE_ONE_READING_SECONDS = 135 * PreHighEnglishStore.READING_COUNT;
  /** 2부 고1 실전 독해 28문항: 67분 30초. */
  public static final int GRADE_ONE_PRACTICE_READING_SECONDS = 4050;
  /** 5부 고2 독해: 6문항 × 117초(11분 42초). */
  public static final int GRADE_TWO_READING_SECONDS = 117 * PreHighEnglishStore.READING_COUNT;
  /** 6부 고2 실전 독해 28문항: 50분. */
  public static final int GRADE_TWO_PRACTICE_READING_SECONDS = 50 * 60;
  public static final int GRADE_ONE_WORD_SECONDS = 8;
  public static final int GRADE_TWO_WORD_SECONDS = 7;
  /** 3부 어법 문항당. */
  public static final int GRAMMAR_SECONDS = 30;
  public static final int GRADE_ONE_CLOZE_SECONDS = 15;
  public static final int GRADE_TWO_CLOZE_SECONDS = 13;

  private PreHighTimeLimits() {}

  /** 독해 제한 시간. part: 1·2(고1), 5·6(고2). */
  public static int readingSeconds(int part) {
    return switch (part) {
      case 1 -> GRADE_ONE_READING_SECONDS;
      case 2 -> GRADE_ONE_PRACTICE_READING_SECONDS;
      case 5 -> GRADE_TWO_READING_SECONDS;
      case 6 -> GRADE_TWO_PRACTICE_READING_SECONDS;
      default -> throw new IllegalArgumentException("독해가 없는 부입니다: " + part);
    };
  }

  /** 독해 뒤 어휘 문항당 제한 시간. */
  public static int wordSeconds(int part) {
    return part == 5 || part == 6 ? GRADE_TWO_WORD_SECONDS : GRADE_ONE_WORD_SECONDS;
  }

  /** 4부(고1 수능 대비)·7부(고2) 어휘 문항당 제한 시간. cloze: 문장 빈칸 문항. */
  public static int vocabularySeconds(boolean gradeTwo, boolean cloze) {
    if (gradeTwo) return cloze ? GRADE_TWO_CLOZE_SECONDS : GRADE_TWO_WORD_SECONDS;
    return cloze ? GRADE_ONE_CLOZE_SECONDS : GRADE_ONE_WORD_SECONDS;
  }

  /** 화면 안내용 「67분 30초」·「50분」·「8초」. */
  public static String label(int seconds) {
    int minutes = seconds / 60;
    int rest = seconds % 60;
    if (minutes == 0) return rest + "초";
    return rest == 0 ? minutes + "분" : minutes + "분 " + rest + "초";
  }

  /** 시계 첫 표시용 「67:30」. */
  public static String clock(int seconds) {
    return String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
  }
}
