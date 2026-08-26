package com.daeryunens.gym;

import android.app.Activity;
import android.app.AlertDialog;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.provider.Settings;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.util.ArrayList;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String START_URL = "https://daeryun-gym-live.vercel.app";
    private static final String UPDATE_INFO_URL = START_URL + "/version.json";
    private WebView webView;
    private FrameLayout root;
    private OnBackInvokedCallback backInvokedCallback;
    private boolean backHandling = false;
    private static final int REQUEST_RECORD_AUDIO = 7101;
    private SpeechRecognizer speechRecognizer;
    private boolean pendingVoiceStart = false;
    private boolean waitingForSettingsPermission = false;
    private boolean microphonePermissionDialogShowing = false;
    private boolean requestingRecordAudioPermission = false;
    private PermissionRequest pendingWebAudioPermissionRequest;
    private boolean updateDialogShowing = false;
    private boolean mandatoryUpdateRequired = false;
    private String mandatoryUpdateVersionName = "";
    private String mandatoryUpdateApkUrl = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(Color.WHITE);
        getWindow().setNavigationBarColor(Color.WHITE);

        int uiFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            uiFlags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(uiFlags);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.WHITE);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.WHITE);
        FrameLayout.LayoutParams webParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        root.addView(webView, webParams);
        setContentView(root);

        // Android 15+ can lay app content underneath the system bars.
        // Keep only the TOP inset so the web header starts below the
        // camera/status bar. Do NOT add the navigation-bar inset as a WebView
        // bottom margin: that created a second empty band below the app's own
        // bottom navigation. Let the WebView extend to the physical bottom so
        // the app navigation sits naturally next to the Android navigation bar.
        root.setOnApplyWindowInsetsListener((v, windowInsets) -> {
            int left;
            int top;
            int right;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = windowInsets.getInsets(WindowInsets.Type.systemBars());
                left = bars.left;
                top = bars.top;
                right = bars.right;
            } else {
                left = windowInsets.getSystemWindowInsetLeft();
                top = windowInsets.getSystemWindowInsetTop();
                right = windowInsets.getSystemWindowInsetRight();
            }

            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) webView.getLayoutParams();
            if (lp.leftMargin != left || lp.topMargin != top ||
                    lp.rightMargin != right || lp.bottomMargin != 0) {
                lp.setMargins(left, top, right, 0);
                webView.setLayoutParams(lp);
            }
            return windowInsets;
        });
        root.requestApplyInsets();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setMediaPlaybackRequiresUserGesture(true);

        // v71 hybrid voice input. The web app calls AndroidVoice on Android,
        // while iPhone/Safari uses the browser speech-recognition fallback.
        webView.addJavascriptInterface(new VoiceBridge(), "AndroidVoice");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean wantsAudio = false;
                    for (String resource : request.getResources()) {
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                            wantsAudio = true;
                            break;
                        }
                    }

                    if (!wantsAudio) {
                        request.deny();
                        return;
                    }

                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        pendingWebAudioPermissionRequest = request;
                        requestMicrophonePermission(false);
                    }
                });
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (pendingWebAudioPermissionRequest == request) {
                    pendingWebAudioPermissionRequest = null;
                }
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost();
                if (host != null && host.equalsIgnoreCase("daeryun-gym-live.vercel.app")) {
                    return false;
                }
                Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                startActivity(intent);
                return true;
            }
        });

        if (savedInstanceState == null) {
            webView.loadUrl(START_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }

        // Android 13+ uses the predictive-back dispatcher. Register explicitly so
        // system Back never falls through to the default Activity finish behavior.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback = this::handleSystemBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    backInvokedCallback
            );
        }

        // v75: check the Vercel-hosted latest-version descriptor once per app launch.
        // This enables v75 and later APKs to notify users when a newer native APK exists.
        checkForAppUpdate();
    }

    private long getInstalledVersionCode() {
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return info.getLongVersionCode();
            }
            //noinspection deprecation
            return info.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0L;
        }
    }

    private void checkForAppUpdate() {
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(UPDATE_INFO_URL + "?t=" + System.currentTimeMillis());
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(3500);
                connection.setReadTimeout(3500);
                connection.setUseCaches(false);
                connection.setRequestProperty("Cache-Control", "no-cache");
                connection.setRequestProperty("Pragma", "no-cache");

                int responseCode = connection.getResponseCode();
                if (responseCode < 200 || responseCode >= 300) return;

                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }

                JSONObject info = new JSONObject(body.toString());
                int latestVersionCode = info.optInt("versionCode", 0);
                String latestVersionName = info.optString("versionName", "최신 버전");
                String apkUrl = info.optString(
                        "apkUrl",
                        START_URL + "/download/daeryun-gym.apk"
                );

                long currentVersionCode = getInstalledVersionCode();
                if ((long) latestVersionCode > currentVersionCode) {
                    mandatoryUpdateRequired = true;
                    mandatoryUpdateVersionName = latestVersionName;
                    mandatoryUpdateApkUrl = apkUrl;
                    runOnUiThread(() -> showAppUpdateDialog(
                            latestVersionName,
                            apkUrl
                    ));
                }
            } catch (Exception ignored) {
                // Update checks must never block normal app startup.
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }

    private void showAppUpdateDialog(String latestVersionName, String apkUrl) {
        if (isFinishing() || updateDialogShowing) return;
        updateDialogShowing = true;

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("새 버전이 있습니다")
                .setMessage(latestVersionName + " 버전으로 업데이트해야 앱을 사용할 수 있습니다.\n\n업데이트를 눌러 최신 버전을 설치해주세요.")
                .setPositiveButton("업데이트", null)
                .create();

        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    // Keep this dialog visible. If the user returns without installing
                    // the newer APK, the old version remains blocked.
                } catch (Exception e) {
                    new AlertDialog.Builder(this)
                            .setTitle("업데이트")
                            .setMessage("업데이트 페이지를 열지 못했습니다. 인터넷 연결을 확인한 뒤 다시 시도해주세요.")
                            .setCancelable(false)
                            .setPositiveButton("확인", null)
                            .show();
                }
            });
        });

        dialog.setOnDismissListener(d -> {
            updateDialogShowing = false;
            if (mandatoryUpdateRequired && !isFinishing()) {
                if (root != null) {
                    root.postDelayed(() -> showAppUpdateDialog(
                            mandatoryUpdateVersionName,
                            mandatoryUpdateApkUrl
                    ), 120);
                }
            }
        });

        dialog.show();
    }

    private void sendVoiceJs(String functionName, String value) {
        if (webView == null) return;
        final String script = "window." + functionName + "&&window." + functionName + "(" + JSONObject.quote(value == null ? "" : value) + ")";
        runOnUiThread(() -> webView.evaluateJavascript(script, null));
    }

    private String speechErrorMessage(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO: return "마이크 입력 오류가 발생했습니다.";
            case SpeechRecognizer.ERROR_CLIENT: return "음성인식을 다시 시도해주세요.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "마이크 권한이 필요합니다.";
            case SpeechRecognizer.ERROR_NETWORK: return "음성인식 네트워크 오류가 발생했습니다.";
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "음성인식 연결 시간이 초과되었습니다.";
            case SpeechRecognizer.ERROR_NO_MATCH: return "음성을 인식하지 못했습니다. 다시 말해주세요.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "음성인식기가 사용 중입니다. 잠시 후 다시 눌러주세요.";
            case SpeechRecognizer.ERROR_SERVER: return "음성인식 서비스 오류가 발생했습니다.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "음성이 들리지 않았습니다.";
            default: return "음성인식 오류가 발생했습니다.";
        }
    }

    private void ensureSpeechRecognizer() {
        if (speechRecognizer != null) return;
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { sendVoiceJs("onNativeVoiceListening", ""); }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float rmsdB) { }
            @Override public void onBufferReceived(byte[] buffer) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onError(int error) { sendVoiceJs("onNativeVoiceError", speechErrorMessage(error)); }
            @Override public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String best = (matches != null && !matches.isEmpty()) ? matches.get(0) : "";
                if (best.isEmpty()) sendVoiceJs("onNativeVoiceError", "음성을 인식하지 못했습니다. 다시 말해주세요.");
                else sendVoiceJs("onNativeVoiceResult", best);
            }
            @Override public void onPartialResults(Bundle partialResults) {
                ArrayList<String> matches = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) sendVoiceJs("onNativeVoicePartial", matches.get(0));
            }
            @Override public void onEvent(int eventType, Bundle params) { }
        });
    }

    private void startNativeSpeech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            sendVoiceJs("onNativeVoiceError", "이 기기에서 음성인식 서비스를 사용할 수 없습니다.");
            return;
        }
        ensureSpeechRecognizer();
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        try {
            speechRecognizer.cancel();
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            sendVoiceJs("onNativeVoiceError", "음성인식을 시작하지 못했습니다.");
        }
    }

    private void grantPendingWebAudioPermissionIfPossible() {
        if (pendingWebAudioPermissionRequest == null) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            PermissionRequest request = pendingWebAudioPermissionRequest;
            pendingWebAudioPermissionRequest = null;
            request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        }
    }

    private void showMicrophonePermissionSettingsDialog() {
        new AlertDialog.Builder(this)
                .setTitle("마이크 권한 필요")
                .setMessage("Android가 마이크 권한 팝업을 더 이상 표시하지 않는 상태입니다. 음성기록을 사용하려면 앱 설정에서 '마이크' 권한을 허용해주세요.")
                .setNegativeButton("취소", (dialog, which) -> {
                    pendingVoiceStart = false;
                    waitingForSettingsPermission = false;
                    requestingRecordAudioPermission = false;
                    if (pendingWebAudioPermissionRequest != null) {
                        pendingWebAudioPermissionRequest.deny();
                        pendingWebAudioPermissionRequest = null;
                    }
                    sendVoiceJs("onNativeVoiceError", "마이크 권한이 필요합니다.");
                })
                .setPositiveButton("설정 열기", (dialog, which) -> {
                    waitingForSettingsPermission = true;
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                })
                .show();
    }

    private void launchRecordAudioPermissionRequest() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            requestingRecordAudioPermission = false;
            grantPendingWebAudioPermissionIfPossible();
            boolean shouldStart = pendingVoiceStart;
            pendingVoiceStart = false;
            if (shouldStart) startNativeSpeech();
            return;
        }

        if (requestingRecordAudioPermission) return;
        requestingRecordAudioPermission = true;

        try {
            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    REQUEST_RECORD_AUDIO
            );
        } catch (Exception e) {
            requestingRecordAudioPermission = false;
            showMicrophonePermissionSettingsDialog();
        }
    }

    private void showMicrophonePermissionRequestDialog() {
        if (microphonePermissionDialogShowing || isFinishing()) return;
        microphonePermissionDialogShowing = true;

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("마이크 권한")
                .setMessage("음성기록 기능을 사용하려면 마이크 권한이 필요합니다.\n\n'권한 허용'을 누르면 Android의 마이크 권한 선택창이 열립니다.")
                .setNegativeButton("취소", (d, which) -> {
                    microphonePermissionDialogShowing = false;
                    pendingVoiceStart = false;
                    if (pendingWebAudioPermissionRequest != null) {
                        pendingWebAudioPermissionRequest.deny();
                        pendingWebAudioPermissionRequest = null;
                    }
                    sendVoiceJs("onNativeVoiceError", "마이크 권한이 필요합니다.");
                })
                .setPositiveButton("권한 허용", (d, which) -> {
                    microphonePermissionDialogShowing = false;
                    // Give the first dialog a moment to fully dismiss before
                    // asking Android to display the runtime permission sheet.
                    if (root != null) {
                        root.postDelayed(this::launchRecordAudioPermissionRequest, 180);
                    } else {
                        launchRecordAudioPermissionRequest();
                    }
                })
                .create();

        dialog.setOnCancelListener(d -> {
            microphonePermissionDialogShowing = false;
            pendingVoiceStart = false;
        });
        dialog.show();
    }

    private void requestMicrophonePermission(boolean startVoiceAfterGrant) {
        // Never let a secondary WebView permission request erase a pending
        // native voice start request.
        pendingVoiceStart = pendingVoiceStart || startVoiceAfterGrant;

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            grantPendingWebAudioPermissionIfPossible();
            boolean shouldStart = pendingVoiceStart;
            pendingVoiceStart = false;
            waitingForSettingsPermission = false;
            requestingRecordAudioPermission = false;
            if (shouldStart) startNativeSpeech();
            return;
        }

        // Always show a visible native explanation first. Its "권한 허용"
        // button triggers Android's real RECORD_AUDIO runtime permission dialog.
        showMicrophonePermissionRequestDialog();
    }

    private final class VoiceBridge {
        @JavascriptInterface
        public void startListening() {
            runOnUiThread(() -> requestMicrophonePermission(true));
        }

        @JavascriptInterface
        public void stopListening() {
            runOnUiThread(() -> {
                if (speechRecognizer != null) speechRecognizer.cancel();
            });
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO) {
            requestingRecordAudioPermission = false;
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                grantPendingWebAudioPermissionIfPossible();
                boolean shouldStart = pendingVoiceStart;
                pendingVoiceStart = false;
                waitingForSettingsPermission = false;
                if (shouldStart) startNativeSpeech();
            } else {
                // When Android has remembered a previous permanent denial,
                // requestPermissions can return without showing the system UI.
                // The settings dialog guarantees the user still has a path
                // to actually grant microphone access.
                showMicrophonePermissionSettingsDialog();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        // v74 microphone-permission return path.
        if (waitingForSettingsPermission &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)) {
            waitingForSettingsPermission = false;
            grantPendingWebAudioPermissionIfPossible();
            boolean shouldStart = pendingVoiceStart;
            pendingVoiceStart = false;
            if (shouldStart) startNativeSpeech();
        }

        // v76 mandatory-update return path.
        // If the user came back without installing the newer APK, keep the app blocked.
        if (mandatoryUpdateRequired && !updateDialogShowing) {
            showAppUpdateDialog(
                    mandatoryUpdateVersionName,
                    mandatoryUpdateApkUrl
            );
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    private void showExitDialog() {
        new AlertDialog.Builder(this)
                .setMessage("종료하시겠습니까?")
                .setNegativeButton("취소", null)
                .setPositiveButton("종료하기", (dialog, which) -> finishAndRemoveTask())
                .show();
    }

    private void handleSystemBack() {
        if (backHandling) {
            return;
        }
        backHandling = true;

        if (webView == null) {
            backHandling = false;
            showExitDialog();
            return;
        }

        // Ask the web app to close an open sheet/modal or move one logical
        // screen backward. The Home map returns "home", which triggers the
        // native exit confirmation instead of closing the Activity immediately.
        String backScript =
                "(function(){try{" +
                "if(window.handleAndroidBack)return window.handleAndroidBack();" +
                "if(typeof R!=='undefined'&&typeof H==='function'){" +
                "var ms=document.querySelectorAll('.m.on');if(ms.length){ms[ms.length-1].classList.remove('on');return 'handled';}" +
                "if(R.s==='recS'){R.x=null;H('eqS');return 'handled';}" +
                "if(R.s==='eqS'){R.e=R.x=null;H('mapS');return 'handled';}" +
                "if(R.s==='hisS'){if(R.h){R.h=null;H('hisS');}else{H('mapS');}return 'handled';}" +
                "if(R.s==='statS'){H('mapS');return 'handled';}" +
                "if(R.s!=='mapS'){H('mapS');return 'handled';}" +
                "}" +
                "return 'home';" +
                "}catch(e){return 'home';}})()";

        webView.evaluateJavascript(
                backScript,
                value -> {
                    backHandling = false;
                    if (value == null || "\"home\"".equals(value) || "null".equals(value)) {
                        showExitDialog();
                    }
                }
        );
    }

    @Override
    public void onBackPressed() {
        // Fallback for Android 12 and below, and for any device that still
        // routes Back through the legacy Activity callback.
        handleSystemBack();
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backInvokedCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backInvokedCallback);
            backInvokedCallback = null;
        }
        if (speechRecognizer != null) {
            speechRecognizer.cancel();
            speechRecognizer.destroy();
            speechRecognizer = null;
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
