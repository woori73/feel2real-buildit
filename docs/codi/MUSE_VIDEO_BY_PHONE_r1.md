# 휴대폰 뮤즈로 영상 만들기 (웹 3D 연습 영상 → 뮤즈) r1

> 원장 지시 2026-12-31 「휴대폰으로 뮤즈로 하면 됨」, 「그 방법도 md로 만들어 저장해두게」.
> 상태: **완성본까지 실제로 됨(2026-12-31, 폴드6)**. 결과는 7번.

## 1. 한눈에

| 순서 | 하는 일 | 누가 |
|---|---|---|
| 1 | 장면을 정하고 웹 3D로 회색 연습 영상을 만든다 | 코디 |
| 2 | 연습 영상을 원장께 보여 드린다 | 코디 → 원장 확인 |
| 3 | 영상을 비서방에 첨부하고 휴대폰 크롬으로 내려받는다 | 코디 |
| 4 | 다운로드 목록에서 「공유 → Muse」 | 코디 |
| 5 | 설명을 넣고 보낸다 | 코디 |
| 6 | 4~8분 뒤 결과를 받는다 | 첫 시험은 원장이 받아 대화에 올림. 코디가 받는 길은 아직 시험 전 |
| 7 | 학원 이름, 글자, 로고는 우리가 나중에 얹는다 | 코디 |

원장의 뮤즈 포인트를 쓴다. 「무료」라고 단정하지 않고, 설명 끝에 「결제가 필요하면 만들지 말고 멈춰」를 꼭 넣는다.

## 2. 연습 영상 규격

- 세로 720×1280, **정확히 24fps**, H.264 MP4, 회전 정보 없음, 소리 없음
- 12초 = 3초 장면 4개. 장면마다 카메라 움직임은 하나만
- 회색 상자와 도형으로 만들고, 사람만 색으로 구분한다(파랑 = 선생님, 주황 = 학생)
- 글자와 로고는 넣지 않는다
- 전체를 만들기 전에 장면마다 두 장씩 뽑아 구도를 먼저 본다

three.js로 그리고 Playwright로 한 장씩 저장한 뒤 ffmpeg로 묶는다. 시간을 인자로 받는 `draw(t)` 하나로 그리면 언제 뽑아도 같은 그림이 나온다.

```js
// scene.js — 뼈대. 장면마다 Scene을 따로 만들고 시간으로 고른다
import * as T from 'three';
const W = 720, H = 1280;
const r = new T.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
r.setSize(W, H); document.body.appendChild(r.domElement);
const cam = new T.PerspectiveCamera(42, W / H, .05, 80);
const mix = (a, b, k) => a + (b - a) * k, ease = k => k * k * (3 - 2 * k);
window.draw = t => {
  const i = Math.min(3, Math.floor(t / 3)), k = ease((t - i * 3) / 3);
  // scenes[i]: { scene, from:[x,y,z], to:[x,y,z], look:[x,y,z], move(t) }
  const s = scenes[i];
  cam.position.set(...s.from.map((v, n) => mix(v, s.to[n], k)));
  cam.lookAt(...s.look); s.move?.(t);
  r.render(s.scene, cam);
};
window.ready = 1;
```

```js
// shot.cjs — 288장(12초 × 24)을 저장. 번호를 넘기면 그 장만 뽑는다
const { chromium } = require('playwright'), fs = require('fs');
(async () => {
  const list = process.argv[2] ? process.argv[2].split(',').map(Number) : [...Array(288).keys()];
  const b = await chromium.launch({ args: ['--use-gl=swiftshader', '--enable-unsafe-swiftshader', '--allow-file-access-from-files'] });
  const p = await b.newPage({ viewport: { width: 720, height: 1280 } });
  await p.goto('file://' + __dirname + '/i.html'); await p.waitForFunction('window.ready');
  for (const i of list) {
    const u = await p.evaluate(t => { draw(t); return document.querySelector('canvas').toDataURL('image/jpeg', .92); }, i / 24);
    fs.writeFileSync(`${__dirname}/f/${String(i).padStart(4, '0')}.jpg`, Buffer.from(u.split(',')[1], 'base64'));
  }
  await b.close();
})();
```

```bash
npx esbuild scene.js --bundle --outfile=b.js
```

`i.html`은 `<body style="margin:0"><script src="b.js"></script>` 한 줄이다. `f` 폴더를 먼저 만든다.

```bash
node shot.cjs && ffmpeg -framerate 24 -i f/%04d.jpg -c:v libx264 -crf 18 -pix_fmt yuv420p -movflags +faststart rehearsal.mp4
```

