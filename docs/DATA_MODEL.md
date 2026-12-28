# 데이터 모델

Room DB `diary.db`, 1판. 스키마는 `app/schemas`에 있습니다. 날짜는 모두 `LocalDate.toEpochDay()` 값이라 시간대가 바뀌어도 일기의 날짜는 그대로입니다.

## photos

| 칸 | 뜻 |
| --- | --- |
| `id` | 고유 번호. 2.x에서 옮긴 것은 옛 번호를 그대로 씁니다 |
| `file` | `filesDir/records/` 안의 파일 이름. 비어 있으면 사진을 잃고 글만 남은 기록 |
| `day` | 들어간 날 |
| `takenAt` | 찍은 시각(ms). 하루 안의 순서 |
| `caption`, `place` | 사용자가 쓴 글과 장소. 장소는 사진의 위치 정보에서 읽지 않습니다 |
| `words` | 기기 안에서 읽은 사진 속 글자 |
| `aspect`, `colour` | 가로÷세로 비율, 대표색 |
| `voice` | 2.x에서 붙인 오디오 파일 이름(`filesDir/audio/`). 새로 붙이지는 않습니다 |

## tags

`photoId` + `name`. 사진을 지우면 함께 지워집니다.

## days

`day`, `note`(하루 글), `coverId`(대표 사진). 대표를 고르지 않은 날은 첫 사진을 씁니다.

## 백업 ZIP (format 3)

- `diary.json`: 되돌릴 때 읽는 것
- `diary.md`: 사람이 읽는 것
- `photos/`, `audio/`

되돌리기는 지금 일기에 더하는 방식입니다. 같은 번호의 사진은 두 번 넣지 않고, 이미 쓴 글은 덮어쓰지 않습니다. 사진 파일을 잃은 기록이면 파일만 되찾습니다. 2.x 백업(`data.json`, `extras.json`, `images/`)도 읽습니다.

## 2.x에서 옮길 때

```text
변경 전 구조: markscene.db (1~10판, photo_records 외)
변경 후 구조: diary.db (photos, tags, days)
마이그레이션 방법: 옛 DB의 사본을 읽어 새 DB에 넣음. 사진·오디오 파일은 그 자리에서 함께 씀
실패 시 동작: 끝난 것으로 적지 않고 다음에 켤 때 다시 함. 옛 DB는 그대로
롤백 가능 여부: 옛 DB가 남아 있어 다시 옮길 수 있음. AI 모델 파일과 내려받기 토큰은 되돌리지 못함
검증 방법: DiaryDataTest(에뮬레이터), OldBackupTest(단위)
```

옮기지 않는 것: 기운(`energy`) 점수, 인식 신뢰도, 물체별 개수·위치.

## 지우기

사진을 지우면 DB의 줄, 태그, 앱 안의 사진·오디오 파일을 지우고, 남겨 둔 옛 DB에 같은 기록이 있으면 그것도 지웁니다. 갤러리의 원본은 건드리지 않습니다.
