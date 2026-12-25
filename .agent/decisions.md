# Agent Decisions

## D001: Basic Experience Must Work Without API Key

Decision: The app must provide a useful basic experience without requiring an AI API key.

Reason: If API key setup is mandatory, the initial product experience becomes too weak and too technical for general users.

Implication: Local tag suggestions, manual editing, local saving, and local search are MVP requirements.

## D002: Local VLM Only for Advanced AI

Decision: Advanced AI analysis uses only an app-downloaded local VLM model.

Reason: The product promise is local-first, and the user explicitly chose to remove Gemini/BYOK API Key input and external AI fallback.

Implication: Settings manages local model download/delete and optional model-download tokens only. Record detail must not call external AI providers.

## D003: Local-First Storage

Decision: Records, tags, and analysis results are stored locally by default.

Reason: The app handles potentially sensitive photos and personal notes.

Implication: No backend is used in MVP.

## D004: Photo Picker Over Broad Gallery Permission

Decision: Gallery import should use Android Photo Picker.

Reason: The app only needs images selected by the user, not broad access to the media library.

Implication: Do not add broad media permissions unless explicitly approved later.

## D005: AI Results Are Suggestions

Decision: AI and local tag outputs must be editable suggestions, not guaranteed facts.

Reason: Image analysis can be wrong, especially for counts, small objects, or ambiguous scenes.

Implication: UI must allow editing, deletion, and manual additions.

## D006: Remove External BYOK Fallback

Decision: Advanced photo analysis requires an app-downloaded approved on-device VLM model. BYOK Gemini is not a fallback.

Reason: Local VLM analysis better matches MarkScene's privacy promise and avoids requiring an external API key for richer object/tag suggestions.

Implication: Settings must manage local model download/delete, record detail must disclose on-device processing, and local VLM output must be stored as editable suggestions with a distinct source.


## 2026-04-30 - Project Naming

Decision:
- Use `MarkScene` as the app and project name.
- Use `markscene-android` as the default GitHub repository name.
- Use `com.markscene.app` as the default Android `applicationId` and root package.

Reason:
- The name communicates the core product idea: marking and remembering scenes from photos.
- It fits the local-first visual memo concept while leaving room for object tagging, scene records, and optional AI analysis.

## 2026-11-27 - Play Upload Key Pinned in CI

Decision:
- Play 업로드 키는 로컬 `.keystore/release.keystore`(별칭 markscene, 인증서 SHA-256 `83:1F:8B:D9:6E:BB:5F:D0:8B:BF:3E:64:30:24:AA:CD:22:BA:54:30:03:9B:2B:D9:C2:A7:77:5D:17:5F:C3:3A`)입니다. Play Console 앱 무결성의 업로드 키와 같다는 것을 사용자가 확인했습니다(2026-11-28).
- `play-release.yml`은 이 지문을 `UPLOAD_CERT_SHA256`으로 고정하고, 다른 키로 서명된 번들은 올리기 전에 멈춥니다. 키는 GitHub 환경 `play`의 Secrets에만 둡니다.

Reason:
- GitHub 릴리스 APK(`release-apk.yml`, 저장소 Secrets `RELEASE_*`)는 다른 키(`22:30:C7:84:…:E9:A1:C7`)로 서명됩니다. 키를 섞으면 Play가 업로드를 거부합니다.

Implication:
- GitHub APK와 Play 버전은 서로 덮어 설치할 수 없습니다(지우고 다시 설치).
- 업로드 키를 바꾸면(Play Console 업로드 키 재설정) 워크플로 지문과 환경 Secrets를 함께 바꿉니다.


## 2026-12-25 - Target API 36 Toolchain

Decision:
- `compileSdk`·`targetSdk`를 36으로 올리고, 빌드 도구는 그에 필요한 만큼만 올립니다: AGP `8.6.1` → `8.10.1`, Gradle wrapper `8.7` → `8.11.1`.
- Kotlin `2.0.20`, KSP `2.0.20-1.0.24`, Compose BOM과 나머지 라이브러리 버전은 그대로 둡니다.
- 앱 코드는 바꾸지 않습니다. 루트의 항상 켜진 `BackHandler`(`MarkSceneApp.kt`)도 그대로 둡니다.

