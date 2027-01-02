# F2R 도구의 휴대폰 동작 비교

새 기능은 휴대폰 Claude 앱의 F2R 커넥터에서 먼저 실행한다. 코디는 동일한 MCP 도구를 연결한다. 두 앱에서 같은 계정과 같은 문장으로 결과를 비교해 합격을 기록한다.

‘등록’은 해당 권한과 동의가 있는 원장이 도구 목록에서 볼 수 있다는 뜻이다. 각 행의 마지막 칸은 실기기에서 확인한 결과다. 시연 초안은 시연용 학원과 설정이 필요하다. 일부 도구는 관리자 권한이 필요하다.

| 도구 | Claude 앱 됨 | 코디 됨 | 같은 말 비교 결과(날짜) |
| --- | --- | --- | --- |
| `academy_homepage_draft` | 등록 | 등록 | 실기기 비교 대기 |
| `academy_homepage_publish` | 등록 | 등록 | 실기기 비교 대기 |
| `academy_homepage_read` | 등록 | 등록 | 실기기 비교 대기 |
| `academy_lms_change` | 등록 | 등록 | 실기기 비교 대기 |
| `academy_lms_enrollments` | 등록 | 등록 | 실기기 비교 대기 |
| `academy_lms_overview` | 등록 | 등록 | 실기기 비교 대기 |
| `activity_history` | 등록 | 등록 | 실기기 비교 대기 |
| `admissions_search` | 등록 | 등록 | 실기기 비교 대기 |
| `assistant_catalog` | 등록 | 등록 | 실기기 비교 대기 |
| `assistant_room_attach_begin` | 등록 | 코디 앱 연결에는 없음(바깥 비서가 파일을 돌려줄 때 쓴다. 코디는 비서방 첨부를 대화 턴 도구로 받는다) | 실기기 비교 대기 |
| `assistant_room_create` | 등록 | 등록 | 실기기 비교 대기 |
| `assistant_room_list` | 등록 | 등록 | 실기기 비교 대기 |
| `assistant_room_post` | 등록 | 등록 | 실기기 비교 대기 |
| `assistant_room_read` | 등록 | 등록 | 실기기 비교 대기 |
| `assistant_room_video_split` | 등록 | 등록(원장 승인 카드 뒤 실행) | 실기기 비교 대기 |
| `assistant_task_assign` | 등록 | 등록 | 실기기 비교 대기 |
| `assistant_task_status` | 등록 | 등록 | 실기기 비교 대기 |
| `begin_csat_bank_upload` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `begin_studio_upload` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `cafe_publication_history` | 등록 | 등록 | 실기기 비교 대기 |
| `cafe_status` | 등록 | 등록 | 실기기 비교 대기 |
| `codi_ask_assistants` | 등록(바깥 Claude의 코디 손 지휘) | 해당 없음(코디는 ask_assistants) | 실기기 비교 대기 |
| `codi_phone_continue` | 등록(바깥 Claude의 코디 손 지휘) | 해당 없음(코디는 승인 카드) | 실기기 비교 대기 |
| `codi_phone_learn` | 등록(코디 손이 막힌 기록·요령·다시 시험) | 해당 없음(외부 커넥터 전용) | 폴드6 운영 확인 대기 |
| `codi_phone_screen` | 등록(바깥 Claude의 코디 손 지휘) | 해당 없음(코디는 phone_screen_read) | 실기기 비교 대기 |
| `codi_phone_web` | 등록(휴대폰 안 전용 웹 화면에서 웹 일, 화면에 뜨지 않음) | 해당 없음(코디는 browser_*) | 폴드6 운영 확인 대기 |
| `codi_pc_step` | 등록(구독 중인 AI가 PC 코디로 PC의 모든 앱을 보고 움직임, ADMIN) | 해당 없음(외부 커넥터 전용) | 실제 PC 확인 대기 |
| `codi_phone_step` | 등록(외부 에이전트의 직접 화면 읽기·한 동작 또는 동작 묶음 실행) | 해당 없음(외부 커넥터 전용) | 폴드6 운영 확인 대기 |
| `codi_phone_task` | 등록(바깥 Claude의 코디 손 지휘) | 해당 없음(코디는 phone_task) | 실기기 비교 대기 |
| `codi_training_card` | 등록(원장 전용 훈련 통로) | 해당 없음(외부 전용) | 실기기 비교 대기 |
| `codi_training_say` | 등록(원장 전용 훈련 통로) | 해당 없음(외부 전용) | 실기기 비교 대기 |
| `create_studio_task` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `easy_collection_sites` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_assignment_status` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_attendance_check` | 원장 확인 | 원장 확인 | 같은 질문 ‘오늘 출결 보여 줘’ → Claude 앱(F2R 연결)·코디 앱 모두 23명 조회, 기록 0건 (원장 확인 12-08) |
| `f2r_attendance_mark` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_class_change` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_class_list` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_confirm` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_demo_absence_schedule` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_demo_exam_prepare` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_demo_hometax_prepare` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_demo_payment_prepare` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_exam_assign` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_gov_support_list` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_grading_pending` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_grading_photos` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_grading_save` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_grading_cleanup` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_hit_report_decide` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_hit_report_draft` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_hit_report_prepare_confirmation` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_inbox_list` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_inbox_upload_begin` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_job_status` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_lecture_cancel` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_lecture_claim` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_lecture_conti_read` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_lecture_conti_save` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_lecture_finish` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_lecture_order` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_lecture_progress` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_lecture_request` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_lecture_status` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_lecture_upload_begin` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_lecture_usage_record` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_ledger_answer` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_ledger_file_prepare` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_ledger_export` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_ledger_questions` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_ledger_rule_change` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_ledger_summary` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_naesin_answer_key` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_pc_task_brief` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_cancel` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_pc_task_claim` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_exam_read` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_exam_submit` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_finish` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_list` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_pc_task_publish` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_pc_task_request` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_pc_task_review` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_cross_review` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_stage` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_pc_task_upload_begin` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_person_memory_prepare` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_record_change` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_screen_find` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_student_book` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_student_change` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_student_import` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_student_invite` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_point_charge` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_member_temp_password` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_newstart_answer` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_status_report` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_vat_report` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_student_search` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_task_cancel` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_task_list` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_task_request` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_tax_accountant_pack` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_tax_filing_pack` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_tuition_bill_month` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_tuition_change` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_tuition_deposit_check` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_tuition_deposit_decide` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_tuition_status` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_undo` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_usage_summary` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_study_topic` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_study_pack_format` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_study_pack_save` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_study_pack_exam` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_study_pack_read` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_school_preset_save` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_school_preset_read` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_school_preset_note` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_textbook_find` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_textbook_save` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_textbook_grade` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_weakness_save` | 등록 | 등록 | 실기기 비교 대기 |
| `fetch` | 등록 | 등록 | 실기기 비교 대기 |
| `get_asset_versions` | 등록 | 등록 | 실기기 비교 대기 |
| `get_final_context` | 등록 | Wiki 쪽 하나만(같은 이름의 f2r 도구 숨김) | 실기기 비교 대기 |
| `lg_control` | 등록 | 등록 | 원장 금고 등록 후 실물 확인 예정 |
| `lg_devices` | 등록 | 등록 | 원장 금고 등록 후 실물 확인 예정 |
| `lg_status` | 등록 | 등록 | 원장 금고 등록 후 실물 확인 예정 |
| `list_catalog` | 등록 | 등록 | 실기기 비교 대기 |
| `list_parent_notice_drafts` | 등록 | 등록 | 실기기 비교 대기 |
| `list_studio_assets` | 등록 | 등록 | 실기기 비교 대기 |
| `list_studio_tasks` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_case_read` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_record_list` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_result_save` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_case_register` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_case_search` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_consult_answer_draft` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_consult_list` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_consult_read` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_consult_remove` | 등록 | 등록 | 실기기 비교 대기 |
| `newstart_consult_research` | 등록 | 등록 | 실기기 비교 대기 |
| `post_academy_move` | 등록 | 등록 | 실기기 비교 대기 |
| `publish_cafe_article` | 등록 | 등록 | 실기기 비교 대기 |
| `read_academy` | 등록 | 등록 | 실기기 비교 대기 |
| `read_academy_move` | 등록 | 등록 | 실기기 비교 대기 |
| `read_admin_dashboard` | 등록 | 등록 | 실기기 비교 대기 |
| `read_admissions` | 등록 | 등록 | 실기기 비교 대기 |
| `read_analytics` | 등록 | 등록 | 실기기 비교 대기 |
| `read_buildit` | 등록 | 등록 | 실기기 비교 대기 |
| `read_chart` | 등록 | 등록 | 실기기 비교 대기 |
| `read_choonggi` | 등록 | 등록 | 실기기 비교 대기 |
| `read_content` | 등록 | 등록 | 실기기 비교 대기 |
| `read_easy` | 등록 | 등록 | 실기기 비교 대기 |
| `read_grammar` | 등록 | 등록 | 실기기 비교 대기 |
| `read_learning` | 등록 | 등록 | 실기기 비교 대기 |
| `read_members` | 등록 | 등록 | 실기기 비교 대기 |
| `read_newstart` | 등록 | 등록 | 실기기 비교 대기 |
| `read_student_roster` | 등록 | 등록 | 실기기 비교 대기 |
| `read_studio` | 등록 | 등록 | 실기기 비교 대기 |
| `read_studio_asset` | 등록 | 등록 | 실기기 비교 대기 |
| `read_wemade` | 등록 | 등록 | 실기기 비교 대기 |
| `read_wiki` | 등록 | 등록 | 실기기 비교 대기 |
| `save_easy_site_rows` | 등록 | 등록 | 실기기 비교 대기 |
| `save_parent_notice_draft` | 등록 | 등록 | 실기기 비교 대기 |
| `search` | 등록 | 등록 | 실기기 비교 대기 |
| `studio_document` | 등록 | 등록 | 실기기 비교 대기 |
| `studio_image` | 등록 | 등록 | 실기기 비교 대기 |
| `submit_studio_review` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `testprep_overview` | 등록 | 등록 | 실기기 비교 대기 |
| `update_studio_task` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `upload_studio_asset` | 등록 | 대화에서 숨김(작업 세션 전용) | 실기기 비교 대기 |
| `f2r_bizplan_form_begin` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_bizplan_form_read` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_bizplan_mentoring_add` | 등록 | 등록 | 실기기 비교 대기 |
| `f2r_bizplan_export` | 등록 | 등록 | 실기기 비교 대기 |
| `wemade_news_draft` | 등록(원장 연결의 위메이드방 최근 소식 초안) | 해당 없음(외부 커넥터 전용) | 실기기 비교 대기 |

