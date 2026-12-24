# PC 코디

글로 시키면 Windows PC에서 대신 하는 프로그램. 공개 프로그램 [Benson](https://github.com/kenveroworks/benson)(MIT)을 고정된 판에서 받아 우리 패치만 얹는다. 원본 코드는 이 저장소에 두지 않는다.

| 파일 | 내용 |
|---|---|
| `UPSTREAM` | 원본 주소와 고정 커밋 |
| `patches/` | 코디로 바꾼 부분 전부 |
| `scripts/prepare.sh` | 원본을 받아 패치를 얹는다(기본 위치 `pc-codi/.src`) |
| `scripts/publish.ps1` | Windows용 `CodiPC.exe` 한 개를 만든다 |
| `check/` | 가짜 두뇌로 메모장에 한글을 쓰는지 실제로 켜 보는 확인 |
| `LICENSE-BENSON` | 원본 저작권 글(지우지 않는다) |

고칠 때: `prepare.sh` → `.src`에서 수정 → `dotnet test windows/src/Benson.Tests/Benson.Tests.csproj` → `scripts/save-patch.sh`.

설계와 상태: [docs/codi/PC_CODI_HAND_r1.md](../docs/codi/PC_CODI_HAND_r1.md)
