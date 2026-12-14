# 회의 기록 문서 출력기

서버 설정 `codi.meeting-record.render-python`에는 출력 전용 Python 실행 파일을, `codi.meeting-record.render-script`은 비워 두면 JAR에 포함된 `meeting-render.py`를 사용한다. 별도 출력기를 설치한 경우 절대 경로를 지정한다. Linux 출력 환경에 Cairo, Fontconfig, FreeType과 공고에서 요구한 글꼴을 설치한 뒤 전용 가상환경에 `pip install -r meeting-render-requirements.txt`를 실행한다. 동일 이름 글꼴의 라이선스와 설치 여부는 배포 환경에서 확인한다. rhwp manylinux 휠 0.8.1을 불러올 때 `FT_Palette_Data_Get` 오류가 있으면 전용 실행기에서 시스템 FreeType을 먼저 로드한다.

PDF는 HWPX 페이지의 SVG를 Cairo로 출력하고 PDFBox로 병합한다. 한글 표와 문단 텍스트가 결과 PDF에 들어오는지 확인한다. 실제 쪽수는 병합한 PDF에서 다시 읽는다. 본문 외 쪽수가 불명확할 때는 전체 쪽수와 확인 안내를 반환한다. HWPX는 문자·문단 스타일과 표를 포함한 원래 패키지로 반환한다. DOCX 변환에는 Java 지원 LibreOffice Writer와 모든 사용자용 H2Orestart 확장이 필요하다. [H2Orestart 릴리스](https://github.com/ebandal/H2Orestart/releases/tag/v0.9.0)

출력기는 임시 디렉터리만 쓰고 외부 네트워크·클라우드 자격 증명에 접근하지 않는 서비스 계정에서 실행한다. 각 작업은 독립된 Office 프로필을 사용한다. 출력 환경에서 PDF, HWPX, DOCX로 각각 합성 문서를 만든 뒤 서비스에 연결한다.

## 받아쓰기 저장소

`codi.meeting-record.bucket`과 `codi.meeting-record.region`을 지정한다. 버킷은 이 작업 전용 비공개 버킷이며 버전 관리를 사용하지 않는다. 서버는 개별 사업체·소유자·작업 UUID별 접두사로 원본과 Transcribe 결과를 분리한다. 원본은 받아쓰기 완료·실패 확인 즉시 삭제한다. S3 수명 규칙은 `meeting/` 객체 만료와 미완료 멀티파트 중단을 각각 1일로 설정한다. S3 수명 규칙은 비동기로 실행된다. 권한 정책과 수명 규칙 적용은 운영 담당자가 진행한다.
