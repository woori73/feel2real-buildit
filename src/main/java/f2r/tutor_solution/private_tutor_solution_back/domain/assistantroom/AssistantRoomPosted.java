package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

/** 비서방에 새 글이 저장됐다(같은 요청의 재전송·반복 글은 보내지 않는다). 맡긴 일 판이 답글을 찾아 완료로 바꾼다. */
public record AssistantRoomPosted(long roomId, long postId) {}
