> GitHub Issue: [#17](https://github.com/jeiel85/markscene-android/issues/17)

## Security, Privacy & Trust (보안, 프라이버시 및 신뢰) 전략

플레이 스토어 Top 10 진입을 위해 사용자의 민감한 데이터를 보호하고 신뢰를 구축하는 10가지 전략입니다.

- [x] **[Sec] 생체 인증(Biometrics) 잠금 기능**: 민감한 시각적 메모 보호를 위해 앱 실행 시 지문/얼굴 인식을 요구하는 프라이버시 잠금 옵션 제공. (v2.5.0 - 백그라운드 자동 잠금 추가, v2.6.12 - 자동 잠금이 실제로 걸리도록 수정 #24)
- [x] **[Sec] 갤러리 숨김**: 기록 사진을 앱 전용 저장소(filesDir)에 보관해 시스템 기본 갤러리나 다른 앱에 노출되지 않음. (v2.5.0 의 .nomedia 토글은 앱 전용 저장소에서 효과가 없어 v2.6.12 에서 제거)
- [x] **[Sec] 모델 다운로드 토큰 암호화 스토리지**: Android Keystore 기반 EncryptedSharedPreferences + allowBackup=false + auto-backup 방지. (2026-05-29)
- [x] **[Privacy] 권한 요청 시나리오 투명화**: (v2.3.0)
- [x] **[Trust] 로컬 처리 인증 배지 UI**: (v2.3.0)
- [x] **[Privacy] EXIF 메타데이터 제거**: 기록 사진은 저장할 때 WebP 로 다시 인코딩되어 위치정보 등 EXIF 가 남지 않음. (v2.5.0 의 토글은 값을 읽는 곳이 없어 v2.6.12 에서 제거)
- [ ] **[Trust] 투명한 데이터 내보내기/가져오기 (JSON/ZIP)**: (BackupManager 존재, ZIP/CSV/MD 내보내기 구현됨)
- [x] **[Sec] 클립보드 보호**: 모델 다운로드 토큰 입력 필드 마스킹 + 자동완성 차단 + 표시/숨김 토글. (2026-05-29)
- [x] **[Trust] 프라이버시 영수증(Privacy Dashboard)**: (v2.2.0)
- [x] **[Sec] 스크린샷 방지 옵션**: (v2.2.0)