Reason:
- Google Play가 API 36 미만을 대상으로 하는 업데이트를 받지 않습니다.
- AGP 릴리스 노트 기준으로 API 36을 지원한다고 적힌 첫 버전이 AGP 8.10입니다(8.9는 최대 API 35). AGP 8.10의 최소 Gradle은 8.11.1입니다. AGP 8.11 이상은 Gradle 8.13이 필요해 더 큰 변경이 됩니다.
- Kotlin 문서의 호환표에서 KGP 2.0.20이 "fully supported"인 범위는 AGP 8.5 / Gradle 8.8까지입니다. 기존 AGP 8.6.1도 이미 그 범위 밖이었고, 범위를 맞추려면 Kotlin 2.2 이상으로 올려야 해서 KSP·Compose 컴파일러·`kotlinOptions` DSL까지 함께 바뀝니다. compileSdk 36에는 필요하지 않아 올리지 않았습니다. 이 조합이 실제로 빌드되는지는 CI(lint·단위 테스트·빌드·에뮬레이터 스모크)로 확인합니다.
- Android 16(대상 36) 동작 변경을 코드와 대조한 결과 고칠 곳이 없었습니다: edge-to-edge opt-out 미사용, `onBackPressed`/`KEYCODE_BACK` 미사용(Compose `BackHandler`만 사용), 방향·크기 조절 제한 없음, 예약 작업·포그라운드 서비스·JobScheduler 없음, 중첩 인텐트 재실행 없음, 로컬 네트워크 접근 없음.
- 루트 `BackHandler`를 끄면 오늘 화면에서 뒤로 가기가 시스템 기본 동작(작업을 뒤로 보냄)이 되어 `activity.finish()`가 호출되지 않습니다. 생체 잠금만 켜고 자동 잠금은 끈 사용자는 앱을 다시 열 때 잠금이 걸리지 않게 되므로, 홈으로 돌아가는 미리보기 애니메이션을 포기하고 현재 동작을 유지합니다.

Implication:
- Android 16 기기에서는 화면 사이 뒤로 가기에 Navigation Compose의 미리보기 전환이 보이고, 오늘 화면에서 뒤로 가면 미리보기 없이 앱이 종료됩니다.
- 로컬에서 빌드하려면 Gradle 8.11.1 배포본을 새로 받습니다.
- 다음에 Kotlin을 올릴 때 AGP·Gradle·KSP 호환표를 함께 맞춥니다.


## 2026-12-26 - 완성도 수정에서 정한 것 (v2.6.12)

Decision:
- 앱 시작 시 정리는 `cacheDir`만 대상으로 합니다. `filesDir/records`(기록 사진)와 `filesDir/audio`(오디오 메모)는 사용자 데이터라 기록을 삭제할 때만 지웁니다.
- 백업 ZIP 형식: `data.json`과 `images/`는 그대로 두고 `extras.json`(기억 맥락·기억 유형·분석 요약·사진 대화)과 `audio/<기록 id>.<확장자>`를 더했습니다. `extras.json`이 없는 예전 백업도 복구합니다. 사진이 없는 기록은 복구하지 않고 개수를 알립니다.
- 자동 잠금은 `ON_STOP`에서 잠그되, 앱이 직접 띄운 사진·파일 선택기에 다녀오는 동안(최대 5분)은 잠그지 않습니다. 잠금 화면이 떠 있는 동안에도 안쪽 화면의 입력 내용과 선택기 결과 수신이 유지되도록 본문을 `SaveableStateProvider`로 감쌌습니다.
- 검색·필터·다시 보기 선별은 이미 메모리에 있는 기록 목록을 순수 함수(`RecordSearch`, `RecallSelector`)로 거릅니다. DAO의 `searchRecords`는 앱에서 더 쓰지 않습니다(기존 통합 테스트가 써서 남김).
- 효과가 없던 설정(EXIF 제거, 갤러리 숨김)과 가짜 성공을 표시하던 상세 화면 크롭 버튼은 구현하지 않고 없앴습니다.
- 로컬 AI 모델 다운로드는 앱 프로세스 수명의 `LocalVlmDownloader`에서 실행합니다. 포그라운드 서비스·WorkManager는 새 권한과 알림이 필요해 넣지 않았습니다.

Implication:
- 앱 프로세스가 종료되면 모델 다운로드는 끊기고 이어받지 않습니다.
- 저장된 기록의 사진을 바꾸거나 제목·메모·태그를 고치는 기능은 여전히 없습니다(제품 결정 필요).