## 자동 검사와 실물 확인

CI는 같은 원장 권한과 동의 범위로 외부 커넥터와 코디 턴 각각에 JSON-RPC `tools/list`를 보내 이름과 정의를 대조한다. 목록 중복, 문서 누락, 코디 전용 도구는 실패다. Claude에서 먼저 제공하고 코디로 이관 중인 도구만 이름·이유·목표일을 허용 목록에 기록한다. 만료되거나 이관이 끝난 예외도 검사가 잡는다. [이관 허용 목록](CODI_PARITY_ALLOWLIST.tsv)

코디 대화 턴에서 일부러 빼는 도구(원장 승인 2026-12-11, `CodiAgentMcp.CODI_CHAT_HIDDEN`): 제작·렌더·검수 세션(작업자)만 쓰는 단계 도구 18개와, 내신 Wiki가 붙은 턴의 f2r `get_final_context`(같은 이름의 Wiki 도구가 전체 Context를 준다). 대화 사용자는 맡기기·현황·취소·게시 승인 도구를 그대로 쓴다. 외부 커넥터(Claude 앱·작업 세션)의 목록은 그대로이며, CI 대조는 이 목록을 허용된 차이로 본다.

코디 대화 턴에만 붙는 도구 `phone_task`(원장 확정 2026-12-12, docs/codi/CODI_PHONE_PORTAL_r1.md): 사용자 본인의 실제 휴대폰(「내 폰 연결」)을 서버가 조작하는 도구라 외부 커넥터에는 없다. 외부 Claude 앱은 그 사용자의 휴대폰 연결을 갖지 않기 때문이다. 연결 기능(`PhoneTaskRunner`)이 있는 서버의 코디 턴에서만 목록에 붙고, 승인 카드 `phone_task_approve`는 모델이 부를 수 없다. 읽기 전용 `phone_screen_read`(지금 앞 화면 글·가린 사진, 2026-12-13)도 같은 조건으로만 붙는다. 대조 검사는 이 기능 없이 돌므로 표에 줄을 두지 않는다.

