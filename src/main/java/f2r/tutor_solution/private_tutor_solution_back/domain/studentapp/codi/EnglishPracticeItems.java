package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Item;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Slip;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Task;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentPracticeService.Group;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import org.springframework.stereotype.Component;

/**
 * 「코디와 연습」의 영어 문항. 예비고1 어법·어휘 문항을 그대로 읽어 한 문제씩 푸는 모양으로 바꾼다(새로 쓰는 문항은 없다).
 * 문항 번호는 원래 자료의 차례에서 만들므로 자료의 차례를 바꾸면 학생 기록과 어긋난다.
 */
@Component
class EnglishPracticeItems {
  static final String SUBJECT = "영어";
  private static final int PER_TOPIC = 5;
  private static final int CHAPTERS = 10;

  final List<Group> groups = new ArrayList<>();
  final List<Item> items = new ArrayList<>();

  EnglishPracticeItems(PreHighGrammarBank grammar, PreHighVocabularyBank vocabulary) {
    for (int chapter = 1; chapter <= CHAPTERS; chapter++) grammar(grammar, chapter);
    vocabulary(vocabulary, 4, PreHighVocabularyBank.ROUND_COUNT, "고1", 2);
    vocabulary(vocabulary, 7, PreHighVocabularyBank.GRADE_TWO_ROUND_COUNT, "고2", 3);
  }

  /** 단원 문항(한 문장)은 화면에 기본, 여러 단원을 섞은 파이널 문항은 심화로 보인다. */
  private void grammar(PreHighGrammarBank bank, int chapter) {
    String id = String.format(Locale.ROOT, "en-g%02d", chapter);
    var basic = new LinkedHashMap<String, List<PreHighGrammarBank.Question>>();
    for (int part = 1; part <= 2; part++) bank.get(chapter + "-" + part).questions().forEach(q -> basic.computeIfAbsent(q.topic(), k -> new ArrayList<>()).add(q));
    var hard = new LinkedHashMap<String, List<PreHighGrammarBank.Question>>();
    for (int round : bank.finalRounds()) {
      var questions = bank.get("final-" + round).questions();
      for (int i = chapter - 1; i < questions.size(); i += CHAPTERS) hard.computeIfAbsent(questions.get(i).topic(), k -> new ArrayList<>()).add(questions.get(i));
    }
    grammarTopics(id, basic, 2, true);
    grammarTopics(id, hard, 3, false);
    groups.add(new Group(id, SUBJECT, "영어 어법", bank.list().get(chapter - 1).title(), "",
        basic.entrySet().stream().map(e -> "[[" + e.getKey() + "]] " + e.getValue().getFirst().principle()).toList(), "같은 규칙의 다른 문제", "규칙", null));
  }

  private void grammarTopics(String group, Map<String, List<PreHighGrammarBank.Question>> topics, int level, boolean reasons) {
    var names = List.copyOf(topics.keySet());
    for (int t = 0; t < names.size(); t++) {
      var questions = topics.get(names.get(t));
      String topic = group + "-" + level + (t + 1);
      // 같은 단원의 이웃한 규칙 둘과 섞어 묻는다.
      var concepts = new ArrayList<>(List.of(names.get(t), names.get((t + 1) % names.size()), names.get((t + 2) % names.size())));
      java.util.Collections.rotate(concepts, t);
      var hints = new HashMap<String, String>();
      concepts.forEach(c -> hints.put(c, "그건 이럴 때 써. " + topics.get(c).getFirst().principle()));
      for (int i = 0; i + 1 < Math.min(questions.size(), PER_TOPIC); i += 2) {
        var q = questions.get(i);
        items.add(new Item(topic + "-" + (i / 2 + 1), topic, level, q.strategy(), concepts, q.topic(), null, q.principle(),
            task(q, reasons), task(questions.get(i + 1), reasons), group, hints));
      }
    }
  }

  /** 파이널의 오답 설명은 정답을 그대로 적고 있어 보여 주지 않는다. */
  private static Task task(PreHighGrammarBank.Question q, boolean reasons) {
    String right = q.choices().get(q.answer() - 1);
    var slips = new ArrayList<Slip>();
    for (int i = 1; reasons && i <= q.choices().size(); i++) {
      String why = q.reasons().get(i - 1);
      if (i != q.answer() && !why.toLowerCase(Locale.ROOT).contains(right.toLowerCase(Locale.ROOT))) slips.add(new Slip(i, why));
    }
    return new Task(q.instruction() + "\n" + q.text(), q.completed() + "\n" + q.translation() + "\n" + (reasons ? q.evidence() : q.principle()),
        q.answer(), slips, q.choices());
  }

  /** 낱말마다 문장에서 고르고, 막히면 같은 낱말의 뜻을 고른다. */
  private void vocabulary(PreHighVocabularyBank bank, int part, int rounds, String grade, int level) {
    var meanings = new HashMap<String, String>();
    for (int r = 1; r <= rounds; r++) bank.get(part, r).forEach(q -> meanings.putIfAbsent(key(q.term()), q.meaning()));
    for (int r = 1; r <= rounds; r++) {
      String group = String.format(Locale.ROOT, "en-v%d-%02d", part, r);
      var round = bank.get(part, r);
      for (int i = PreHighVocabularyBank.MEANING_COUNT; i < round.size(); i++) {
        var q = round.get(i);
        String id = String.format(Locale.ROOT, "%s-%02d", group, i + 1);
        var slips = new ArrayList<Slip>();
        for (int c = 1; c <= q.choices().size(); c++) {
          String word = q.choices().get(c - 1);
          String meaning = meanings.get(key(word));
          if (c != q.answer() && meaning != null) slips.add(new Slip(c, word + " : " + meaning + "\n넣어서 읽어 보면 뜻이 통하지 않아."));
        }
        String solution = q.completed() + "\n" + q.translation() + "\n[[" + q.term() + "]] " + q.meaning();
        items.add(new Item(id, id, level, null, null, null, null, q.translation(),
            new Task("빈칸에 들어갈 말은?\n" + q.sentence(), solution, q.answer(), slips, q.choices()), meaning(q, round, meanings, solution), group, Map.of()));
      }
      groups.add(new Group(group, SUBJECT, "영어 어휘 " + grade, r + "회", "", List.of(), "뜻을 묻는 문제", "해석", grade));
    }
  }

  private static Task meaning(PreHighVocabularyBank.Question q, List<PreHighVocabularyBank.Question> round, Map<String, String> meanings, String solution) {
    var words = new LinkedHashMap<String, String>(); // 뜻 → 낱말
    words.put(q.meaning(), q.term());
    for (int c = 1; c <= q.choices().size(); c++) {
      String word = q.choices().get(c - 1);
      if (c != q.answer() && meanings.containsKey(key(word))) words.putIfAbsent(meanings.get(key(word)), word);
    }
    for (var other : round) if (words.size() < 5) words.putIfAbsent(other.meaning(), other.term());
    var choices = new ArrayList<>(words.keySet());
    java.util.Collections.shuffle(choices, new Random(q.term().hashCode())); // 열 때마다 같은 차례
    int answer = choices.indexOf(q.meaning()) + 1;
    var slips = new ArrayList<Slip>();
    for (int c = 1; c <= choices.size(); c++) if (c != answer) slips.add(new Slip(c, "그건 " + words.get(choices.get(c - 1)) + "의 뜻이야."));
    return new Task(q.term() + "의 뜻은?", solution, answer, slips, choices);
  }

  private static String key(String word) {
    return word.toLowerCase(Locale.ROOT);
  }
}
