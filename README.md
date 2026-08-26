# 대륜 헬스장 Android v74

- WebView: https://daeryun-gym-live.vercel.app
- versionCode: 74
- versionName: 1.0.9-v74
- GitHub Actions artifact: `daeryun-gym-v74-apk`

## v74 changes
- 실시간 운동 종료 확인 팝업을 화면 중앙에 표시.
- 음성기록 버튼을 누르고 마이크 권한이 없으면 네이티브 `마이크 권한` 안내 팝업을 반드시 표시.
- `권한 허용` 버튼을 누르면 Android `RECORD_AUDIO` 런타임 권한 요청을 직접 실행.
- Android가 과거의 영구 거부 상태 때문에 시스템 권한창을 표시하지 못하는 경우 `설정 열기` 안내로 즉시 전환.
- 권한 허용 후 원래 눌렀던 음성기록을 자동 시작.
- WebView 오디오 권한 요청이 동시에 와도 native voice start 상태가 지워지지 않도록 보강.
- v63 predictive Back, portrait lock, top safe inset 유지.
