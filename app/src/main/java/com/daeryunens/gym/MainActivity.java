package com.daeryunens.gym;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private static final String START_URL = "https://daeryun-gym-live.vercel.app";
    private WebView webView;
    private FrameLayout root;
    private OnBackInvokedCallback backInvokedCallback;
    private boolean backHandling = false;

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

        webView.setWebChromeClient(new WebChromeClient());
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
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
