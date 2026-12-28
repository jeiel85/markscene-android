# MarkScene

> 사진을 고르면 그날의 지면이 되는 Android 사진 일기입니다. 인터넷 권한이 없습니다.

[GitHub Pages](https://jeiel85.github.io/markscene-android/) ·
[APK Releases](https://github.com/jeiel85/markscene-android/releases) ·
[Privacy Policy](https://jeiel85.github.io/markscene-android/privacy/) ·
[Play Store Checklist](docs/PLAY_STORE_CHECKLIST.md)

## 현재 버전

| 항목 | 값 |
| --- | --- |
| 앱 이름 | MarkScene |
| 최신 문서 기준 | v3.0.0 (준비 중, 배포된 최신은 v2.6.13) |
| Android Application ID | `com.markscene.app` |
| 루트 패키지 | `com.markscene.app` |
| 저장소 | <https://github.com/jeiel85/markscene-android> |
| 공개 페이지 | <https://jeiel85.github.io/markscene-android/> |
| 개인정보 처리방침 | <https://jeiel85.github.io/markscene-android/privacy/> |
| 라이선스 | [MIT License](LICENSE) |

## 무엇을 하나

- **하루가 한 지면**: 사진 여러 장을 고르면 찍은 날의 지면에 저절로 들어갑니다. 자르지 않고 비율에 맞춰 놓고, 지면 색은 그날 사진에서 가져옵니다.
- **글은 쓰고 싶을 때만**: 하루 글과 사진마다의 글, 장소, 태그를 언제든 고칩니다.
- **다시 보기**: 달력, 지난 해 같은 날, 글·장소·태그·사진 속 글자로 찾기.
- **내보내기**: 지면을 그림 한 장으로 공유하고, 일기 전체를 ZIP으로 백업합니다. 안에 든 `diary.md`는 다른 앱에서도 읽힙니다.
- **잠금**: 생체 인증이나 기기 비밀번호, 화면 캡처 막기.
- **홈 화면 위젯**

2.x의 기록은 업데이트하면 일기로 옮겨집니다.

## 공개 자료

| 자료 | 위치 |
| --- | --- |
| GitHub Pages 랜딩 | <https://jeiel85.github.io/markscene-android/> |
| 개인정보 처리방침 | <https://jeiel85.github.io/markscene-android/privacy/> |
| Play Store 등록 문구 | [docs/STORE_LISTING_KO.md](docs/STORE_LISTING_KO.md) |
| 앱 아이콘 512x512 | [store-assets/MarkScene_icon_512.png](store-assets/MarkScene_icon_512.png) |
| Feature graphic 1024x500 | [store-assets/MarkScene_feature_graphic_1024x500.png](store-assets/MarkScene_feature_graphic_1024x500.png) |
| 스크린샷 | [store-assets](store-assets) |
| 릴리즈 체크리스트 | [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md) |
| Play Store 체크리스트 | [docs/PLAY_STORE_CHECKLIST.md](docs/PLAY_STORE_CHECKLIST.md) |

## 개인정보

- 인터넷, 카메라, 갤러리, 위치 권한이 없습니다. 라이브러리가 넣는 인터넷 권한도 뺍니다.
- 사진은 Android Photo Picker로 고른 것만 다루고, 위치 같은 사진 속 정보를 뺀 사본을 앱 안에 둡니다.
- 태그와 사진 속 글자는 기기 안에서 읽습니다(ML Kit). 한국어 글자 인식 모델은 Google Play 서비스가 내려받습니다.

## 기술

Kotlin, Jetpack Compose, Room, Coil, ML Kit, Glance. 글꼴은 [Pretendard](https://github.com/orioncactus/pretendard)([OFL](docs/licenses/LICENSE-Pretendard.txt))입니다. 구조는 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)에 있습니다.

## 빌드와 검증

```bash
# 단위 테스트
./gradlew :app:testDebugUnitTest

# 린트
./gradlew :app:lintDebug

# 디버그 APK
./gradlew :app:assembleDebug
```

GitHub Actions가 최종 Android CI와 GitHub Pages 배포 검증을 담당합니다.

## 릴리스

`gradle/libs.versions.toml`의 버전과 `CHANGELOG.md`의 `## vX.Y.Z` 항목을 맞춘 커밋에 태그 `vX.Y.Z`를 올리면 두 워크플로가 함께 돕니다.

- `release-apk.yml`: GitHub 릴리스와 APK를 만듭니다(저장소 Secrets `RELEASE_*`).
- `play-release.yml`: 단위 시험 → Play용 AAB 빌드 → 업로드 키 지문 확인 → Play 비공개 테스트(`alpha`) 업로드 → 트랙 확인. GitHub 환경 `play`(main 브랜치·`v*` 태그만)에서 돌고, 승인 없이 바로 시작됩니다. 출시 노트는 CHANGELOG의 Added·Changed·Fixed 항목(ko-KR, 500자까지)입니다.

Play 업로드는 이 워크플로로만 합니다. 로컬에서 AAB를 만들어 Play Console에 손으로 올리지 않습니다(같은 versionCode를 두 번 올리면 거부됩니다). 올리지 않고 확인만 하려면 Actions → Play release → Run workflow에서 `dry_run`을 켭니다. 자세한 설정은 [RELEASE_SETUP.md](RELEASE_SETUP.md)를 봅니다.

## 문서

- [AGENTS.md](AGENTS.md): 에이전트 작업 규칙
- [docs/PRD.md](docs/PRD.md): 제품 요구사항
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): 아키텍처
- [docs/DATA_MODEL.md](docs/DATA_MODEL.md): 데이터 모델과 옮기는 방법
- [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md): 디자인
- [docs/PRIVACY_AND_SECURITY.md](docs/PRIVACY_AND_SECURITY.md): 개인정보 및 보안 원칙
- [docs/2x/](docs/2x): 2.x의 문서

## 에이전트 작업 방식

이 저장소의 단일 진입 규칙은 [AGENTS.md](AGENTS.md)입니다. 작업 전 최신 `main`을 기준으로 상태를 확인하고, 문서와 작업 이력을 읽은 뒤 작은 범위로 구현, 검증, 기록, 커밋, 푸시까지 진행합니다.
