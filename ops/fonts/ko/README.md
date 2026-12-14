# 한글 글꼴 묶음 (오픈소스, OFL-1.1)

시험지·학습지 PDF 조판에 쓸 한글 글꼴을 한 번에 설치한다. 글꼴 파일(약 190MB)은 저장소에 넣지 않고, `fonts.tsv`의 공식 주소에서 받아 sha256을 확인한 뒤 설치한다.

```bash
bash ops/fonts/ko/install.sh
```

- 기본 설치 위치: `~/.local/share/fonts/f2r-ko` (설치 후 `fc-cache` 자동 실행)
- 이미 설치된 파일은 건너뛴다(2회차 수 초).
- 출처: Google Fonts 저장소(`google/fonts` ofl), Pretendard 릴리스 v1.3.9, D2Coding 릴리스 1.3.2.

| 용도 | 글꼴 |
|---|---|
| 본문 명조(시험지 지문) | 나눔명조, 고운바탕, 함렛, Noto Serif KR, 송명 |
| 본문 고딕(발문·표) | Pretendard(9굵기), 나눔고딕, Gothic A1, IBM Plex Sans KR, Noto Sans KR, 고운돋움 |
| 제목·강조 | 도현, 주아, 검은고딕(Black Han Sans), 해바라기(Sunflower) |
| 손글씨 느낌 | 나눔펜, 나눔붓, 개구, 하이멜로디, 디필레이아 |
| 고정폭(코드·정답표) | 나눔고딕코딩, D2Coding |

글꼴 추가 시 `fonts.tsv`에 `sha256 파일명 주소 라이선스` 한 줄을 넣는다. 라이선스가 OFL 등 상업 이용 허용인 글꼴만 넣는다.
