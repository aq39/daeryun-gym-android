# 대륜 헬스장 Android v72

- WebView: https://daeryun-gym-live.vercel.app
- Android native SpeechRecognizer bridge added (`AndroidVoice`)
- RECORD_AUDIO runtime permission included
- Korean voice commands are passed to the web app for gym-specific parsing
- Android 13+ predictive Back handling from v63 preserved
- Portrait lock and top system-bar inset behavior preserved
- versionCode: 71
- versionName: 1.0.6-v72
- GitHub Actions artifact: `daeryun-gym-v72-apk`

## Voice examples
- `60키로 10회`
- `2세트 65키로 8회`
- `저장` / `전체 저장`
- `다음` / `이전`
- Bodyweight exercise: `15회`

The first voice use asks for microphone permission.

## v72 final UI
- Web UI target: v72 UI preview 3
- Red filled circular microphone button with white mic icon, slightly left/down beside current exercise title
- Live workout Back opens confirmation: "운동을 종료하시겠습니까?" / 취소 / 종료
- Native Android voice recognition from v71 remains enabled


## v73 changes
- Live workout exit confirmation sheet is lifted above the bottom navigation/system bar in the web UI.
- Voice button now requests Android RECORD_AUDIO permission directly.
- If the runtime permission dialog cannot be shown because permission was previously denied, the app offers an explicit Settings button.
- WebView audio capture permission is handled by WebChromeClient as a fallback.
