# 대륜 헬스장 Android v63

- production URL: https://daeryun-gym-live.vercel.app
- portrait orientation fixed
- Android 13+ predictive/system Back is explicitly intercepted with OnBackInvokedDispatcher
- Android 12 and below use the legacy onBackPressed fallback
- Back behavior: open popup -> close popup, record/detail -> previous app screen, Home map -> native 종료하시겠습니까? dialog
- exit dialog buttons: 취소 / 종료하기
- top status/cutout inset kept; no extra bottom WebView inset
- GitHub Actions artifact: daeryun-gym-v63-apk.zip
