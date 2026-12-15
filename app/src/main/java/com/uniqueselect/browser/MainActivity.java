package com.uniqueselect.browser;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private static final String REPO_URL = "https://github.com/uniqueselect/Browser";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    private static final int BG_DARK = Color.rgb(12, 15, 20);
    private static final int CARD_DARK = Color.rgb(20, 24, 34);
    private static final int SURFACE_DARK = Color.rgb(16, 20, 29);
    private static final int BORDER_DARK = Color.rgb(35, 42, 59);
    private static final int TEXT_PRIMARY = Color.rgb(243, 244, 246);
    private static final int TEXT_MUTED = Color.rgb(156, 163, 175);
    private static final int TEXT_DIM = Color.rgb(107, 114, 128);
    private static final int PRIVATE_PURPLE = Color.rgb(192, 132, 252);

    private static final int REQ_FILE_CHOOSER = 7101;
    private static final int REQ_STORAGE_DOWNLOAD = 7102;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final BrowserBridge bridge = new BrowserBridge();
    private final List<BrowserTab> tabs = new ArrayList<>();
    private final AtomicInteger nextTabId = new AtomicInteger(1);

    private FrameLayout rootContainer;
    private WebView uiWebView;
    private LinearLayout browserShell;
    private FrameLayout tabHostContainer;
    private FrameLayout fullscreenContainer;
    private FrameLayout toolsOverlay;
    private final Paint blueFilterPaint = new Paint();

    // Webpage mode top info strip (zero top buttons)
    private ImageView topLockIcon;
    private TextView topHostText;
    private TextView topShieldPill;
    private TextView topModeBadge;
    private View progressFill;
    private View progressTrack;

    // Webpage mode bottom dock (thumb-reachable)
    private LinearLayout findBar;
    private EditText findInput;
    private LinearLayout omniboxCard;
    private View omniboxDot;
    private EditText omniboxInput;
    private ImageView btnPageBookmark;
    private ImageView btnPageReload;

    private LinearLayout navBtnBack;
    private ImageView navIconBack;
    private TextView navLabelBack;
    private LinearLayout navBtnForward;
    private ImageView navIconForward;
    private TextView navLabelForward;
    private LinearLayout navBtnHome;
    private ImageView navIconHome;
    private LinearLayout navBtnTabs;
    private TextView navTabsCount;
    private LinearLayout navBtnTools;
    private ImageView navIconTools;

    // Tools sheet views
    private TextView toolsPageTitle;
    private TextView toolsPageUrl;
    private TextView toolsDesktopState;
    private TextView toolsShieldState;
    private TextView toolsNightState;
    private TextView toolsBlueState;
    private SeekBar toolsBlueSeek;

    private int activeTabId = -1;
    private boolean inWebpageMode = false;
    private boolean pageReady = false;
    private volatile boolean modalOpen = false;
    private boolean returnToPageAfterModal = false;
    private int accentColor = Color.rgb(129, 140, 248);

    // Fullscreen video & file chooser & download fallback state
    private View customVideoView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private ValueCallback<Uri[]> filePathCallback;
    private String pendingDlUrl, pendingDlAgent, pendingDlDisposition, pendingDlMime;

    private static final class BrowserTab {
        int id;
        WebView webView;
        volatile String url = "";
        String title = "New Tab";
        boolean isPrivate;
        boolean isLoading;
        int progress;
        int blockedOnPage;
        String originalUa;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        accentColor = parseColorSafe(BrowserStore.getThemeColor(this), Color.rgb(129, 140, 248));

        setBars(BG_DARK);
        getWindow().setBackgroundDrawable(new ColorDrawable(BG_DARK));

        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(BG_DARK);

        buildUiWebView();
        buildBrowserShell();
        buildToolsOverlay();

        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);

        rootContainer.addView(uiWebView, matchParent());
        rootContainer.addView(browserShell, matchParent());
        rootContainer.addView(toolsOverlay, matchParent());
        rootContainer.addView(fullscreenContainer, matchParent());

        setContentView(rootContainer);
        applySystemBarInsets();
        applyNativeAccentTheme();
        applyBlueLightOverlay();

        uiWebView.loadUrl("file:///android_asset/webroot/index.html");
        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        Uri data = intent.getData();
        if (Intent.ACTION_VIEW.equals(action) && data != null) {
            String url = data.toString();
            if (url.startsWith("http://") || url.startsWith("https://")) {
                openUrlInTab(url, true, false);
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void buildUiWebView() {
        uiWebView = new WebView(this);
        uiWebView.setBackgroundColor(BG_DARK);
        uiWebView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings s = uiWebView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);

        uiWebView.addJavascriptInterface(bridge, "AndroidBrowser");
        uiWebView.setWebChromeClient(new WebChromeClient());
        uiWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                String theme = BrowserStore.getThemeColor(MainActivity.this);
                String initial = bridge.getInitialState();
                String js = "if(window.nativeReady) nativeReady("
                        + JSONObject.quote(theme) + ","
                        + safeJsonArg(initial) + ");";
                evaluateJs(uiWebView, js);
            }
        });
    }

    private void buildBrowserShell() {
        browserShell = new LinearLayout(this);
        browserShell.setOrientation(LinearLayout.VERTICAL);
        browserShell.setBackgroundColor(BG_DARK);
        browserShell.setVisibility(View.GONE);

        // 1. Ultra-compact top info strip (ZERO buttons at top)
        LinearLayout topStrip = new LinearLayout(this);
        topStrip.setOrientation(LinearLayout.HORIZONTAL);
        topStrip.setGravity(Gravity.CENTER_VERTICAL);
        topStrip.setBackgroundColor(CARD_DARK);
        topStrip.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(28));
        browserShell.addView(topStrip, topLp);

        topLockIcon = new ImageView(this);
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(dp(14), dp(14));
        lockLp.rightMargin = dp(6);
        topStrip.addView(topLockIcon, lockLp);

        topHostText = new TextView(this);
        topHostText.setTextColor(TEXT_PRIMARY);
        topHostText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        topHostText.setTypeface(null, Typeface.BOLD);
        topHostText.setSingleLine(true);
        topHostText.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topStrip.addView(topHostText, hostLp);

        topShieldPill = new TextView(this);
        topShieldPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        topShieldPill.setTypeface(null, Typeface.BOLD);
        topShieldPill.setPadding(dp(6), dp(1), dp(6), dp(1));
        LinearLayout.LayoutParams shieldLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shieldLp.leftMargin = dp(6);
        topStrip.addView(topShieldPill, shieldLp);

        topModeBadge = new TextView(this);
        topModeBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        topModeBadge.setTypeface(null, Typeface.BOLD);
        topModeBadge.setPadding(dp(6), dp(1), dp(6), dp(1));
        topModeBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modeLp.leftMargin = dp(5);
        topStrip.addView(topModeBadge, modeLp);

        // 2dp Progress bar
        progressTrack = new FrameLayout(this);
        progressTrack.setBackgroundColor(BORDER_DARK);
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2));
        browserShell.addView(progressTrack, trackLp);

        progressFill = new View(this);
        progressFill.setBackgroundColor(accentColor);
        progressFill.setVisibility(View.INVISIBLE);
        ((FrameLayout) progressTrack).addView(progressFill, new FrameLayout.LayoutParams(0, dp(2)));

        // 2. Active WebView container
        tabHostContainer = new FrameLayout(this);
        tabHostContainer.setBackgroundColor(BG_DARK);
        LinearLayout.LayoutParams hostContainerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        browserShell.addView(tabHostContainer, hostContainerLp);

        // 3. Bottom Find-in-page bar (hidden unless activated)
        buildFindBar();
        browserShell.addView(findBar);

        // 4. Bottom Thumb-Reach Browser Dock
        LinearLayout bottomDock = new LinearLayout(this);
        bottomDock.setOrientation(LinearLayout.VERTICAL);
        bottomDock.setBackgroundColor(BG_DARK);
        bottomDock.setPadding(dp(8), dp(6), dp(8), dp(6));

        View topHairline = new View(this);
        topHairline.setBackgroundColor(BORDER_DARK);
        browserShell.addView(topHairline, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        browserShell.addView(bottomDock, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Row 1: Thumb-Reach Omnibox Card
        omniboxCard = new LinearLayout(this);
        omniboxCard.setOrientation(LinearLayout.HORIZONTAL);
        omniboxCard.setGravity(Gravity.CENTER_VERTICAL);
        omniboxCard.setPadding(dp(10), 0, dp(4), 0);
        LinearLayout.LayoutParams omniLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        omniLp.bottomMargin = dp(7);
        bottomDock.addView(omniboxCard, omniLp);

        omniboxDot = new View(this);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.rightMargin = dp(8);
        omniboxCard.addView(omniboxDot, dotLp);

        omniboxInput = new EditText(this);
        omniboxInput.setBackground(null);
        omniboxInput.setTextColor(TEXT_PRIMARY);
        omniboxInput.setHintTextColor(TEXT_DIM);
        omniboxInput.setHint("Search or enter URL");
        omniboxInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        omniboxInput.setSingleLine(true);
        omniboxInput.setSelectAllOnFocus(true);
        omniboxInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        omniboxInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        omniboxInput.setPadding(0, dp(4), dp(4), dp(4));
        omniboxInput.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                styleOmniboxCard(hasFocus);
                BrowserTab t = getActiveTab();
                if (hasFocus && t != null && !TextUtils.isEmpty(t.url)) {
                    omniboxInput.setText(t.url);
                    omniboxInput.selectAll();
                } else if (!hasFocus && t != null) {
                    updateOmniboxText(t);
                }
            }
        });
        omniboxInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    submitOmnibox();
                    return true;
                }
                return false;
            }
        });
        omniboxCard.addView(omniboxInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnPageBookmark = new ImageView(this);
        btnPageBookmark.setScaleType(ImageView.ScaleType.CENTER);
        btnPageBookmark.setContentDescription("Bookmark page");
        btnPageBookmark.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab t = getActiveTab();
                if (t == null || TextUtils.isEmpty(t.url)) return;
                boolean added = BrowserStore.toggleBookmark(MainActivity.this, t.title, t.url, false);
                refreshLiveChrome();
                Toast.makeText(MainActivity.this,
                        added ? "Saved to Bookmarks" : "Removed from Bookmarks",
                        Toast.LENGTH_SHORT).show();
            }
        });
        omniboxCard.addView(btnPageBookmark, new LinearLayout.LayoutParams(dp(38), dp(38)));

        btnPageReload = new ImageView(this);
        btnPageReload.setScaleType(ImageView.ScaleType.CENTER);
        btnPageReload.setContentDescription("Reload or stop");
        btnPageReload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab t = getActiveTab();
                if (t == null) return;
                if (t.isLoading) {
                    t.webView.stopLoading();
                } else {
                    t.webView.reload();
                }
            }
        });
        omniboxCard.addView(btnPageReload, new LinearLayout.LayoutParams(dp(38), dp(38)));

        // Row 2: Well-spaced Bottom Navigation Bar (5 balanced buttons)
        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomDock.addView(navRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        navBtnBack = createNavButton(true);
        navIconBack = (ImageView) navBtnBack.getChildAt(0);
        navLabelBack = (TextView) navBtnBack.getChildAt(1);
        navLabelBack.setText("Back");
        navBtnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab t = getActiveTab();
                if (t != null && t.webView.canGoBack()) {
                    t.webView.goBack();
                } else {
                    showHub("tab-home");
                }
            }
        });
        navRow.addView(navBtnBack);

        navBtnForward = createNavButton(true);
        navIconForward = (ImageView) navBtnForward.getChildAt(0);
        navLabelForward = (TextView) navBtnForward.getChildAt(1);
        navLabelForward.setText("Fwd");
        navBtnForward.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab t = getActiveTab();
                if (t != null && t.webView.canGoForward()) {
                    t.webView.goForward();
                }
            }
        });
        navRow.addView(navBtnForward);

        navBtnHome = createNavButton(true);
        navIconHome = (ImageView) navBtnHome.getChildAt(0);
        ((TextView) navBtnHome.getChildAt(1)).setText("Home");
        navBtnHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHub("tab-home");
            }
        });
        navRow.addView(navBtnHome);

        // Tabs button with numeric pill badge
        navBtnTabs = new LinearLayout(this);
        navBtnTabs.setOrientation(LinearLayout.VERTICAL);
        navBtnTabs.setGravity(Gravity.CENTER);
        navBtnTabs.setBackground(makeCardBg(CARD_DARK, BORDER_DARK, dp(10)));
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        tabsLp.rightMargin = dp(8);
        navBtnTabs.setLayoutParams(tabsLp);

        navTabsCount = new TextView(this);
        navTabsCount.setText("1");
        navTabsCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        navTabsCount.setTypeface(null, Typeface.BOLD);
        navTabsCount.setGravity(Gravity.CENTER);
        navTabsCount.setTextColor(accentColor);
        navTabsCount.setBackground(makeCardBg(SURFACE_DARK, accentColor, dp(5)));
        navBtnTabs.addView(navTabsCount, new LinearLayout.LayoutParams(dp(20), dp(18)));

        TextView tabsLbl = new TextView(this);
        tabsLbl.setText("Tabs");
        tabsLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tabsLbl.setTypeface(null, Typeface.BOLD);
        tabsLbl.setTextColor(TEXT_MUTED);
        tabsLbl.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lblLp.topMargin = dp(2);
        navBtnTabs.addView(tabsLbl, lblLp);

        navBtnTabs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BrowserTab t = getActiveTab();
                showHub((t != null && t.isPrivate) ? "tab-tabs:private" : "tab-tabs:tabs");
            }
        });
        navRow.addView(navBtnTabs);

        navBtnTools = createNavButton(false);
        navIconTools = (ImageView) navBtnTools.getChildAt(0);
        ((TextView) navBtnTools.getChildAt(1)).setText("Tools");
        navBtnTools.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openToolsSheet();
            }
        });
        navRow.addView(navBtnTools);
    }

    private LinearLayout createNavButton(boolean rightMargin) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(makeCardBg(CARD_DARK, BORDER_DARK, dp(10)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (rightMargin) lp.rightMargin = dp(8);
        box.setLayoutParams(lp);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        box.addView(icon, new LinearLayout.LayoutParams(dp(18), dp(18)));

        TextView label = new TextView(this);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        label.setTypeface(null, Typeface.BOLD);
        label.setTextColor(TEXT_MUTED);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lblLp.topMargin = dp(2);
        box.addView(label, lblLp);
        return box;
    }

    private void buildFindBar() {
        findBar = new LinearLayout(this);
        findBar.setOrientation(LinearLayout.HORIZONTAL);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setBackgroundColor(CARD_DARK);
        findBar.setPadding(dp(10), dp(6), dp(8), dp(6));
        findBar.setVisibility(View.GONE);

        findInput = new EditText(this);
        findInput.setBackground(makeCardBg(SURFACE_DARK, BORDER_DARK, dp(8)));
        findInput.setTextColor(TEXT_PRIMARY);
        findInput.setHintTextColor(TEXT_DIM);
        findInput.setHint("Find in page...");
        findInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        findInput.setSingleLine(true);
        findInput.setPadding(dp(10), dp(6), dp(10), dp(6));
        findInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                BrowserTab t = getActiveTab();
                if (t != null) t.webView.findAllAsync(s.toString());
            }
        });
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        inLp.rightMargin = dp(6);
        findBar.addView(findInput, inLp);

        findBar.addView(makeSmallBarButton("▲", new View.OnClickListener() {
            @Override public void onClick(View v) {
                BrowserTab t = getActiveTab();
                if (t != null) t.webView.findNext(false);
            }
        }));
        findBar.addView(makeSmallBarButton("▼", new View.OnClickListener() {
            @Override public void onClick(View v) {
                BrowserTab t = getActiveTab();
                if (t != null) t.webView.findNext(true);
            }
        }));
        findBar.addView(makeSmallBarButton("×", new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeFindBar();
            }
        }));
    }

    private Button makeSmallBarButton(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(TEXT_PRIMARY);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(null, Typeface.BOLD);
        b.setAllCaps(false);
        b.setPadding(0, 0, 0, 0);
        b.setBackground(makeCardBg(SURFACE_DARK, BORDER_DARK, dp(8)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(36));
        lp.leftMargin = dp(4);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    private void buildToolsOverlay() {
        toolsOverlay = new FrameLayout(this);
        toolsOverlay.setBackgroundColor(Color.argb(196, 4, 7, 12));
        toolsOverlay.setVisibility(View.GONE);
        toolsOverlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
            }
        });

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(makeCardBg(CARD_DARK, Color.rgb(59, 70, 97), dp(14)));
        sheet.setPadding(dp(13), dp(13), dp(13), dp(13));
        sheet.setClickable(true);
        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        sheetLp.setMargins(dp(10), dp(10), dp(10), dp(10));
        toolsOverlay.addView(sheet, sheetLp);

        // Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(10);
        sheet.addView(hdr, hdrLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        toolsPageTitle = new TextView(this);
        toolsPageTitle.setTextColor(TEXT_PRIMARY);
        toolsPageTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        toolsPageTitle.setTypeface(null, Typeface.BOLD);
        toolsPageTitle.setSingleLine(true);
        toolsPageTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(toolsPageTitle);

        toolsPageUrl = new TextView(this);
        toolsPageUrl.setTextColor(TEXT_DIM);
        toolsPageUrl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        toolsPageUrl.setSingleLine(true);
        toolsPageUrl.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(toolsPageUrl);

        Button btnClose = makeSmallBarButton("×", new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
            }
        });
        hdr.addView(btnClose);

        // 2x2 Quick Toggle Tiles
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.bottomMargin = dp(8);
        sheet.addView(row1, r1Lp);

        toolsDesktopState = addToolTile(row1, "Desktop Site", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean next = !BrowserStore.isDesktopMode(MainActivity.this);
                BrowserStore.savePreference(MainActivity.this, "desktopMode", next);
                applySettingsToAllTabs();
                BrowserTab t = getActiveTab();
                if (t != null) t.webView.reload();
                updateToolsSheetLabels();
                refreshLiveChrome();
            }
        });
        toolsShieldState = addToolTile(row1, "Tracker Shield", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean next = !BrowserStore.isAdShieldEnabled(MainActivity.this);
                BrowserStore.savePreference(MainActivity.this, "adShield", next);
                updateToolsSheetLabels();
                refreshLiveChrome();
                Toast.makeText(MainActivity.this,
                        next ? "Tracker Shield ON" : "Tracker Shield OFF",
                        Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.bottomMargin = dp(8);
        sheet.addView(row2, r2Lp);

        toolsNightState = addToolTile(row2, "Night Page", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean next = !BrowserStore.isNightPage(MainActivity.this);
                BrowserStore.savePreference(MainActivity.this, "nightPage", next);
                applyNightPageToActiveTab(next);
                updateToolsSheetLabels();
            }
        });
        toolsBlueState = addToolTile(row2, "Blue Light Filter", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean next = !BrowserStore.isBlueLightEnabled(MainActivity.this);
                BrowserStore.savePreference(MainActivity.this, "blueLight", next);
                applyBlueLightOverlay();
                updateToolsSheetLabels();
            }
        });

        // Blue Light Ratio Slider inside Tools Sheet
        LinearLayout blueSliderCard = new LinearLayout(this);
        blueSliderCard.setOrientation(LinearLayout.VERTICAL);
        blueSliderCard.setBackground(makeCardBg(SURFACE_DARK, BORDER_DARK, dp(10)));
        blueSliderCard.setPadding(dp(11), dp(7), dp(11), dp(7));
        LinearLayout.LayoutParams bsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bsLp.bottomMargin = dp(8);
        sheet.addView(blueSliderCard, bsLp);

        toolsBlueSeek = new SeekBar(this);
        toolsBlueSeek.setMax(75); // 10..85%
        toolsBlueSeek.setProgress(Math.max(0, BrowserStore.getBlueLightIntensity(this) - 10));
        toolsBlueSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int pct = 10 + progress;
                BrowserStore.savePreference(MainActivity.this, "blueIntensity", pct);
                if (!BrowserStore.isBlueLightEnabled(MainActivity.this)) {
                    BrowserStore.savePreference(MainActivity.this, "blueLight", true);
                }
                applyBlueLightOverlay();
                updateToolsSheetLabels();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        blueSliderCard.addView(toolsBlueSeek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Row 3: Page Actions (Find, Pin to Home, Share, Private)
        LinearLayout row3 = new LinearLayout(this);
        row3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r3Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        r3Lp.bottomMargin = dp(8);
        sheet.addView(row3, r3Lp);

        row3.addView(makeActionChip("Find", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
                openFindBar();
            }
        }));
        row3.addView(makeActionChip("Pin Site", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                BrowserTab t = getActiveTab();
                if (t != null && !TextUtils.isEmpty(t.url)) {
                    BrowserStore.addOrPinBookmark(MainActivity.this, t.title, t.url, true);
                    refreshLiveChrome();
                    Toast.makeText(MainActivity.this, "Pinned to Home Speed Dial", Toast.LENGTH_SHORT).show();
                }
                closeToolsSheet();
            }
        }));
        row3.addView(makeActionChip("Share", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
                shareActiveUrl();
            }
        }));
        row3.addView(makeActionChip("Private", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
                createBlankPrivateTab();
            }
        }));

        // Row 4: Hub Shortcuts (Downloads, Theme HEX, About & Support)
        LinearLayout row4 = new LinearLayout(this);
        row4.setOrientation(LinearLayout.HORIZONTAL);
        sheet.addView(row4, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        row4.addView(makeActionChip("Downloads", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
                returnToPageAfterModal = true;
                showHubModal("downloadsModal");
            }
        }));
        row4.addView(makeActionChip("Theme HEX", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
                returnToPageAfterModal = true;
                showHubModal("themeModal");
            }
        }));
        row4.addView(makeActionChip("About", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeToolsSheet();
                returnToPageAfterModal = true;
                showHubModal("aboutModal");
            }
        }));
    }

    private TextView addToolTile(LinearLayout row, String title, boolean rightMargin, View.OnClickListener listener) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(makeCardBg(SURFACE_DARK, BORDER_DARK, dp(10)));
        tile.setPadding(dp(11), dp(9), dp(11), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightMargin) lp.rightMargin = dp(8);
        tile.setLayoutParams(lp);
        tile.setOnClickListener(listener);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(TEXT_PRIMARY);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        titleTv.setTypeface(null, Typeface.BOLD);
        tile.addView(titleTv);

        TextView stateTv = new TextView(this);
        stateTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        stateTv.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(2);
        tile.addView(stateTv, sLp);

        row.addView(tile);
        return stateTv;
    }

    private void addStaticToolTile(LinearLayout row, String title, String sub, boolean rightMargin, View.OnClickListener listener) {
        TextView stateTv = addToolTile(row, title, rightMargin, listener);
        stateTv.setText(sub);
        stateTv.setTextColor(PRIVATE_PURPLE);
    }

    private Button makeActionChip(String label, boolean rightMargin, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(TEXT_PRIMARY);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTypeface(null, Typeface.BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(6), 0, dp(6), 0);
        b.setBackground(makeCardBg(SURFACE_DARK, BORDER_DARK, dp(9)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (rightMargin) lp.rightMargin = dp(8);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    private void openToolsSheet() {
        updateToolsSheetLabels();
        toolsOverlay.setVisibility(View.VISIBLE);
    }

    private void closeToolsSheet() {
        toolsOverlay.setVisibility(View.GONE);
    }

    private void updateToolsSheetLabels() {
        BrowserTab t = getActiveTab();
        if (t != null) {
            toolsPageTitle.setText(TextUtils.isEmpty(t.title) ? "Current Page" : t.title);
            toolsPageUrl.setText(TextUtils.isEmpty(t.url) ? "" : t.url);
        }
        boolean desk = BrowserStore.isDesktopMode(this);
        toolsDesktopState.setText(desk ? "ON · Desktop" : "OFF · Mobile");
        toolsDesktopState.setTextColor(desk ? accentColor : TEXT_DIM);

        boolean shield = BrowserStore.isAdShieldEnabled(this);
        int pageBlocked = t != null ? t.blockedOnPage : 0;
        toolsShieldState.setText(shield ? ("ON · " + pageBlocked + " blocked") : "OFF");
        toolsShieldState.setTextColor(shield ? accentColor : TEXT_DIM);

        boolean night = BrowserStore.isNightPage(this);
        toolsNightState.setText(night ? "ON · True Dark" : "OFF");
        toolsNightState.setTextColor(night ? accentColor : TEXT_DIM);

        boolean blue = BrowserStore.isBlueLightEnabled(this);
        int intensity = BrowserStore.getBlueLightIntensity(this);
        int kelvin = kelvinForPercent(intensity);
        toolsBlueState.setText(blue ? ("ON · " + intensity + "% (" + kelvin + "K)") : ("OFF · " + intensity + "%"));
        toolsBlueState.setTextColor(blue ? Color.rgb(251, 191, 36) : TEXT_DIM);
        if (toolsBlueSeek != null) {
            toolsBlueSeek.setProgress(Math.max(0, Math.min(75, intensity - 10)));
        }
    }

    private void openFindBar() {
        findBar.setVisibility(View.VISIBLE);
        findInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(findInput, InputMethodManager.SHOW_IMPLICIT);
    }

    private void closeFindBar() {
        findBar.setVisibility(View.GONE);
        findInput.setText("");
        BrowserTab t = getActiveTab();
        if (t != null) t.webView.clearMatches();
        hideKeyboard();
    }

    private void shareActiveUrl() {
        BrowserTab t = getActiveTab();
        if (t == null || TextUtils.isEmpty(t.url)) return;
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, t.title);
        share.putExtra(Intent.EXTRA_TEXT, t.url);
        try {
            startActivity(Intent.createChooser(share, "Share link"));
        } catch (Exception ignored) {}
    }

    private void createBlankPrivateTab() {
        BrowserTab tab = createTab(true);
        activeTabId = tab.id;
        showHub("tab-home");
        evaluateJs(uiWebView, "if(window.focusPrivateMode) focusPrivateMode();");
    }

    private void submitOmnibox() {
        String text = omniboxInput.getText().toString().trim();
        if (text.isEmpty()) return;
        hideKeyboard();
        omniboxInput.clearFocus();
        String resolved = BrowserStore.resolveInputToUrl(
                MainActivity.this,
                text,
                BrowserStore.getSearchEngine(this),
                BrowserStore.isHttpsOnly(this));
        BrowserTab t = getActiveTab();
        if (t == null) {
            openUrlInTab(resolved, true, false);
        } else {
            t.webView.loadUrl(resolved);
        }
    }

    private void openUrlInTab(String url, boolean newTab, boolean isPrivate) {
        BrowserTab target = getActiveTab();
        if (newTab || target == null || (isPrivate != target.isPrivate)) {
            target = createTab(isPrivate);
        }
        activeTabId = target.id;
        showWebpageMode(target);
        target.webView.loadUrl(url);
    }

    private BrowserTab createTab(boolean isPrivate) {
        BrowserTab tab = new BrowserTab();
        tab.id = nextTabId.getAndIncrement();
        tab.isPrivate = isPrivate;
        tab.title = isPrivate ? "Private Tab" : "New Tab";
        tab.webView = createTabWebView(tab);
        tabs.add(tab);
        tabHostContainer.addView(tab.webView, matchParent());
        return tab;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView createTabWebView(final BrowserTab tab) {
        final WebView wv = new WebView(this);
        wv.setBackgroundColor(Color.WHITE);
        wv.setVisibility(View.GONE);

        boolean night = BrowserStore.isNightPage(this);
        wv.setBackgroundColor(night ? Color.rgb(10, 12, 16) : Color.WHITE);
        WebSettings s = wv.getSettings();
        tab.originalUa = s.getUserAgentString();
        configureWebSettings(wv, tab);

        wv.setWebViewClient(Build.VERSION.SDK_INT >= 21
                ? new TabWebViewClient21(tab)
                : new BaseTabWebViewClient(tab));

        wv.setWebChromeClient(Build.VERSION.SDK_INT >= 21
                ? new ChromeClient21(tab)
                : new BaseChromeClient(tab));

        wv.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimetype, long contentLength) {
                startFileDownload(url, userAgent, contentDisposition, mimetype);
            }
        });

        return wv;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebSettings(WebView wv, BrowserTab tab) {
        boolean night = BrowserStore.isNightPage(this);
        wv.setBackgroundColor(night ? Color.rgb(10, 12, 16) : Color.WHITE);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(BrowserStore.isJsEnabled(this));
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(!tab.isPrivate);
        s.setSaveFormData(!tab.isPrivate);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setCacheMode(tab.isPrivate ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(BrowserStore.isDesktopMode(this) ? DESKTOP_UA : tab.originalUa);
        if (Build.VERSION.SDK_INT >= 17) {
            s.setMediaPlaybackRequiresUserGesture(false);
        }
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
    }

    private void applySettingsToAllTabs() {
        boolean night = BrowserStore.isNightPage(this);
        for (BrowserTab tab : tabs) {
            configureWebSettings(tab.webView, tab);
            applyNightCss(tab.webView, night);
        }
    }

    private void applyNightPageToActiveTab(boolean enable) {
        BrowserTab t = getActiveTab();
        if (t != null) applyNightCss(t.webView, enable);
    }

    private static int kelvinForPercent(int pct) {
        float t = Math.max(0f, Math.min(1f, (pct - 10) / 75f));
        return Math.round((5800f - t * 4200f) / 50f) * 50;
    }

    private static double clamp01(double v) {
        return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v);
    }

    private static ColorMatrixColorFilter buildKelvinColorFilter(int pct) {
        int kelvin = kelvinForPercent(pct);
        double temp = kelvin / 100.0;
        float r = 1.0f;
        float g = (float) clamp01((99.4708025861 * Math.log(temp) - 161.1195681661) / 255.0);
        float b = (temp <= 19.0)
                ? (float) clamp01(((temp - 14.0) / 5.0) * 0.10)
                : (float) clamp01((138.5177312231 * Math.log(temp - 10.0) - 305.0447927307) / 255.0);
        ColorMatrix cm = new ColorMatrix(new float[]{
                r, 0f, 0f, 0f, 0f,
                0f, g, 0f, 0f, 0f,
                0f, 0f, b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
        });
        return new ColorMatrixColorFilter(cm);
    }

    private void applyBlueLightOverlay() {
        if (rootContainer == null) return;
        boolean enabled = BrowserStore.isBlueLightEnabled(this);
        if (!enabled) {
            if (rootContainer.getLayerType() != View.LAYER_TYPE_NONE) {
                rootContainer.setLayerType(View.LAYER_TYPE_NONE, null);
            }
            return;
        }
        int intensity = BrowserStore.getBlueLightIntensity(this);
        blueFilterPaint.setColorFilter(buildKelvinColorFilter(intensity));
        if (rootContainer.getLayerType() != View.LAYER_TYPE_HARDWARE) {
            rootContainer.setLayerType(View.LAYER_TYPE_HARDWARE, blueFilterPaint);
        } else {
            rootContainer.setLayerPaint(blueFilterPaint);
        }
        rootContainer.invalidate();
    }

    private void applyNightCss(WebView wv, boolean enable) {
        wv.setBackgroundColor(enable ? Color.rgb(10, 12, 16) : Color.WHITE);
        String js = enable
                ? "(function(){"
                + "var old=document.getElementById('__us_night');if(old)return;"
                + "var bg='';try{bg=getComputedStyle(document.body||document.documentElement).backgroundColor||'';}catch(e){}"
                + "var m=bg.match(/rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)(?:,\\s*([\\d.]+))?\\)/);"
                + "var alreadyDark=false;"
                + "if(m){var a=(m[4]===undefined)?1:parseFloat(m[4]);"
                + "if(a>0.2){var lum=(0.2126*m[1]+0.7152*m[2]+0.0722*m[3])/255;if(lum<0.32)alreadyDark=true;}}"
                + "var s=document.createElement('style');s.id='__us_night';"
                + "if(alreadyDark){"
                + "s.textContent='html,body{background-color:#0b0e14!important;color-scheme:dark!important;}';"
                + "}else{"
                + "s.textContent='html{background-color:#ffffff!important;filter:invert(1) hue-rotate(180deg)!important;}"
                + "body{background-color:#ffffff!important;}"
                + "img,video,picture,canvas,iframe,[style*=\"background-image\"]{filter:invert(1) hue-rotate(180deg)!important;}';"
                + "}"
                + "(document.head||document.documentElement).appendChild(s);"
                + "})();"
                : "(function(){var s=document.getElementById('__us_night');if(s&&s.parentNode)s.parentNode.removeChild(s);})();";
        evaluateJs(wv, js);
    }

    private void onTrackerBlocked(final BrowserTab tab) {
        tab.blockedOnPage++;
        BrowserStore.incrementBlocked(this);
        uiHandler.post(new Runnable() {
            @Override
            public void run() {
                if (tab.id == activeTabId && inWebpageMode) {
                    topShieldPill.setText("SHIELD " + tab.blockedOnPage);
                }
            }
        });
    }

    private boolean handleNavigationUrl(WebView view, String url) {
        if (url == null) return false;
        if (url.startsWith("http://") && BrowserStore.isHttpsOnly(this) && !BrowserStore.isLocalUrl(url)) {
            view.loadUrl("https://" + url.substring(7));
            return true;
        }
        if (url.startsWith("http://") || url.startsWith("https://")
                || url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:")) {
            return false;
        }
        try {
            Intent intent = url.startsWith("intent://")
                    ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No app found for this link", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private void startFileDownload(String url, String userAgent, String disposition, String mime) {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingDlUrl = url;
            pendingDlAgent = userAgent;
            pendingDlDisposition = disposition;
            pendingDlMime = mime;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE_DOWNLOAD);
            return;
        }
        enqueueDownload(url, userAgent, disposition, mime);
    }

    private void enqueueDownload(String url, String userAgent, String disposition, String mime) {
        try {
            String filename = URLUtil.guessFileName(url, disposition, mime);
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (dm == null) {
                Toast.makeText(this, "Download service unavailable", Toast.LENGTH_SHORT).show();
                return;
            }
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            if (mime != null && !mime.isEmpty()) req.setMimeType(mime);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) req.addRequestHeader("Cookie", cookies);
            if (userAgent != null) req.addRequestHeader("User-Agent", userAgent);
            req.setTitle(filename);
            req.setDescription("Downloading via Browser");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            try {
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
            } catch (Exception fallback) {
                req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, filename);
            }
            dm.enqueue(req);
            BrowserStore.recordDownload(this, filename, url, mime);
            Toast.makeText(this, "Downloading " + filename, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Download failed", Toast.LENGTH_SHORT).show();
        }
    }

    private void showWebpageMode(BrowserTab tab) {
        for (BrowserTab t : tabs) {
            t.webView.setVisibility(t.id == tab.id ? View.VISIBLE : View.GONE);
        }
        activeTabId = tab.id;
        inWebpageMode = true;
        returnToPageAfterModal = false;
        uiWebView.setVisibility(View.GONE);
        browserShell.setVisibility(View.VISIBLE);
        refreshLiveChrome();
    }

    private void showHub(String targetTabId) {
        inWebpageMode = false;
        closeToolsSheet();
        closeFindBar();
        hideKeyboard();
        browserShell.setVisibility(View.GONE);
        uiWebView.setVisibility(View.VISIBLE);
        if (pageReady) {
            String stateJson = bridge.getInitialState();
            String js = "if(window.onHubShown) onHubShown("
                    + safeJsonArg(stateJson) + ","
                    + JSONObject.quote(targetTabId == null ? "tab-home" : targetTabId) + ");";
            evaluateJs(uiWebView, js);
        }
    }

    private void showHubModal(String modalId) {
        inWebpageMode = false;
        browserShell.setVisibility(View.GONE);
        uiWebView.setVisibility(View.VISIBLE);
        if (pageReady) {
            String stateJson = bridge.getInitialState();
            String js = "if(window.onHubOpenModal) onHubOpenModal("
                    + safeJsonArg(stateJson) + ","
                    + JSONObject.quote(modalId) + ");";
            evaluateJs(uiWebView, js);
        }
    }

    private void refreshLiveChrome() {
        BrowserTab t = getActiveTab();
        if (t == null) return;

        boolean secure = t.url != null && t.url.startsWith("https://");
        int lockColor = t.isPrivate ? PRIVATE_PURPLE : (secure ? accentColor : Color.rgb(251, 191, 36));
        topLockIcon.setImageDrawable(BrowserIcons.create(
                secure ? BrowserIcons.ICON_LOCK : BrowserIcons.ICON_WARN, lockColor, dp(14)));

        String titleOrHost = !TextUtils.isEmpty(t.title) ? t.title : BrowserStore.extractHost(t.url);
        if (TextUtils.isEmpty(titleOrHost)) titleOrHost = "Browser";
        topHostText.setText(titleOrHost);

        boolean shieldOn = BrowserStore.isAdShieldEnabled(this);
        topShieldPill.setText(shieldOn ? ("SHIELD " + t.blockedOnPage) : "SHIELD OFF");
        int shieldColor = shieldOn ? accentColor : TEXT_DIM;
        topShieldPill.setTextColor(shieldColor);
        topShieldPill.setBackground(makeCardBg(
                Color.argb(38, Color.red(shieldColor), Color.green(shieldColor), Color.blue(shieldColor)),
                Color.argb(96, Color.red(shieldColor), Color.green(shieldColor), Color.blue(shieldColor)),
                dp(99)));

        if (t.isPrivate) {
            topModeBadge.setText("PRIVATE");
            topModeBadge.setTextColor(PRIVATE_PURPLE);
            topModeBadge.setBackground(makeCardBg(Color.argb(40, 192, 132, 252), Color.argb(100, 192, 132, 252), dp(99)));
            topModeBadge.setVisibility(View.VISIBLE);
        } else if (BrowserStore.isDesktopMode(this)) {
            topModeBadge.setText("DESKTOP");
            topModeBadge.setTextColor(accentColor);
            topModeBadge.setBackground(makeCardBg(
                    Color.argb(36, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                    Color.argb(96, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                    dp(99)));
            topModeBadge.setVisibility(View.VISIBLE);
        } else {
            topModeBadge.setVisibility(View.GONE);
        }

        if (!omniboxInput.hasFocus()) {
            updateOmniboxText(t);
        }
        styleOmniboxCard(omniboxInput.hasFocus());

        boolean bookmarked = BrowserStore.isBookmarked(this, t.url);
        btnPageBookmark.setImageDrawable(BrowserIcons.create(
                bookmarked ? BrowserIcons.ICON_STAR_FILLED : BrowserIcons.ICON_STAR_OUTLINE,
                bookmarked ? accentColor : TEXT_MUTED, dp(18)));

        btnPageReload.setImageDrawable(BrowserIcons.create(
                t.isLoading ? BrowserIcons.ICON_STOP : BrowserIcons.ICON_RELOAD,
                TEXT_PRIMARY, dp(18)));

        boolean canBack = t.webView.canGoBack();
        boolean canFwd = t.webView.canGoForward();
        navIconBack.setImageDrawable(BrowserIcons.create(
                BrowserIcons.ICON_BACK, canBack ? accentColor : TEXT_DIM, dp(18)));
        navLabelBack.setTextColor(canBack ? TEXT_PRIMARY : TEXT_DIM);
        navIconForward.setImageDrawable(BrowserIcons.create(
                BrowserIcons.ICON_FORWARD, canFwd ? accentColor : TEXT_DIM, dp(18)));
        navLabelForward.setTextColor(canFwd ? TEXT_PRIMARY : TEXT_DIM);
        navBtnForward.setAlpha(canFwd ? 1.0f : 0.45f);

        navTabsCount.setText(String.valueOf(tabs.size()));
    }

    private void updateOmniboxText(BrowserTab t) {
        if (t == null || TextUtils.isEmpty(t.url)) {
            omniboxInput.setText("");
            return;
        }
        String host = BrowserStore.extractHost(t.url);
        omniboxInput.setText(TextUtils.isEmpty(host) ? t.url : host);
    }

    private void updateProgressBar(int progress) {
        if (progress <= 0 || progress >= 100) {
            progressFill.setVisibility(View.INVISIBLE);
            return;
        }
        progressFill.setVisibility(View.VISIBLE);
        int totalW = progressTrack.getWidth();
        if (totalW > 0) {
            ViewGroup.LayoutParams lp = progressFill.getLayoutParams();
            lp.width = Math.max(dp(12), (totalW * progress) / 100);
            progressFill.setLayoutParams(lp);
        }
    }

    private void applyNativeAccentTheme() {
        progressFill.setBackgroundColor(accentColor);
        navIconHome.setImageDrawable(BrowserIcons.create(BrowserIcons.ICON_HOME, accentColor, dp(18)));
        navIconTools.setImageDrawable(BrowserIcons.create(BrowserIcons.ICON_TOOLS, accentColor, dp(18)));
        navTabsCount.setTextColor(accentColor);
        navTabsCount.setBackground(makeCardBg(SURFACE_DARK, accentColor, dp(5)));
        styleOmniboxCard(omniboxInput.hasFocus());
        refreshLiveChrome();
    }

    private void styleOmniboxCard(boolean focused) {
        BrowserTab t = getActiveTab();
        int dotCol = (t != null && t.isPrivate) ? PRIVATE_PURPLE : accentColor;
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(dotCol);
        omniboxDot.setBackground(dot);

        omniboxCard.setBackground(makeCardBg(SURFACE_DARK, focused ? accentColor : BORDER_DARK, dp(11)));
    }

    private BrowserTab getActiveTab() {
        for (BrowserTab t : tabs) {
            if (t.id == activeTabId) return t;
        }
        return tabs.isEmpty() ? null : tabs.get(tabs.size() - 1);
    }

    private void closeTabById(int tabId) {
        BrowserTab found = null;
        int idx = -1;
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).id == tabId) {
                found = tabs.get(i);
                idx = i;
                break;
            }
        }
        if (found == null) return;
        tabs.remove(idx);
        tabHostContainer.removeView(found.webView);
        found.webView.destroy();
        if (found.isPrivate) {
            boolean anyPrivateLeft = false;
            for (BrowserTab t : tabs) {
                if (t.isPrivate) { anyPrivateLeft = true; break; }
            }
            if (!anyPrivateLeft && Build.VERSION.SDK_INT >= 21) {
                try {
                    CookieManager.getInstance().flush();
                } catch (Exception ignored) {}
            }
        }
        if (activeTabId == tabId) {
            if (tabs.isEmpty()) {
                activeTabId = -1;
            } else {
                activeTabId = tabs.get(Math.max(0, idx - 1)).id;
            }
        }
    }

    private void exitFullscreenVideo() {
        if (customVideoView == null) return;
        fullscreenContainer.removeView(customVideoView);
        fullscreenContainer.setVisibility(View.GONE);
        customVideoView = null;
        if (customViewCallback != null) {
            try { customViewCallback.onCustomViewHidden(); } catch (Exception ignored) {}
            customViewCallback = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && filePathCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                results = new Uri[]{data.getData()};
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE_DOWNLOAD && pendingDlUrl != null) {
            enqueueDownload(pendingDlUrl, pendingDlAgent, pendingDlDisposition, pendingDlMime);
            pendingDlUrl = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (customVideoView != null) {
            exitFullscreenVideo();
            return;
        }
        if (toolsOverlay.getVisibility() == View.VISIBLE) {
            closeToolsSheet();
            return;
        }
        if (findBar.getVisibility() == View.VISIBLE) {
            closeFindBar();
            return;
        }
        if (inWebpageMode) {
            BrowserTab t = getActiveTab();
            if (t != null && t.webView.canGoBack()) {
                t.webView.goBack();
                return;
            }
            showHub("tab-home");
            return;
        }
        if (modalOpen && pageReady) {
            evaluateJs(uiWebView, "if(window.closeTopModal) closeTopModal();");
            return;
        }
        if (pageReady) {
            uiWebView.evaluateJavascript(
                    "if(window.handleBackAction && handleBackAction()){'1'}else{'0'}",
                    new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (value == null || !value.contains("1")) {
                                finish();
                            }
                        }
                    });
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        for (BrowserTab t : tabs) {
            t.webView.destroy();
        }
        tabs.clear();
        if (uiWebView != null) {
            uiWebView.removeJavascriptInterface("AndroidBrowser");
            uiWebView.destroy();
            uiWebView = null;
        }
        super.onDestroy();
    }

    private void applySystemBarInsets() {
        if (Build.VERSION.SDK_INT >= 20) {
            rootContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int l = 0, t = 0, r = 0, b = 0;
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets bars = insets.getInsets(
                                WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                        l = bars.left;
                        t = bars.top;
                        r = bars.right;
                        b = bars.bottom;
                    } else {
                        l = insets.getSystemWindowInsetLeft();
                        t = insets.getSystemWindowInsetTop();
                        r = insets.getSystemWindowInsetRight();
                        b = insets.getSystemWindowInsetBottom();
                    }
                    v.setPadding(l, t, r, b);
                    return insets;
                }
            });
            rootContainer.requestApplyInsets();
        }
    }

    private void setBars(int bgColor) {
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                Window window = getWindow();
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                window.setStatusBarColor(bgColor);
                window.setNavigationBarColor(bgColor);
            } catch (Exception ignored) {}
        }
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    private static void evaluateJs(final WebView wv, final String script) {
        if (wv == null) return;
        wv.post(new Runnable() {
            @Override
            public void run() {
                wv.evaluateJavascript(script, null);
            }
        });
    }

    private static String safeJsonArg(String json) {
        if (json == null) return "null";
        return json.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private GradientDrawable makeCardBg(int fillColor, int strokeColor, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setStroke(dp(1), strokeColor);
        d.setCornerRadius(radiusPx);
        return d;
    }

    private static int parseColorSafe(String hex, int fallback) {
        try {
            return Color.parseColor(hex);
        } catch (Exception e) {
            return fallback;
        }
    }

    private String getWebViewVersionName() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                PackageInfo pkg = WebView.getCurrentWebViewPackage();
                if (pkg != null && pkg.versionName != null) {
                    return "Chromium " + pkg.versionName.split("\\.")[0];
                }
            }
        } catch (Exception ignored) {}
        return "System WebView";
    }

    public final class BrowserBridge {
        @JavascriptInterface
        public String getInitialState() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("themeColor", BrowserStore.getThemeColor(MainActivity.this));
                obj.put("prefs", BrowserStore.getPreferencesJson(MainActivity.this));
                obj.put("customEngines", BrowserStore.getCustomEngines(MainActivity.this));
                obj.put("bookmarks", BrowserStore.getBookmarks(MainActivity.this));
                obj.put("history", BrowserStore.getHistory(MainActivity.this));
                obj.put("downloads", BrowserStore.getDownloads(MainActivity.this));
                obj.put("totalBlocked", BrowserStore.getTotalBlocked(MainActivity.this));
                obj.put("activeTabId", activeTabId);
                obj.put("androidVersion", Build.VERSION.RELEASE == null ? "?" : Build.VERSION.RELEASE);
                obj.put("apiLevel", Build.VERSION.SDK_INT);
                obj.put("webviewVersion", getWebViewVersionName());

                JSONArray tabArr = new JSONArray();
                for (BrowserTab t : tabs) {
                    JSONObject item = new JSONObject();
                    item.put("id", t.id);
                    item.put("title", TextUtils.isEmpty(t.title) ? "New Tab" : t.title);
                    item.put("url", t.url == null ? "" : t.url);
                    item.put("host", BrowserStore.extractHost(t.url));
                    item.put("isPrivate", t.isPrivate);
                    item.put("blocked", t.blockedOnPage);
                    tabArr.put(item);
                }
                obj.put("tabs", tabArr);
            } catch (Exception ignored) {}
            return obj.toString();
        }

        @JavascriptInterface
        public void openUrl(final String rawInput, final boolean newTab, final boolean isPrivate) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    String resolved = BrowserStore.resolveInputToUrl(
                            MainActivity.this,
                            rawInput,
                            BrowserStore.getSearchEngine(MainActivity.this),
                            BrowserStore.isHttpsOnly(MainActivity.this));
                    openUrlInTab(resolved, newTab, isPrivate);
                }
            });
        }

        @JavascriptInterface
        public void switchToTab(final int tabId) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    for (BrowserTab t : tabs) {
                        if (t.id == tabId) {
                            showWebpageMode(t);
                            return;
                        }
                    }
                }
            });
        }

        @JavascriptInterface
        public void resumeActiveTab() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserTab t = getActiveTab();
                    if (t != null && !TextUtils.isEmpty(t.url)) {
                        showWebpageMode(t);
                    }
                }
            });
        }

        @JavascriptInterface
        public void closeTab(final int tabId) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    closeTabById(tabId);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void closeAllTabs() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    while (!tabs.isEmpty()) {
                        closeTabById(tabs.get(0).id);
                    }
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void closeTabsByPrivacy(final boolean privateOnly) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    List<Integer> toClose = new ArrayList<>();
                    for (BrowserTab t : tabs) {
                        if (t.isPrivate == privateOnly) toClose.add(t.id);
                    }
                    for (Integer id : toClose) {
                        closeTabById(id);
                    }
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void savePref(final String key, final String type, final String value) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if ("bool".equals(type)) {
                        BrowserStore.savePreference(MainActivity.this, key, "true".equals(value));
                    } else if ("int".equals(type)) {
                        try {
                            BrowserStore.savePreference(MainActivity.this, key, Integer.parseInt(value));
                        } catch (Exception ignored) {}
                    } else {
                        BrowserStore.savePreference(MainActivity.this, key, value);
                    }
                    applySettingsToAllTabs();
                    applyBlueLightOverlay();
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void setBlueLightLive(final int pct, final boolean autoEnable) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.savePreference(MainActivity.this, "blueIntensity", pct);
                    if (autoEnable && !BrowserStore.isBlueLightEnabled(MainActivity.this)) {
                        BrowserStore.savePreference(MainActivity.this, "blueLight", true);
                    }
                    applyBlueLightOverlay();
                }
            });
        }

        @JavascriptInterface
        public void addBookmark(final String title, final String url, final boolean pinned) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    String resolved = url;
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        resolved = "https://" + url;
                    }
                    BrowserStore.addOrPinBookmark(MainActivity.this, title, resolved, pinned);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void removeBookmark(final String url) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.removeBookmark(MainActivity.this, url);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void clearHistory() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.clearHistory(MainActivity.this);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void removeHistoryItem(final int index) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.removeHistoryEntry(MainActivity.this, index);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void addCustomEngine(final String name, final String template, final boolean setDefault) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.addCustomEngine(MainActivity.this, name, template, setDefault);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void removeCustomEngine(final String id) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.removeCustomEngine(MainActivity.this, id);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void testCustomDns(final String host, final String endpoint) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final String cleanHost = (host == null || host.trim().isEmpty()) ? "example.com" : host.trim();
                    final CustomDnsResolver.LookupResult res = CustomDnsResolver.resolveHost(cleanHost, endpoint);
                    JSONObject out = new JSONObject();
                    try {
                        out.put("ok", res.ok);
                        out.put("blocked", res.blocked);
                        out.put("ip", res.ip);
                        out.put("note", res.note);
                        out.put("host", cleanHost);
                    } catch (Exception ignored) {}
                    evaluateJs(uiWebView, "if(window.onDnsTestResult) onDnsTestResult(" + safeJsonArg(out.toString()) + ");");
                }
            }).start();
        }

        @JavascriptInterface
        public void clearDownloads() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.clearDownloads(MainActivity.this);
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void openSystemDownloads() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Open device Downloads app to view files", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        @JavascriptInterface
        public void clearBrowsingData() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.clearHistory(MainActivity.this);
                    try {
                        CookieManager cm = CookieManager.getInstance();
                        if (Build.VERSION.SDK_INT >= 21) {
                            cm.removeAllCookies(null);
                            cm.flush();
                        } else {
                            cm.removeAllCookie();
                        }
                    } catch (Exception ignored) {}
                    try {
                        WebStorage.getInstance().deleteAllData();
                    } catch (Exception ignored) {}
                    try {
                        WebViewDatabase.getInstance(MainActivity.this).clearHttpAuthUsernamePassword();
                    } catch (Exception ignored) {}
                    for (BrowserTab t : tabs) {
                        t.webView.clearCache(true);
                        t.webView.clearHistory();
                    }
                    evaluateJs(uiWebView, "if(window.onStateUpdated) onStateUpdated(" + safeJsonArg(getInitialState()) + ");");
                }
            });
        }

        @JavascriptInterface
        public void saveThemeColor(final String hex) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    BrowserStore.saveThemeColor(MainActivity.this, hex);
                    accentColor = parseColorSafe(BrowserStore.getThemeColor(MainActivity.this), Color.rgb(129, 140, 248));
                    applyNativeAccentTheme();
                }
            });
        }

        @JavascriptInterface
        public void setModalOpen(final boolean open) {
            modalOpen = open;
            if (!open && returnToPageAfterModal) {
                returnToPageAfterModal = false;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        BrowserTab t = getActiveTab();
                        if (t != null) showWebpageMode(t);
                    }
                });
            }
        }

        @JavascriptInterface
        public void copyText(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Browser", text == null ? "" : text));
                    }
                }
            });
        }

        @JavascriptInterface
        public void openRepo() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openUrlInTab(REPO_URL, true, false);
                }
            });
        }
    }

    private class BaseTabWebViewClient extends WebViewClient {
        final BrowserTab tab;

        BaseTabWebViewClient(BrowserTab tab) {
            this.tab = tab;
        }

        @Override
        @SuppressWarnings("deprecation")
        public WebResourceResponse shouldInterceptRequest(WebView view, String reqUrl) {
            if (reqUrl != null && !reqUrl.equals(tab.url)) {
                if (BrowserStore.isAdShieldEnabled(MainActivity.this) && AdBlocker.isBlockedUrl(reqUrl)) {
                    onTrackerBlocked(tab);
                    return AdBlocker.emptyResponse();
                }
                String dns = BrowserStore.getCustomDns(MainActivity.this);
                if (CustomDnsResolver.isBlockedByCustomDns(reqUrl, dns)) {
                    onTrackerBlocked(tab);
                    return AdBlocker.emptyResponse();
                }
            }
            return super.shouldInterceptRequest(view, reqUrl);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleNavigationUrl(view, url);
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            super.onPageStarted(view, url, favicon);
            tab.isLoading = true;
            tab.url = url == null ? "" : url;
            tab.blockedOnPage = 0;
            if (tab.id == activeTabId) {
                refreshLiveChrome();
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            tab.isLoading = false;
            if (url != null && !url.isEmpty()) {
                tab.url = url;
            }
            String pageTitle = view.getTitle();
            if (pageTitle != null && !pageTitle.trim().isEmpty()) {
                tab.title = pageTitle.trim();
            }
            if (!tab.isPrivate) {
                BrowserStore.recordHistory(MainActivity.this, tab.title, tab.url);
            }
            if (BrowserStore.isNightPage(MainActivity.this)) {
                applyNightCss(view, true);
            }
            if (tab.id == activeTabId) {
                refreshLiveChrome();
            }
        }
    }

    private final class TabWebViewClient21 extends BaseTabWebViewClient {
        TabWebViewClient21(BrowserTab tab) {
            super(tab);
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (request != null && request.getUrl() != null) {
                String reqUrl = request.getUrl().toString();
                boolean mainFrame = Build.VERSION.SDK_INT >= 24
                        ? request.isForMainFrame()
                        : reqUrl.equals(tab.url);
                if (!mainFrame) {
                    if (BrowserStore.isAdShieldEnabled(MainActivity.this) && AdBlocker.isBlockedUrl(reqUrl)) {
                        onTrackerBlocked(tab);
                        return AdBlocker.emptyResponse();
                    }
                    String dns = BrowserStore.getCustomDns(MainActivity.this);
                    if (CustomDnsResolver.isBlockedByCustomDns(reqUrl, dns)) {
                        onTrackerBlocked(tab);
                        return AdBlocker.emptyResponse();
                    }
                }
            }
            return super.shouldInterceptRequest(view, request);
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (request != null && request.getUrl() != null) {
                return handleNavigationUrl(view, request.getUrl().toString());
            }
            return false;
        }
    }

    private class BaseChromeClient extends WebChromeClient {
        final BrowserTab tab;

        BaseChromeClient(BrowserTab tab) {
            this.tab = tab;
        }

        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            tab.progress = newProgress;
            if (tab.id == activeTabId) {
                updateProgressBar(newProgress);
            }
        }

        @Override
        public void onReceivedTitle(WebView view, String title) {
            if (title != null && !title.trim().isEmpty()) {
                tab.title = title.trim();
                if (tab.id == activeTabId) {
                    topHostText.setText(tab.title);
                }
            }
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            BrowserTab child = createTab(tab.isPrivate);
            activeTabId = child.id;
            showWebpageMode(child);
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(child.webView);
            resultMsg.sendToTarget();
            return true;
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (customVideoView != null) {
                callback.onCustomViewHidden();
                return;
            }
            customVideoView = view;
            customViewCallback = callback;
            fullscreenContainer.addView(view, matchParent());
            fullscreenContainer.setVisibility(View.VISIBLE);
        }

        @Override
        public void onHideCustomView() {
            exitFullscreenVideo();
        }
    }

    private final class ChromeClient21 extends BaseChromeClient {
        ChromeClient21(BrowserTab tab) {
            super(tab);
        }

        @Override
        public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                         FileChooserParams fileChooserParams) {
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(null);
            }
            filePathCallback = callback;
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            try {
                startActivityForResult(Intent.createChooser(intent, "Choose file"), REQ_FILE_CHOOSER);
            } catch (Exception e) {
                filePathCallback = null;
                return false;
            }
            return true;
        }
    }
}