코디 대화 턴에만 붙는 읽기 도구 `codi_pending_approvals`·`recent_attachment_view`(2026-12-13 원장 실사용): 앞의 것은 코디 대화에 올라간 아직 누르지 않은 승인 카드와 F2R 승인 대기 초안(`f2r_job_status`를 jobId 없이 부른 결과)을 한 목록·건수로 읽고, 뒤의 것은 코디에 보낸 최근 사진(방마다 3장, V1226)을 모델이 골라 다시 본다. 둘 다 코디 대화 방의 기록이라 외부 커넥터에는 없다(외부 Claude 앱은 `f2r_job_status`로 F2R 승인 대기 초안을 본다). 대조 검사는 이 두 이름을 코디 쪽 목록에서 빼고, 외부 목록에 없음을 확인한다.

코디 대화 턴에만 붙는 카드 도구 `room_video_upload_card`(2026-12-14 원장 실사용 「오늘 촬영한 동영상 비서방으로 보내거라」): 코디 앱 화면에 「비서방에 올리기」 카드(보기 카드 `ROOM_VIDEO_UPLOAD`)를 그리는 도구라 외부 커넥터에는 없다. 대조 검사는 이 이름도 코디 쪽 목록에서 빼고 외부 목록에 없음을 확인한다.

LG 실물 검증은 원장이 `/codi/settings`의 학원 금고에 열쇠를 한 번 저장하고 두 앱에서 기기 제어에 동의한 뒤 진행한다. 두 앱 각각에서 기기와 상태를 확인한 뒤 “학원 청소기 청소 시작해 줘”라고 말한다. Claude 앱에서 실제 출발과 상태 변화를 확인한 뒤 청소기를 같은 시작 상태에 두고 코디 앱에서 반복한다. 두 번의 출발을 기기 상태와 촬영으로 확인한 날에 표를 갱신한다.
