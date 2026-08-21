# 대륜 헬스장 Android APK 프로젝트 (v42)

이 프로젝트는 현재 운영 중인 대륜 헬스장 웹앱을 Android WebView 앱으로 감싼 테스트용 APK 프로젝트입니다.

## 동작 방식
- 앱 이름: 대륜 헬스장
- 패키지명: `com.daeryunens.gym`
- 시작 주소: `https://daeryun-gym-live.vercel.app`
- 웹앱의 Supabase 공유 데이터 그대로 사용
- WebView의 localStorage를 사용하므로 각 휴대폰에서 마지막 루틴 사용자 선택값도 유지
- Vercel에 새 버전을 배포하면 APK를 다시 만들지 않아도 앱에서 새 웹 버전이 표시됨

## 가장 쉬운 APK 빌드 방법: GitHub Actions
1. 이 폴더 전체를 GitHub 저장소에 올립니다.
2. 저장소의 `Actions` 탭을 엽니다.
3. `Build Android APK` 워크플로를 실행합니다.
4. 완료 후 `Artifacts`의 `daeryun-gym-v42-apk`를 내려받습니다.
5. 압축 안의 `daeryun-gym-v42-debug.apk`를 휴대폰에 설치합니다.

## Android Studio로 빌드
Android Studio에서 이 폴더를 열고 `Build > Build APK(s)`를 실행해도 됩니다.

## Google Play 등록 전
현재 APK는 테스트용 debug 서명입니다. Google Play에는 release AAB와 별도의 영구 서명키를 사용해야 합니다.
패키지명도 Play 최초 등록 전에 최종 확정하는 것이 좋습니다.
