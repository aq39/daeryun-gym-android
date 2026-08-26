# 대륜 헬스장 Android v76 - build fix

- versionCode: 76
- versionName: 1.0.11-v76
- GitHub Actions artifact: `daeryun-gym-v76-apk`

## Build fix
v76에서 자동 업데이트 기능을 추가하면서 `MainActivity` 안에 `onResume()` 메서드가 2개 생겨 Java 컴파일이 실패했습니다.
두 `onResume()`의 역할을 하나의 메서드로 합쳤습니다.

하나의 `onResume()`에서 모두 처리합니다.
1. 앱 설정에서 마이크 권한을 허용하고 돌아왔을 때 음성인식을 이어서 시작
2. 강제 업데이트 대상 사용자가 설치하지 않고 앱으로 돌아왔을 때 업데이트 팝업을 다시 표시

기능/버전 번호는 그대로 v76입니다.


## build-fix 2
- `BuildConfig.VERSION_CODE` 참조를 제거했습니다.
- 설치된 앱 버전코드는 `PackageManager`에서 직접 읽도록 변경했습니다.
- AGP 설정에 따라 BuildConfig가 생성되지 않는 환경에서도 컴파일되도록 수정했습니다.
