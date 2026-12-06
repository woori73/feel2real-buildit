package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import java.util.*;

interface LessonCloud {
  void upload(String id, byte[] audio);

  void start(String id);

  Optional<String> transcript(String id);

  void erase(String id);

  Map<String, String> summarize(String transcript);
}