288장을 뽑는 데 1분이 걸리지 않았다.

## 3. 휴대폰으로 옮기기

1. 비서방에 「연습 영상 올립니다」 글을 올리고 MP4를 첨부한다. 파일 이름은 영어로 짧게 쓴다.
2. 휴대폰에서 첨부 내려받기 주소(`download=true`)를 연다. 원장 계정으로 로그인된 크롬이라 바로 받아진다.
3. 크롬 메뉴 → 다운로드에서 파일이 보이는지 확인한다.

## 4. 뮤즈에 첨부하기

- **되는 길**: 크롬 다운로드 목록 → 파일의 「옵션」 → 「공유」 → 「Muse」. 뮤즈 입력칸에 영상이 붙은 채 열린다.
- **안 되는 길**: 뮤즈의 「＋」 첨부 메뉴. 사진에는 카메라, 사진, 동영상, 파일이 보이지만 누를 수 있는 목록에 잡히지 않아 코디 손으로 고를 수 없다.
- 「옵션」 메뉴에는 「삭제」도 함께 있다. 「공유」만 누른다.
- 글은 입력칸을 먼저 눌러 키보드를 띄운 다음 넣는다. 누르기와 넣기는 따로 보낸다(화면이 바뀌어 한 번에 보내면 멈춘다).
- 보내기 전에 첨부 그림과 글 끝부분이 들어갔는지 화면으로 확인한다.

## 5. 설명 틀

```text
첨부한 회색 영상(12초)을 참고해서 Muse Video 2로 12초 세로(9:16) 학원 광고 영상을 하나 만들어 줘.

[그대로 따를 것] 카메라 위치와 움직임, 장면 4개의 순서와 길이(각 3초). 회색 상자와 도형은 실제 물건으로 바꿔 줘. 파란 사람은 선생님, 주황 사람은 학생이야.

[장면]
1) 0~3초: …
2) 3~6초: …
3) 6~9초: …
4) 9~12초: …

[느낌] 실제 카메라로 찍은 영화 같은 실사, 따뜻한 조명. 잔잔한 음악. 사람 말소리는 없음. 인물은 모두 가상의 사람.

[넣지 말 것] 글자, 로고, 자막, 간판 글씨, 추가 장면.

만들기 전에 무료 한도 안에서 되는지 먼저 확인해 줘. 무료면 바로 만들고, 돈이나 크레딧 결제가 필요하면 만들지 말고 멈춰서 알려 줘.
```

- 학생은 나이를 적는다(17~18살). 적지 않으면 너무 어리게 나온 적이 있다.
- 실제 학생의 얼굴 사진, 이름, 성적은 보내지 않는다.
- 고칠 때는 처음부터 다시 쓰지 말고 바꿀 곳만 말한다.

## 6. 휴대폰을 쓸 때 지킬 것

- 원장이 쓰는 중이면(화면이 혼자 바뀜, 다른 비서의 승인 카드가 떠 있음) 멈추고 기다린다.
- 다른 비서의 「실행」, 「승인」은 원장이 누른다.
- `BUSY`나 `STALE`이 나오면 새 화면을 읽고 다시 한다. 앞의 번호를 그대로 쓰지 않는다.
- 뮤즈가 만드는 동안 「생성 중지」는 누르지 않는다. 그동안 휴대폰은 써도 된다.

## 7. 결과 기록

| 날짜 | 영상 | 첨부와 보내기 | 결과 |
|---|---|---|---|
| 2026-12-31 | 교습소 겨울방학 12초, 장면 4개 | 됨(원장이 누른 횟수 0) | 약 4분. 720×1280, 24fps, 12.0초. 장면 4개의 순서, 길이, 카메라 움직임이 연습 영상과 맞음 |

### 첫 시험에서 배운 것

- 연습 영상에서 사람의 팔을 들어 두면 그대로 따라 한다. 화면 끝에서 손이 잘렸다. 팔은 화면 안에 두거나 내려 둔다.
- 음악은 5초쯤부터 작아져 끝에는 거의 들리지 않았다. 음악은 우리가 따로 깐다.
- 공책과 책은 백지로 나온다. 「단어」 같은 글을 얹으면 그림과 맞지 않으니 장면에 맞는 글을 고른다.
- 손가락, 책처럼 핵심 동작이 있는 자리에는 글자를 얹지 않는다.
- 끝 화면(3초)은 마지막 장면을 흐리게 해서 우리가 붙인다. 문의 방법이 없으면 광고로는 부족하다.
- 원장께 드리기 전에, 만든 과정을 모르는 다른 AI에게 학원 원장의 눈으로 한 번 보게 한다.
