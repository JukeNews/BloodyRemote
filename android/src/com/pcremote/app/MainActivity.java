package com.pcremote.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.graphics.Typeface;
import android.hardware.ConsumerIrManager;
import android.net.Uri;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.Ndef;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_VOICE = 2001;
    private static final String KOFI_URL = "https://ko-fi.com/juke";
    private static final String GOFUNDME_URL = "https://gofund.me/267a0abd9";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private NfcAdapter nfcAdapter;
    private String pendingNfcWriteAction = null;

    private View statusDot;
    private TextView pcTitleView;
    private TextView pcSubView;
    private FrameLayout contentFrame;
    private final View[] tabs = new View[5];
    private final Button[] navBtns = new Button[5];
    private int activeTab = 0;

    // Remotes tab views
    private LinearLayout remotesListBox;
    private LinearLayout remoteDetailBox;
    private TextView remoteDetailTitle;
    private LinearLayout remoteDetailGrid;
    private JSONArray remotesCache = new JSONArray();

    // Files tab views
    private TextView filesPathView;
    private LinearLayout filesListBox;
    private String curFilePath = "";
    private String curFileParent = "";

    // Screen tab & fullscreen mirror state
    private ScreenMirrorView screenView;
    private ScreenMirrorView fsScreenView;
    private Button screenToggleBtn;
    private TextView screenZoomBadge;
    private FrameLayout rootOverlayHost;
    private View mainChrome;
    private FrameLayout fsOverlay;
    private LinearLayout fsHudBar;
    private Button fsHudToggleBtn;
    private Button fsKbBtn;
    private Button fsAutoKbBtn;
    private Button fsRightClickBtn;
    private LinearLayout fsKbBar;
    private EditText fsKbInput;
    private boolean screenStreaming = false;
    private boolean isFullscreen = false;
    private boolean hudExpanded = true;
    private boolean autoKbEnabled = true;
    private boolean rightClickMode = false;
    private boolean isLandscape = false;
    private int pcScreenW = 1920, pcScreenH = 1200;

    private final Runnable screenPoller = new Runnable() {
        @Override public void run() {
            if (!screenStreaming) return;
            fetchScreenOnce(() -> {
                if (screenStreaming) ui.postDelayed(screenPoller, isFullscreen ? 140 : 180);
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiKit.applyTheme(this);
        Window w = getWindow();
        w.setStatusBarColor(UiKit.BG);
        w.setNavigationBarColor(UiKit.SURFACE);
        if (UiKit.LIGHT) {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        nfcAdapter = NfcAdapter.getDefaultAdapter(this);

        rootOverlayHost = new FrameLayout(this);
        rootOverlayHost.setBackgroundColor(UiKit.BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG);
        mainChrome = root;

        View header = buildHeader();
        root.addView(header);

        contentFrame = new FrameLayout(this);
        contentFrame.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        tabs[0] = buildTouchpadTab();
        tabs[1] = buildRemotesTab();
        tabs[2] = buildFilesTab();
        tabs[3] = buildScreenTab();
        tabs[4] = buildSystemTab();
        for (View t : tabs) contentFrame.addView(t);
        root.addView(contentFrame);

        View nav = buildBottomNav();
        root.addView(nav);
        applyEdgeInsets(root, header, nav);

        rootOverlayHost.addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));
        fsOverlay = buildFullscreenOverlay();
        fsOverlay.setVisibility(View.GONE);
        rootOverlayHost.addView(fsOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));
        setContentView(rootOverlayHost);

        selectTab(0);
        checkConnectionAndLoad();
        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (nfcAdapter != null) {
            Intent i = new Intent(this, getClass()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_MUTABLE);
            nfcAdapter.enableForegroundDispatch(this, pi, null, null);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopScreenStream();
        if (nfcAdapter != null) nfcAdapter.disableForegroundDispatch(this);
    }

    // Physical phone volume rocker controls PC volume
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (PcApi.isHwVolumeEnabled(this)) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                PcApi.runActionAsync(this, "key:volume_up");
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                PcApi.runActionAsync(this, "key:volume_down");
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    // Android 15+ (targetSdk 35) forces edge-to-edge: pad header under the status bar and
    // the bottom nav above the gesture/3-button bar; lift content above the keyboard.
    private void applyEdgeInsets(View root, View header, View nav) {
        if (Build.VERSION.SDK_INT < 35) return;
        final int hTop = header.getPaddingTop();
        final int nBottom = nav.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            boolean imeUp = ime.bottom > bars.bottom;
            header.setPadding(header.getPaddingLeft(), hTop + bars.top, header.getPaddingRight(), header.getPaddingBottom());
            nav.setPadding(nav.getPaddingLeft(), nav.getPaddingTop(), nav.getPaddingRight(), nBottom + (imeUp ? 0 : bars.bottom));
            v.setPadding(bars.left, 0, bars.right, imeUp ? ime.bottom : 0);
            return insets;
        });
    }

    private View buildHeader() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setBackgroundColor(UiKit.SURFACE);
        int p = UiKit.dp(this, 14f);
        h.setPadding(p, UiKit.dp(this, 18f), p, UiKit.dp(this, 12f));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_blood_wifi);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(UiKit.dp(this, 26f), UiKit.dp(this, 26f));
        llp.rightMargin = UiKit.dp(this, 8f);
        logo.setLayoutParams(llp);
        h.addView(logo);

        statusDot = new View(this);
        statusDot.setBackground(UiKit.rounded(this, UiKit.MUTED, 0, 99f));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(UiKit.dp(this, 9f), UiKit.dp(this, 9f));
        dlp.rightMargin = UiKit.dp(this, 8f);
        statusDot.setLayoutParams(dlp);
        h.addView(statusDot);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        pcTitleView = new TextView(this);
        pcTitleView.setText(PcApi.getPcName(this));
        pcTitleView.setTextColor(UiKit.FG);
        pcTitleView.setTextSize(16f);
        pcTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(pcTitleView);

        pcSubView = new TextView(this);
        pcSubView.setText(PcApi.getIp(this) + ":" + PcApi.getPort(this));
        pcSubView.setTextColor(UiKit.MUTED);
        pcSubView.setTextSize(11f);
        titleCol.addView(pcSubView);
        h.addView(titleCol);

        Button voiceBtn = UiKit.makeButton(this, "Voice", UiKit.SURFACE2, UiKit.FG, UiKit.BORDER, v -> startVoiceCommand());
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 36f));
        vlp.rightMargin = UiKit.dp(this, 8f);
        voiceBtn.setLayoutParams(vlp);
        voiceBtn.setMinimumHeight(0);
        voiceBtn.setTextSize(12f);
        voiceBtn.setPadding(UiKit.dp(this, 12f), 0, UiKit.dp(this, 12f), 0);
        h.addView(voiceBtn);

        Button scanBtn = UiKit.makeButton(this, "Connect", UiKit.ACCENT, UiKit.ON_ACCENT, UiKit.ACCENT, v -> showConnectDialog());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 36f));
        scanBtn.setLayoutParams(slp);
        scanBtn.setMinimumHeight(0);
        scanBtn.setTextSize(12f);
        scanBtn.setPadding(UiKit.dp(this, 12f), 0, UiKit.dp(this, 12f), 0);
        h.addView(scanBtn);

        return h;
    }

    private View buildBottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(UiKit.SURFACE);
        nav.setPadding(UiKit.dp(this, 4f), UiKit.dp(this, 6f), UiKit.dp(this, 4f), UiKit.dp(this, 10f));
        String[] labels = { "Touchpad", "Remotes", "Files", "Screen", "System" };
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setAllCaps(false);
            b.setTextSize(12f);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setBackgroundColor(Color.TRANSPARENT);
            b.setSingleLine(true);
            b.setPadding(0, 0, 0, 0);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, UiKit.dp(this, 44f), 1f));
            b.setOnClickListener(v -> selectTab(idx));
            navBtns[i] = b;
            nav.addView(b);
        }
        return nav;
    }

    private void selectTab(int idx) {
        activeTab = idx;
        for (int i = 0; i < 5; i++) {
            tabs[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            navBtns[i].setTextColor(i == idx ? UiKit.ACCENT : UiKit.MUTED);
        }
        if (idx == 1 && remotesCache.length() == 0) loadRemotes();
        if (idx == 2) loadFiles(curFilePath);
        if (idx != 3) stopScreenStream();
    }

    private View buildTouchpadTab() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(this, 12f);
        wrap.setPadding(p, p, p, p);

        TouchpadView pad = new TouchpadView(this);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        plp.bottomMargin = UiKit.dp(this, 10f);
        pad.setLayoutParams(plp);
        pad.setListener(new TouchpadView.Listener() {
            @Override public void onMove(int dx, int dy) { PcApi.sendUdpInput(MainActivity.this, 'M', dx, dy); }
            @Override public void onScroll(int dx, int dy) { PcApi.sendUdpInput(MainActivity.this, 'S', dx, dy); }
            @Override public void onClick(int btn, int act) { PcApi.sendUdpInput(MainActivity.this, 'B', btn, act); }
        });
        wrap.addView(pad);

        wrap.addView(UiKit.row(this,
            UiKit.btn(this, "Left", v -> PcApi.sendUdpInput(this, 'B', 0, 0)),
            UiKit.btn(this, "Middle", v -> PcApi.sendUdpInput(this, 'B', 2, 0)),
            UiKit.btn(this, "Right", v -> PcApi.sendUdpInput(this, 'B', 1, 0))
        ));

        LinearLayout kbCard = UiKit.card(this);
        ((LinearLayout.LayoutParams) kbCard.getLayoutParams()).bottomMargin = 0;

        LinearLayout textRow = new LinearLayout(this);
        textRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trlp.bottomMargin = UiKit.dp(this, 8f);
        textRow.setLayoutParams(trlp);

        EditText input = new EditText(this);
        input.setHint("Type to PC...");
        input.setHintTextColor(UiKit.MUTED);
        input.setTextColor(UiKit.FG);
        input.setBackground(UiKit.rounded(this, UiKit.BG, UiKit.BORDER, 10f));
        input.setPadding(UiKit.dp(this, 12f), UiKit.dp(this, 10f), UiKit.dp(this, 12f), UiKit.dp(this, 10f));
        input.setSingleLine(true);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.rightMargin = UiKit.dp(this, 8f);
        input.setLayoutParams(ilp);
        textRow.addView(input);

        Button sendBtn = UiKit.primaryBtn(this, "Send", v -> {
            String s = input.getText().toString();
            if (!s.isEmpty()) {
                PcApi.sendTextAsync(this, s);
                input.setText("");
            }
        });
        sendBtn.setLayoutParams(new LinearLayout.LayoutParams(UiKit.dp(this, 78f), UiKit.dp(this, 44f)));
        textRow.addView(sendBtn);
        kbCard.addView(textRow);

        kbCard.addView(UiKit.row(this,
            UiKit.btn(this, "Esc", v -> PcApi.runActionAsync(this, "key:esc")),
            UiKit.btn(this, "Tab", v -> PcApi.runActionAsync(this, "key:tab")),
            UiKit.btn(this, "Win", v -> PcApi.runActionAsync(this, "key:win")),
            UiKit.btn(this, "⌫", v -> PcApi.runActionAsync(this, "key:backspace")),
            UiKit.btn(this, "↵", v -> PcApi.runActionAsync(this, "key:enter"))
        ));

        kbCard.addView(UiKit.row(this,
            UiKit.btn(this, "Pull PC Clipboard", v -> pullClipboard(input)),
            UiKit.btn(this, "Push Clipboard", v -> pushClipboard(input))
        ));
        wrap.addView(kbCard);
        return wrap;
    }

    private View buildRemotesTab() {
        ScrollView sv = new ScrollView(this);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(this, 12f);
        wrap.setPadding(p, p, p, p);

        remotesListBox = new LinearLayout(this);
        remotesListBox.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(remotesListBox);

        remoteDetailBox = new LinearLayout(this);
        remoteDetailBox.setOrientation(LinearLayout.VERTICAL);
        remoteDetailBox.setVisibility(View.GONE);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = UiKit.dp(this, 12f);
        top.setLayoutParams(tlp);

        Button back = UiKit.btn(this, "← Remotes", v -> {
            remoteDetailBox.setVisibility(View.GONE);
            remotesListBox.setVisibility(View.VISIBLE);
        });
        back.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(back);

        remoteDetailTitle = new TextView(this);
        remoteDetailTitle.setTextColor(UiKit.FG);
        remoteDetailTitle.setTextSize(17f);
        remoteDetailTitle.setTypeface(Typeface.DEFAULT_BOLD);
        remoteDetailTitle.setPadding(UiKit.dp(this, 12f), 0, 0, 0);
        top.addView(remoteDetailTitle);
        remoteDetailBox.addView(top);

        remoteDetailGrid = new LinearLayout(this);
        remoteDetailGrid.setOrientation(LinearLayout.VERTICAL);
        remoteDetailBox.addView(remoteDetailGrid);

        wrap.addView(remoteDetailBox);
        sv.addView(wrap);
        return sv;
    }

    private View buildFilesTab() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(this, 12f);
        wrap.setPadding(p, p, p, p);

        wrap.addView(UiKit.row(this,
            UiKit.btn(this, "↑ Up", v -> loadFiles(curFileParent)),
            UiKit.btn(this, "Drives", v -> loadFiles("")),
            UiKit.btn(this, "Refresh", v -> loadFiles(curFilePath))
        ));

        filesPathView = new TextView(this);
        filesPathView.setText("Drives");
        filesPathView.setTextColor(UiKit.MUTED);
        filesPathView.setTextSize(12f);
        filesPathView.setPadding(UiKit.dp(this, 4f), 0, UiKit.dp(this, 4f), UiKit.dp(this, 8f));
        wrap.addView(filesPathView);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        filesListBox = new LinearLayout(this);
        filesListBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(filesListBox);
        wrap.addView(sv);
        return wrap;
    }

    private View buildScreenTab() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(this, 12f);
        wrap.setPadding(p, p, p, p);

        screenToggleBtn = UiKit.primaryBtn(this, "Start Live Mirror", v -> toggleScreenStream());
        Button snapBtn = UiKit.btn(this, "Snapshot", v -> fetchScreenOnce(null));
        Button fsBtn = UiKit.btn(this, "Fullscreen", v -> enterFullscreenMirror());
        wrap.addView(UiKit.row(this, screenToggleBtn, snapBtn, fsBtn));

        LinearLayout infoRow = new LinearLayout(this);
        infoRow.setOrientation(LinearLayout.HORIZONTAL);
        infoRow.setGravity(Gravity.CENTER_VERTICAL);
        infoRow.setPadding(0, 0, 0, UiKit.dp(this, 8f));
        TextView hint = new TextView(this);
        hint.setText("Pinch 1–5× · Tap click · 2× double · Hold right-click");
        hint.setTextColor(UiKit.MUTED);
        hint.setTextSize(11.5f);
        hint.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        infoRow.addView(hint);

        screenZoomBadge = new TextView(this);
        screenZoomBadge.setText("1.0×");
        screenZoomBadge.setTextColor(UiKit.ACCENT);
        screenZoomBadge.setTextSize(11f);
        screenZoomBadge.setTypeface(Typeface.DEFAULT_BOLD);
        screenZoomBadge.setPadding(UiKit.dp(this, 8f), UiKit.dp(this, 2f), UiKit.dp(this, 8f), UiKit.dp(this, 2f));
        screenZoomBadge.setBackground(UiKit.rounded(this, UiKit.SURFACE2, UiKit.BORDER, 99f));
        screenZoomBadge.setOnClickListener(v -> screenView.resetZoom());
        infoRow.addView(screenZoomBadge);
        wrap.addView(infoRow);

        screenView = new ScreenMirrorView(this);
        screenView.setPcSize(pcScreenW, pcScreenH);
        screenView.setBackground(UiKit.rounded(this, Color.BLACK, UiKit.BORDER, 12f));
        screenView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        screenView.setListener(new ScreenMirrorView.Listener() {
            @Override public void onTapPc(int pcX, int pcY, int button, int action) {
                handleMirrorTap(pcX, pcY, button, action);
            }
            @Override public void onZoomChanged(float scale) {
                if (screenZoomBadge != null) {
                    screenZoomBadge.setText(String.format(Locale.US, "%.1f×", scale));
                }
            }
        });
        wrap.addView(screenView);
        return wrap;
    }

    private FrameLayout buildFullscreenOverlay() {
        FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(Color.BLACK);

        fsScreenView = new ScreenMirrorView(this);
        fsScreenView.setPcSize(pcScreenW, pcScreenH);
        fsScreenView.setListener(new ScreenMirrorView.Listener() {
            @Override public void onTapPc(int pcX, int pcY, int button, int action) {
                handleMirrorTap(pcX, pcY, button, action);
            }
            @Override public void onZoomChanged(float scale) {}
        });
        ov.addView(fsScreenView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Collapsible floating HUD pill (top-right corner)
        LinearLayout hudWrap = new LinearLayout(this);
        hudWrap.setOrientation(LinearLayout.HORIZONTAL);
        hudWrap.setGravity(Gravity.CENTER_VERTICAL);
        hudWrap.setBackground(UiKit.rounded(this, Color.argb(215, 11, 13, 18), Color.argb(180, 225, 29, 72), 99f));
        int hp = UiKit.dp(this, 4f);
        hudWrap.setPadding(hp, hp, hp, hp);

        fsHudBar = new LinearLayout(this);
        fsHudBar.setOrientation(LinearLayout.HORIZONTAL);
        fsHudBar.setGravity(Gravity.CENTER_VERTICAL);

        fsKbBtn = makeHudChip("⌨", false, v -> toggleFsKeyboardBar(null));
        fsAutoKbBtn = makeHudChip("Auto-KB", autoKbEnabled, v -> {
            autoKbEnabled = !autoKbEnabled;
            styleHudChip(fsAutoKbBtn, autoKbEnabled);
            toast("Auto-KB " + (autoKbEnabled ? "ON" : "OFF"));
        });
        fsRightClickBtn = makeHudChip("R-Click", rightClickMode, v -> {
            rightClickMode = !rightClickMode;
            if (screenView != null) screenView.setRightClickMode(rightClickMode);
            if (fsScreenView != null) fsScreenView.setRightClickMode(rightClickMode);
            styleHudChip(fsRightClickBtn, rightClickMode);
        });
        Button resetBtn = makeHudChip("1:1", false, v -> {
            if (fsScreenView != null) fsScreenView.resetZoom();
            toast("Zoom reset 1:1");
        });
        Button rotateBtn = makeHudChip("Rotate", false, v -> {
            isLandscape = !isLandscape;
            setRequestedOrientation(isLandscape
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        });
        Button exitBtn = makeHudChip("✕", false, v -> exitFullscreenMirror());
        exitBtn.setTextColor(Color.parseColor("#FDA4AF"));

        fsHudBar.addView(fsKbBtn);
        fsHudBar.addView(fsAutoKbBtn);
        fsHudBar.addView(fsRightClickBtn);
        fsHudBar.addView(resetBtn);
        fsHudBar.addView(rotateBtn);
        fsHudBar.addView(exitBtn);
        hudWrap.addView(fsHudBar);

        fsHudToggleBtn = makeHudChip("▸", true, v -> {
            hudExpanded = !hudExpanded;
            fsHudBar.setVisibility(hudExpanded ? View.VISIBLE : View.GONE);
            fsHudToggleBtn.setText(hudExpanded ? "▸" : "HUD");
        });
        hudWrap.addView(fsHudToggleBtn);

        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.END
        );
        hlp.topMargin = UiKit.dp(this, 10f);
        hlp.rightMargin = UiKit.dp(this, 10f);
        ov.addView(hudWrap, hlp);

        // Floating keyboard / quick-key bar at bottom
        fsKbBar = new LinearLayout(this);
        fsKbBar.setOrientation(LinearLayout.VERTICAL);
        fsKbBar.setVisibility(View.GONE);
        fsKbBar.setBackground(UiKit.rounded(this, Color.argb(238, 19, 22, 30), Color.argb(180, 225, 29, 72), 14f));
        int kp = UiKit.dp(this, 8f);
        fsKbBar.setPadding(kp, kp, kp, kp);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams irlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        irlp.bottomMargin = UiKit.dp(this, 6f);
        inputRow.setLayoutParams(irlp);

        fsKbInput = new EditText(this);
        fsKbInput.setHint("Type to PC...");
        fsKbInput.setHintTextColor(UiKit.MUTED);
        fsKbInput.setTextColor(Color.WHITE);
        fsKbInput.setSingleLine(true);
        fsKbInput.setBackground(UiKit.rounded(this, Color.parseColor("#0B0D12"), UiKit.BORDER, 10f));
        fsKbInput.setPadding(UiKit.dp(this, 10f), UiKit.dp(this, 7f), UiKit.dp(this, 10f), UiKit.dp(this, 7f));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.rightMargin = UiKit.dp(this, 6f);
        fsKbInput.setLayoutParams(ilp);
        inputRow.addView(fsKbInput);

        Button sendBtn = makeHudChip("Send", true, v -> {
            String s = fsKbInput.getText().toString();
            if (!s.isEmpty()) {
                PcApi.sendTextAsync(this, s);
                fsKbInput.setText("");
            }
        });
        inputRow.addView(sendBtn);
        fsKbBar.addView(inputRow);

        LinearLayout keyRow = new LinearLayout(this);
        keyRow.setOrientation(LinearLayout.HORIZONTAL);
        keyRow.addView(makeHudKey("⌫", "key:backspace"));
        keyRow.addView(makeHudKey("↵", "key:enter"));
        keyRow.addView(makeHudKey("Esc", "key:esc"));
        keyRow.addView(makeHudKey("Tab", "key:tab"));
        Button pasteBtn = makeHudChip("Ctrl+V", false, v -> PcApi.runActionAsync(this, "combo:ctrl+v"));
        pasteBtn.setLayoutParams(new LinearLayout.LayoutParams(0, UiKit.dp(this, 34f), 1f));
        keyRow.addView(pasteBtn);
        Button hideBtn = makeHudChip("Hide", false, v -> toggleFsKeyboardBar(false));
        hideBtn.setLayoutParams(new LinearLayout.LayoutParams(0, UiKit.dp(this, 34f), 0.9f));
        keyRow.addView(hideBtn);
        fsKbBar.addView(keyRow);

        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        );
        klp.leftMargin = UiKit.dp(this, 8f);
        klp.rightMargin = UiKit.dp(this, 8f);
        klp.bottomMargin = UiKit.dp(this, 8f);
        ov.addView(fsKbBar, klp);

        return ov;
    }

    private Button makeHudChip(String label, boolean active, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(11f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setSingleLine(true);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(UiKit.dp(this, 9f), UiKit.dp(this, 4f), UiKit.dp(this, 9f), UiKit.dp(this, 4f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 32f)
        );
        lp.leftMargin = UiKit.dp(this, 3f);
        b.setLayoutParams(lp);
        styleHudChip(b, active);
        b.setOnClickListener(onClick);
        return b;
    }

    private Button makeHudKey(String label, String action) {
        Button b = makeHudChip(label, false, v -> PcApi.runActionAsync(this, action));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 34f), 1f);
        lp.rightMargin = UiKit.dp(this, 4f);
        b.setLayoutParams(lp);
        return b;
    }

    private void styleHudChip(Button b, boolean active) {
        if (active) {
            b.setTextColor(Color.WHITE);
            b.setBackground(UiKit.rounded(this, Color.parseColor("#E11D48"), Color.parseColor("#F43F5E"), 99f));
        } else {
            b.setTextColor(Color.parseColor("#F8FAFC"));
            b.setBackground(UiKit.rounded(this, Color.argb(190, 27, 31, 42), Color.argb(150, 42, 47, 61), 99f));
        }
    }

    private void toggleFsKeyboardBar(Boolean forceState) {
        if (fsKbBar == null) return;
        boolean show = forceState != null ? forceState : (fsKbBar.getVisibility() != View.VISIBLE);
        fsKbBar.setVisibility(show ? View.VISIBLE : View.GONE);
        styleHudChip(fsKbBtn, show);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (show) {
            fsKbInput.requestFocus();
            ui.postDelayed(() -> {
                if (imm != null) imm.showSoftInput(fsKbInput, InputMethodManager.SHOW_IMPLICIT);
            }, 80);
        } else {
            if (imm != null) imm.hideSoftInputFromWindow(fsKbInput.getWindowToken(), 0);
            applyImmersiveBars(isFullscreen);
        }
    }

    private void applyImmersiveBars(boolean immersive) {
        View decor = getWindow().getDecorView();
        if (immersive) {
            decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
            if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
                getWindow().getInsetsController().hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                getWindow().getInsetsController().setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            int vis = UiKit.LIGHT ? (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : 0;
            decor.setSystemUiVisibility(vis);
            if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
                getWindow().getInsetsController().show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            }
        }
    }

    private void enterFullscreenMirror() {
        isFullscreen = true;
        mainChrome.setVisibility(View.GONE);
        fsOverlay.setVisibility(View.VISIBLE);
        fsScreenView.setPcSize(pcScreenW, pcScreenH);
        applyImmersiveBars(true);
        if (!screenStreaming) {
            screenStreaming = true;
            if (screenToggleBtn != null) screenToggleBtn.setText("Stop Mirror");
            ui.post(screenPoller);
        } else {
            fetchScreenOnce(null);
        }
    }

    private void exitFullscreenMirror() {
        isFullscreen = false;
        toggleFsKeyboardBar(false);
        fsOverlay.setVisibility(View.GONE);
        mainChrome.setVisibility(View.VISIBLE);
        if (isLandscape) {
            isLandscape = false;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
        applyImmersiveBars(false);
    }

    @Override
    public void onBackPressed() {
        if (isFullscreen) {
            exitFullscreenMirror();
            return;
        }
        super.onBackPressed();
    }

    private void handleMirrorTap(int pcX, int pcY, int button, int action) {
        String body = "{\"x\":" + pcX + ",\"y\":" + pcY + ",\"button\":" + button + "}";
        PcApi.postAsync(this, "/api/input/mouse/abs", body);
        if (action == 3) {
            // Double-click: second left click right after positioning
            ui.postDelayed(() -> PcApi.postAsync(this, "/api/input/mouse/button", "{\"button\":\"left\",\"action\":\"click\"}"), 55);
        }
        ui.postDelayed(() -> fetchScreenOnce(null), 110);
        if (isFullscreen && autoKbEnabled && button == 0 && action == 0) {
            ui.postDelayed(() -> {
                new Thread(() -> {
                    try {
                        JSONObject meta = PcApi.fetchScreenMeta(this);
                        if (meta.optBoolean("is_text_cursor", false)) {
                            ui.post(() -> toggleFsKeyboardBar(true));
                        }
                    } catch (Exception ignored) {}
                }).start();
            }, 130);
        }
    }

    private View buildSystemTab() {
        ScrollView sv = new ScrollView(this);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(this, 12f);
        wrap.setPadding(p, p, p, p);

        LinearLayout powerCard = UiKit.card(this);
        powerCard.addView(UiKit.sectionTitle(this, "POWER & WAKE-ON-LAN"));
        powerCard.addView(UiKit.row(this,
            UiKit.btn(this, "Lock PC", v -> PcApi.runActionAsync(this, "power:lock")),
            UiKit.btn(this, "Monitor Off", v -> PcApi.runActionAsync(this, "power:monitor_off"))
        ));
        powerCard.addView(UiKit.row(this,
            UiKit.btn(this, "Sleep", v -> PcApi.runActionAsync(this, "power:sleep")),
            UiKit.btn(this, "Hibernate", v -> PcApi.runActionAsync(this, "power:hibernate"))
        ));
        powerCard.addView(UiKit.row(this,
            UiKit.primaryBtn(this, "Wake-on-LAN", v -> showWolDialog()),
            UiKit.dangerBtn(this, "Log Off", v -> PcApi.runActionAsync(this, "power:logoff"))
        ));
        wrap.addView(powerCard);

        LinearLayout hwCard = UiKit.card(this);
        hwCard.addView(UiKit.sectionTitle(this, "ANDROID HARDWARE & AUTOMATION"));
        hwCard.addView(UiKit.row(this,
            UiKit.btn(this, "IR Blaster", v -> showIrDialog()),
            UiKit.btn(this, "NFC Tags", v -> showNfcDialog()),
            UiKit.btn(this, "Voice Cmd", v -> startVoiceCommand())
        ));
        CheckBox hwVol = new CheckBox(this);
        hwVol.setText("Use phone volume buttons for PC volume");
        hwVol.setTextColor(UiKit.FG);
        hwVol.setChecked(PcApi.isHwVolumeEnabled(this));
        hwVol.setOnCheckedChangeListener((cb, checked) -> PcApi.setHwVolumeEnabled(this, checked));
        hwCard.addView(hwVol);
        wrap.addView(hwCard);

        wrap.addView(UiKit.themeCard(this, idx -> {
            if (idx == UiKit.themeIndex(this)) return;
            UiKit.setTheme(this, idx);
            recreate();
        }));

        // Non-intrusive, voluntary support elements
        wrap.addView(UiKit.gofundmeSupportCard(this, v -> {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GOFUNDME_URL)));
        }));
        wrap.addView(UiKit.kofiSupportCard(this, v -> {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(KOFI_URL)));
        }));

        LinearLayout connCard = UiKit.card(this);
        connCard.addView(UiKit.sectionTitle(this, "CONNECTION"));
        connCard.addView(UiKit.row(this,
            UiKit.btn(this, "Scan LAN / Pair", v -> showConnectDialog()),
            UiKit.dangerBtn(this, "Unpair Token", v -> {
                PcApi.setToken(this, PcApi.currentHost(this), "");
                toast("Cleared saved pairing token");
                showPairPinDialog();
            })
        ));
        wrap.addView(connCard);

        sv.addView(wrap);
        return sv;
    }

    private void checkConnectionAndLoad() {
        PcApi.Host host = PcApi.currentHost(this);
        if (host.ip.isEmpty()) {
            pcSubView.setText("Tap Connect to find your PC");
            return;
        }
        new Thread(() -> {
            try {
                JSONObject h = PcApi.requestJson(host, "GET", "/api/health", null);
                if (!host.isCurrent(this)) return;
                if (h.optBoolean("ok", false)) {
                    pcScreenW = h.optInt("screen_width", 1920);
                    pcScreenH = h.optInt("screen_height", 1200);
                    String hostname = h.optString("hostname", "Bloody Remote");
                    ui.post(() -> {
                        if (!host.isCurrent(this)) return;
                        PcApi.saveHost(this, host.ip, host.port, hostname);
                        if (screenView != null) screenView.setPcSize(pcScreenW, pcScreenH);
                        if (fsScreenView != null) fsScreenView.setPcSize(pcScreenW, pcScreenH);
                        statusDot.setBackground(UiKit.rounded(this, UiKit.OK, 0, 99f));
                        pcTitleView.setText(hostname);
                        pcSubView.setText(PcApi.getIp(this) + " · " + pcScreenW + "×" + pcScreenH + " · UDP Fast");
                    });
                    if (PcApi.getToken(this).isEmpty()) {
                        ui.post(this::showPairPinDialog);
                    } else {
                        loadRemotes();
                    }
                    return;
                }
            } catch (Exception ignored) {}
            ui.post(() -> {
                if (!host.isCurrent(this)) return;
                statusDot.setBackground(UiKit.rounded(this, UiKit.DANGER, 0, 99f));
                pcSubView.setText("Offline — tap Connect to scan LAN");
            });
        }).start();
    }

    private void showConnectDialog() {
        toast("Scanning LAN for Bloody Remote servers...");
        new Thread(() -> {
            List<PcApi.DiscoveredPc> found = PcApi.discoverLan(900);
            ui.post(() -> {
                List<String> items = new ArrayList<>();
                for (PcApi.DiscoveredPc p : found) items.add(p.name + "  (" + p.ip + ":" + p.port + ")");
                items.add("Enter IP manually...");
                if (!PcApi.getIp(this).isEmpty()) items.add("Enter 6-digit Pairing PIN...");
                new AlertDialog.Builder(this)
                    .setTitle("Bloody Remote Servers on LAN")
                    .setItems(items.toArray(new String[0]), (d, which) -> {
                        if (which < found.size()) {
                            PcApi.DiscoveredPc sel = found.get(which);
                            PcApi.saveHost(this, sel.ip, sel.port, sel.name);
                            checkConnectionAndLoad();
                        } else if (which == found.size()) {
                            showManualIpDialog();
                        } else {
                            showPairPinDialog();
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
            });
        }).start();
    }

    private void showManualIpDialog() {
        EditText input = new EditText(this);
        input.setHint("192.168.1.10:9520");
        if (!PcApi.getIp(this).isEmpty()) input.setText(PcApi.getIp(this) + ":" + PcApi.getPort(this));
        new AlertDialog.Builder(this)
            .setTitle("PC IP:Port")
            .setView(input)
            .setPositiveButton("Connect", (d, w) -> {
                String raw = input.getText().toString().trim().replace("http://", "");
                String ip = raw;
                int port = PcApi.DEFAULT_PORT;
                int c = raw.indexOf(':');
                if (c > 0) {
                    ip = raw.substring(0, c);
                    try { port = Integer.parseInt(raw.substring(c + 1)); } catch (NumberFormatException invalid) { port = 0; }
                }
                if (!ip.matches("[a-zA-Z0-9][a-zA-Z0-9.-]*") || port < 1 || port > 65535) {
                    toast("Enter a host name or IPv4 address and a port from 1 to 65535");
                    return;
                }
                PcApi.saveHost(this, ip, port, ip);
                checkConnectionAndLoad();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showPairPinDialog() {
        PcApi.Host host = PcApi.currentHost(this);
        if (host.ip.isEmpty()) { showConnectDialog(); return; }
        EditText pinInput = new EditText(this);
        pinInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        pinInput.setHint("6-digit PIN from PC server");
        new AlertDialog.Builder(this)
            .setTitle("Pair with " + PcApi.getPcName(this))
            .setView(pinInput)
            .setPositiveButton("Pair", (d, w) -> {
                String pin = pinInput.getText().toString().trim();
                if (!pin.matches("[0-9]{6}")) { toast("Enter the six digits shown on your PC"); return; }
                new Thread(() -> {
                    try {
                        JSONObject body = new JSONObject();
                        body.put("pin", pin);
                        body.put("device", android.os.Build.MODEL);
                        JSONObject res = PcApi.requestJson(host, "POST", "/api/pair", body.toString());
                        if (res.optBoolean("ok", false)) {
                            if (!PcApi.setToken(this, host, res.getString("token"))) return;
                            ui.post(() -> {
                                toast("Paired!");
                                loadRemotes();
                            });
                        } else {
                            ui.post(() -> toast("Invalid PIN"));
                        }
                    } catch (Exception e) {
                        ui.post(() -> toast("Pair failed: " + e.getMessage()));
                    }
                }).start();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void loadRemotes() {
        new Thread(() -> {
            try {
                JSONObject res = PcApi.requestJson(this, "GET", "/api/remotes", null);
                if (res.optInt("_http_status", 0) == 401) {
                    ui.post(this::showPairPinDialog);
                    return;
                }
                JSONArray arr = res.optJSONArray("remotes");
                if (arr != null) {
                    remotesCache = arr;
                    ui.post(this::renderRemotesList);
                }
            } catch (Exception ignored) {}
        }).start();
    }

    private void renderRemotesList() {
        remotesListBox.removeAllViews();
        for (int i = 0; i < remotesCache.length(); i++) {
            JSONObject r = remotesCache.optJSONObject(i);
            if (r == null || !"grid".equals(r.optString("kind"))) continue;
            LinearLayout card = UiKit.card(this);
            ((LinearLayout.LayoutParams) card.getLayoutParams()).bottomMargin = UiKit.dp(this, 8f);
            TextView t = new TextView(this);
            t.setText(r.optString("name"));
            t.setTextColor(UiKit.FG);
            t.setTextSize(15f);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(t);
            TextView d = new TextView(this);
            d.setText(r.optString("description"));
            d.setTextColor(UiKit.MUTED);
            d.setTextSize(12f);
            card.addView(d);
            card.setOnClickListener(v -> openRemoteDetail(r));
            remotesListBox.addView(card);
        }
    }

    private void openRemoteDetail(JSONObject r) {
        remotesListBox.setVisibility(View.GONE);
        remoteDetailBox.setVisibility(View.VISIBLE);
        remoteDetailTitle.setText(r.optString("name"));
        remoteDetailGrid.removeAllViews();
        JSONArray rows = r.optJSONArray("rows");
        if (rows == null) return;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject rowObj = rows.optJSONObject(i);
            JSONArray btns = rowObj != null ? rowObj.optJSONArray("buttons") : null;
            if (btns == null || btns.length() == 0) continue;
            View[] views = new View[btns.length()];
            for (int j = 0; j < btns.length(); j++) {
                JSONObject b = btns.optJSONObject(j);
                String label = b.optString("label");
                String action = b.optString("action");
                views[j] = UiKit.btn(this, label, v -> PcApi.runActionAsync(this, action));
            }
            remoteDetailGrid.addView(UiKit.row(this, views));
        }
    }

    private void loadFiles(String path) {
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("path", path != null ? path : "");
                JSONObject res = PcApi.requestJson(this, "POST", "/api/files/list", body.toString());
                if (res.optInt("_http_status", 0) == 401) {
                    ui.post(this::showPairPinDialog);
                    return;
                }
                curFilePath = res.optString("path", "");
                curFileParent = res.optString("parent", "");
                JSONArray entries = res.optJSONArray("entries");
                ui.post(() -> {
                    filesPathView.setText(curFilePath.isEmpty() ? "Drives" : curFilePath);
                    filesListBox.removeAllViews();
                    if (entries == null) return;
                    for (int i = 0; i < entries.length(); i++) {
                        JSONObject f = entries.optJSONObject(i);
                        boolean isDir = f.optBoolean("is_dir", false);
                        String name = f.optString("name");
                        String fullPath = f.optString("path");
                        Button rowBtn = UiKit.btn(this, (isDir ? "[DIR]  " : "        ") + name, v -> {
                            if (isDir) loadFiles(fullPath);
                            else {
                                try {
                                    JSONObject ob = new JSONObject();
                                    ob.put("path", fullPath);
                                    PcApi.postAsync(this, "/api/files/open", ob.toString());
                                    toast("Opening " + name);
                                } catch (Exception ignored) {}
                            }
                        });
                        rowBtn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        lp.bottomMargin = UiKit.dp(this, 6f);
                        rowBtn.setLayoutParams(lp);
                        filesListBox.addView(rowBtn);
                    }
                });
            } catch (Exception ignored) {}
        }).start();
    }

    private void toggleScreenStream() {
        if (screenStreaming) stopScreenStream();
        else {
            screenStreaming = true;
            screenToggleBtn.setText("Stop Mirror");
            ui.post(screenPoller);
        }
    }

    private void stopScreenStream() {
        screenStreaming = false;
        ui.removeCallbacks(screenPoller);
        if (screenToggleBtn != null) screenToggleBtn.setText("Start Live Mirror");
    }

    private void fetchScreenOnce(Runnable onDone) {
        final boolean hiRes = isFullscreen
            || (screenView != null && screenView.getZoomScale() > 1.15f)
            || (fsScreenView != null && fsScreenView.getZoomScale() > 1.15f);
        final int w = hiRes ? 1280 : 960;
        final int q = hiRes ? 72 : 65;
        new Thread(() -> {
            try {
                Bitmap bmp = PcApi.fetchScreenFrame(this, w, q);
                if (bmp != null) ui.post(() -> {
                    if (screenView != null) screenView.setFrame(bmp);
                    if (fsScreenView != null) fsScreenView.setFrame(bmp);
                });
            } catch (Exception ignored) {}
            if (onDone != null) ui.post(onDone);
        }).start();
    }

    private void pullClipboard(EditText target) {
        new Thread(() -> {
            try {
                JSONObject res = PcApi.requestJson(this, "GET", "/api/clipboard", null);
                String txt = res.optString("text", "");
                ui.post(() -> {
                    target.setText(txt);
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("PC Clipboard", txt));
                    toast("Pulled PC clipboard");
                });
            } catch (Exception ignored) {}
        }).start();
    }

    private void pushClipboard(EditText source) {
        String txt = source.getText().toString();
        if (txt.isEmpty()) {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).getText();
                if (cs != null) txt = cs.toString();
            }
        }
        if (txt.isEmpty()) { toast("Nothing to push"); return; }
        try {
            JSONObject j = new JSONObject();
            j.put("text", txt);
            PcApi.postAsync(this, "/api/clipboard", j.toString());
            toast("Sent to PC clipboard");
        } catch (Exception ignored) {}
    }

    private void showWolDialog() {
        EditText input = new EditText(this);
        input.setHint("AA:BB:CC:DD:EE:FF");
        input.setText(PcApi.getMac(this));
        new AlertDialog.Builder(this)
            .setTitle("Wake-on-LAN (PC MAC Address)")
            .setView(input)
            .setPositiveButton("Send Magic Packet", (d, w) -> {
                String mac = input.getText().toString().trim();
                PcApi.setMac(this, mac);
                new Thread(() -> {
                    boolean ok = PcApi.sendWakeOnLan(mac);
                    ui.post(() -> toast(ok ? "Wake-on-LAN sent!" : "Invalid MAC address"));
                }).start();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void startVoiceCommand() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say: play, pause, mute, volume up, lock, sleep, or type ...");
        try { startActivityForResult(i, REQ_VOICE); }
        catch (Exception e) { toast("Speech recognizer unavailable"); }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) dispatchVoice(matches.get(0));
        }
    }

    private void dispatchVoice(String raw) {
        String cmd = raw.toLowerCase(Locale.US).trim();
        if (cmd.startsWith("type ")) PcApi.sendTextAsync(this, raw.substring(5));
        else if (cmd.contains("play") || cmd.contains("pause")) PcApi.runActionAsync(this, "key:media_play_pause");
        else if (cmd.contains("mute")) PcApi.runActionAsync(this, "key:volume_mute");
        else if (cmd.contains("volume up") || cmd.contains("louder")) PcApi.runActionAsync(this, "key:volume_up");
        else if (cmd.contains("volume down") || cmd.contains("quieter")) PcApi.runActionAsync(this, "key:volume_down");
        else if (cmd.contains("next")) PcApi.runActionAsync(this, "key:media_next");
        else if (cmd.contains("previous") || cmd.contains("back")) PcApi.runActionAsync(this, "key:media_prev");
        else if (cmd.contains("lock")) PcApi.runActionAsync(this, "power:lock");
        else if (cmd.contains("sleep")) PcApi.runActionAsync(this, "power:sleep");
        else PcApi.sendTextAsync(this, raw);
        toast("Voice -> " + raw);
    }

    private void showIrDialog() {
        ConsumerIrManager ir = (ConsumerIrManager) getSystemService(CONSUMER_IR_SERVICE);
        if (ir == null || !ir.hasIrEmitter()) { toast("No IR blaster on this device"); return; }
        String[] presets = { "TV Power (NEC 38kHz)", "TV Vol+ (NEC 38kHz)", "TV Vol- (NEC 38kHz)", "TV Mute (NEC 38kHz)" };
        int[][] patterns = {
            { 9000, 4500, 560, 560, 560, 1690, 560, 560, 560, 1690, 560 },
            { 9000, 4500, 560, 1690, 560, 560, 560, 560, 560, 1690, 560 },
            { 9000, 4500, 560, 1690, 560, 1690, 560, 560, 560, 560, 560 },
            { 9000, 4500, 560, 560, 560, 560, 560, 1690, 560, 1690, 560 }
        };
        new AlertDialog.Builder(this)
            .setTitle("IR Blaster Actions")
            .setItems(presets, (d, which) -> {
                ir.transmit(38000, patterns[which]);
                toast("Sent IR: " + presets[which]);
            })
            .setNegativeButton("Close", null)
            .show();
    }

    private static final String[] NFC_ACTIONS = {
        "key:media_play_pause", "key:volume_mute", "power:lock", "power:sleep", "combo:win+d"
    };

    private void showNfcDialog() {
        if (nfcAdapter == null) { toast("NFC not supported"); return; }
        String[] actions = NFC_ACTIONS;
        new AlertDialog.Builder(this)
            .setTitle("Write Action to NFC Tag")
            .setItems(actions, (d, which) -> {
                pendingNfcWriteAction = actions[which];
                toast("Tap an NFC tag to bind: " + pendingNfcWriteAction);
            })
            .setNegativeButton("Cancel", (d, w) -> pendingNfcWriteAction = null)
            .show();
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        String act = intent.getAction();
        if ("com.pcremote.app.QUICK_ACTION".equals(act)) {
            String cmd = intent.getStringExtra("action");
            if ("key:media_play_pause".equals(cmd) || "key:volume_mute".equals(cmd) || "power:lock".equals(cmd)) {
                PcApi.runActionAsync(this, cmd);
            }
            return;
        }
        Parcelable tag = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG);
        if (tag instanceof Tag && pendingNfcWriteAction != null) {
            writeNfcTag((Tag) tag, pendingNfcWriteAction);
            pendingNfcWriteAction = null;
            return;
        }
        if (NfcAdapter.ACTION_NDEF_DISCOVERED.equals(act)) {
            Parcelable[] rawMsgs = intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES);
            if (rawMsgs != null && rawMsgs.length > 0 && rawMsgs[0] instanceof NdefMessage) {
                NdefMessage msg = (NdefMessage) rawMsgs[0];
                if (msg.getRecords().length > 0) {
                    NdefRecord record = msg.getRecords()[0];
                    if (!"application/vnd.pcremote.action".equals(record.toMimeType())) return;
                    String payload = new String(record.getPayload(), StandardCharsets.UTF_8);
                    if (!java.util.Arrays.asList(NFC_ACTIONS).contains(payload)) return;
                    PcApi.runActionAsync(this, payload);
                    toast("NFC -> " + payload);
                }
            }
        }
    }

    private void writeNfcTag(Tag tag, String action) {
        try {
            Ndef ndef = Ndef.get(tag);
            if (ndef == null) { toast("Tag does not support NDEF"); return; }
            ndef.connect();
            NdefRecord rec = NdefRecord.createMime("application/vnd.pcremote.action", action.getBytes(StandardCharsets.UTF_8));
            ndef.writeNdefMessage(new NdefMessage(new NdefRecord[]{ rec }));
            ndef.close();
            toast("Wrote NFC tag: " + action);
        } catch (Exception e) { toast("NFC write failed: " + e.getMessage()); }
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
}
