package com.thundermc.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URL;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

public class MainActivity extends Activity implements BiometricHelper.Callback {

    private static final String PREFS = "thunder_remote_prefs";
    private static final String KEY_ALIAS = "thunder_remote_bio_aes";
    private static final String DEFAULT_URL = "http://192.168.1.15:8765";
    private static final String DEFAULT_MAC = "30:9C:23:16:22:A2";
    private static final String DEFAULT_BROADCAST = "192.168.1.255";
    private static final long WAKE_TIMEOUT_MS = 95_000L;
    private static final long WOL_RESEND_WINDOW_MS = 28_000L;

    private SharedPreferences prefs;
    private WebView webView;
    private ScrollView launcherScroll;
    private TextView statusText;
    private TextView bootPhaseText;
    private TextView wolInfoText;
    private TextView targetMetaText;
    private ProgressBar spinner;
    private ProgressBar bootProgressBar;
    private Button wakeBtn;
    private Button resendWolBtn;
    private Button retryBtn;

    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicInteger sessionToken = new AtomicInteger(0);

    private volatile boolean pollingWake = false;
    private volatile boolean pcPowerDetected = false;
    private boolean updateCheckedThisSession = false;
    private boolean hasLaunchedOnce = false;
    private int bootProgress = 0;
    private long wakeStartElapsedMs = 0L;
    private long lastWolBurstElapsedMs = 0L;
    private String pendingBioPwd = "";

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable roundedBox(int fillColor, int strokeColor, int strokeDp, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) {
            gd.setStroke(dp(strokeDp), strokeColor);
        }
        return gd;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window win = getWindow();
        win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        win.setStatusBarColor(Color.parseColor("#080B10"));
        win.setNavigationBarColor(Color.parseColor("#080B10"));

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        migratePlaintextBiometricIfNeeded();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#080B10"));

        buildLauncherView();
        buildWebView();

        root.addView(launcherScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        root.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        hasLaunchedOnce = true;
        checkAndConnect(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!hasLaunchedOnce) return;
        // If user returns from background while WebView is shown, verify PC is still reachable
        if (webView != null && webView.getVisibility() == View.VISIBLE && !pollingWake) {
            final String urlStr = getTargetUrl();
            executor.execute(() -> {
                boolean alive = isServerAlive(urlStr);
                if (!alive) {
                    handler.post(() -> {
                        if (!pollingWake && !isFinishing()) {
                            showOfflineState("El PC no responde en " + urlStr + ".\nPuedes encenderlo ahora por Wake-on-LAN.");
                        }
                    });
                }
            });
        }
    }

    private void buildLauncherView() {
        launcherScroll = new ScrollView(this);
        launcherScroll.setFillViewport(true);
        launcherScroll.setBackgroundColor(Color.parseColor("#080B10"));

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(dp(20), dp(28), dp(20), dp(28));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(22), dp(26), dp(22), dp(22));
        card.setBackground(roundedBox(
                Color.parseColor("#121822"),
                Color.parseColor("#263245"),
                1,
                20
        ));
        LinearLayout.LayoutParams lpCard = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        outer.addView(card, lpCard);

        // Brand badge
        TextView badge = new TextView(this);
        badge.setText(">_");
        badge.setTextColor(Color.parseColor("#080B10"));
        badge.setBackground(roundedBox(Color.parseColor("#FEEB00"), 0, 0, 12));
        badge.setTextSize(20);
        badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpBadge = new LinearLayout.LayoutParams(dp(52), dp(52));
        card.addView(badge, lpBadge);

        TextView title = new TextView(this);
        title.setText("THUNDER REMOTE");
        title.setTextColor(Color.parseColor("#EEF2F8"));
        title.setTextSize(19);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(16), 0, dp(4));
        card.addView(title);

        targetMetaText = new TextView(this);
        targetMetaText.setTextColor(Color.parseColor("#768499"));
        targetMetaText.setTextSize(11.5f);
        targetMetaText.setTypeface(Typeface.MONOSPACE);
        targetMetaText.setGravity(Gravity.CENTER);
        targetMetaText.setBackground(roundedBox(Color.parseColor("#0B0F16"), Color.parseColor("#1D2736"), 1, 10));
        targetMetaText.setPadding(dp(12), dp(7), dp(12), dp(7));
        LinearLayout.LayoutParams lpMeta = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpMeta.setMargins(0, dp(8), 0, dp(16));
        card.addView(targetMetaText, lpMeta);
        refreshTargetMetaLabel();

        statusText = new TextView(this);
        statusText.setText("Comprobando conexion con tu PC...");
        statusText.setTextColor(Color.parseColor("#C2CEDE"));
        statusText.setTextSize(14);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(2), 0, dp(10));
        card.addView(statusText);

        bootPhaseText = new TextView(this);
        bootPhaseText.setText("");
        bootPhaseText.setTextColor(Color.parseColor("#FEEB00"));
        bootPhaseText.setTextSize(12.5f);
        bootPhaseText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bootPhaseText.setGravity(Gravity.CENTER);
        bootPhaseText.setPadding(0, 0, 0, dp(10));
        bootPhaseText.setVisibility(View.GONE);
        card.addView(bootPhaseText);

        bootProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bootProgressBar.setMax(100);
        bootProgressBar.setProgress(0);
        bootProgressBar.setProgressDrawable(buildStyledProgressDrawable());
        bootProgressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams lpProg = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(8));
        lpProg.setMargins(0, 0, 0, dp(14));
        card.addView(bootProgressBar, lpProg);

        wolInfoText = new TextView(this);
        wolInfoText.setText("");
        wolInfoText.setTextColor(Color.parseColor("#768499"));
        wolInfoText.setTextSize(11f);
        wolInfoText.setTypeface(Typeface.MONOSPACE);
        wolInfoText.setGravity(Gravity.CENTER);
        wolInfoText.setPadding(0, 0, 0, dp(14));
        wolInfoText.setVisibility(View.GONE);
        card.addView(wolInfoText);

        spinner = new ProgressBar(this);
        LinearLayout.LayoutParams lpSpin = new LinearLayout.LayoutParams(dp(34), dp(34));
        lpSpin.setMargins(0, dp(4), 0, dp(18));
        card.addView(spinner, lpSpin);

        wakeBtn = new Button(this);
        wakeBtn.setText("ENCENDER PC (WoL) Y CONECTAR");
        wakeBtn.setAllCaps(false);
        wakeBtn.setTextSize(14.5f);
        wakeBtn.setBackground(roundedBox(Color.parseColor("#FEEB00"), 0, 0, 12));
        wakeBtn.setTextColor(Color.parseColor("#080B10"));
        wakeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        wakeBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
        wakeBtn.setVisibility(View.GONE);
        wakeBtn.setOnClickListener(v -> triggerWakeAndPoll());
        LinearLayout.LayoutParams lpWake = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpWake.setMargins(0, 0, 0, dp(10));
        card.addView(wakeBtn, lpWake);

        resendWolBtn = new Button(this);
        resendWolBtn.setText("Reenviar senal Wake-on-LAN");
        resendWolBtn.setAllCaps(false);
        resendWolBtn.setTextSize(13.5f);
        resendWolBtn.setBackground(roundedBox(Color.parseColor("#1D2636"), Color.parseColor("#FEEB00"), 1, 12));
        resendWolBtn.setTextColor(Color.parseColor("#FEEB00"));
        resendWolBtn.setTypeface(Typeface.DEFAULT_BOLD);
        resendWolBtn.setPadding(dp(14), dp(11), dp(14), dp(11));
        resendWolBtn.setVisibility(View.GONE);
        resendWolBtn.setOnClickListener(v -> sendWolBurstAsync(true));
        LinearLayout.LayoutParams lpResend = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpResend.setMargins(0, 0, 0, dp(10));
        card.addView(resendWolBtn, lpResend);

        retryBtn = new Button(this);
        retryBtn.setText("Reintentar conexion");
        retryBtn.setAllCaps(false);
        retryBtn.setTextSize(13.5f);
        retryBtn.setBackground(roundedBox(Color.parseColor("#182130"), Color.parseColor("#2B384E"), 1, 12));
        retryBtn.setTextColor(Color.parseColor("#EEF2F8"));
        retryBtn.setTypeface(Typeface.DEFAULT_BOLD);
        retryBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        retryBtn.setVisibility(View.GONE);
        retryBtn.setOnClickListener(v -> checkAndConnect(false));
        LinearLayout.LayoutParams lpRetry = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpRetry.setMargins(0, 0, 0, dp(10));
        card.addView(retryBtn, lpRetry);

        Button cfgBtn = new Button(this);
        cfgBtn.setText("Configurar IP / MAC / Broadcast");
        cfgBtn.setAllCaps(false);
        cfgBtn.setTextSize(12.5f);
        cfgBtn.setBackground(roundedBox(Color.parseColor("#0E131B"), Color.parseColor("#1F2A3B"), 1, 10));
        cfgBtn.setTextColor(Color.parseColor("#94A3B8"));
        cfgBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
        cfgBtn.setOnClickListener(v -> showSettingsDialog());
        LinearLayout.LayoutParams lpCfg = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        card.addView(cfgBtn, lpCfg);

        launcherScroll.addView(outer);
    }

    private Drawable buildStyledProgressDrawable() {
        GradientDrawable bg = roundedBox(Color.parseColor("#1B2433"), 0, 0, 6);
        GradientDrawable fg = roundedBox(Color.parseColor("#FEEB00"), 0, 0, 6);
        ClipDrawable clip = new ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{bg, clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        return ld;
    }

    private void refreshTargetMetaLabel() {
        if (targetMetaText == null) return;
        String wifiTag = findWifiNetwork() != null ? "Wi-Fi OK" : "Sin Wi-Fi LAN";
        targetMetaText.setText(getTargetUrl() + "\nMAC " + getMac() + " · " + wifiTag);
    }

    private void buildWebView() {
        webView = new WebView(this);
        webView.setVisibility(View.GONE);
        webView.setBackgroundColor(Color.parseColor("#080B10"));
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new ThunderWebClient(this));
        webView.addJavascriptInterface(new JsBridge(this), "ThunderNative");
    }

    private static class JsBridge {
        private final MainActivity act;
        JsBridge(MainActivity act) { this.act = act; }

        @JavascriptInterface
        public void sendTestWol(final String mac, final String bcast, final String unicastIp) {
            act.sendTestWolFromJs(mac, bcast, unicastIp);
        }

        @JavascriptInterface
        public boolean hasBiometricSupport() {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
        }

        @JavascriptInterface
        public boolean hasSavedBiometricCreds() {
            return act.hasSavedBiometricPassword();
        }

        @JavascriptInterface
        public void savePasswordForBiometric(final String pwd) {
            act.saveBiometricPassword(pwd);
        }

        @JavascriptInterface
        public void promptBiometricLogin() {
            act.runOnUiThread(act::launchBiometricPrompt);
        }

        @JavascriptInterface
        public void copyToClipboard(final String text) {
            act.runOnUiThread(() -> {
                try {
                    ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("ThunderRemote", text == null ? "" : text));
                    }
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void openNativeSettings() {
            act.runOnUiThread(act::showSettingsDialog);
        }
    }

    // =========================================================
    // ENCRYPTED BIOMETRIC CREDENTIAL STORAGE (AndroidKeyStore)
    // =========================================================
    private SecretKey getOrCreateBioKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) {
            return (SecretKey) ks.getKey(KEY_ALIAS, null);
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return kg.generateKey();
    }

    private void migratePlaintextBiometricIfNeeded() {
        String legacy = prefs.getString("bio_pwd", "");
        if (legacy != null && !legacy.isEmpty()) {
            saveBiometricPassword(legacy);
            prefs.edit().remove("bio_pwd").apply();
        }
    }

    boolean hasSavedBiometricPassword() {
        String enc = prefs.getString("bio_pwd_enc", "");
        String iv = prefs.getString("bio_pwd_iv", "");
        if (enc != null && !enc.isEmpty() && iv != null && !iv.isEmpty()) return true;
        String legacy = prefs.getString("bio_pwd", "");
        return legacy != null && !legacy.isEmpty();
    }

    void saveBiometricPassword(String pwd) {
        if (pwd == null || pwd.isEmpty()) return;
        try {
            SecretKey key = getOrCreateBioKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(pwd.getBytes("UTF-8"));
            prefs.edit()
                    .putString("bio_pwd_enc", Base64.encodeToString(ct, Base64.NO_WRAP))
                    .putString("bio_pwd_iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                    .remove("bio_pwd")
                    .apply();
        } catch (Exception ignored) {
            // Fallback only if KeyStore is unavailable on a specific ROM
            prefs.edit().putString("bio_pwd", pwd).apply();
        }
    }

    private String loadBiometricPassword() {
        String enc = prefs.getString("bio_pwd_enc", "");
        String ivStr = prefs.getString("bio_pwd_iv", "");
        if (enc != null && !enc.isEmpty() && ivStr != null && !ivStr.isEmpty()) {
            try {
                SecretKey key = getOrCreateBioKey();
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                byte[] iv = Base64.decode(ivStr, Base64.NO_WRAP);
                byte[] ct = Base64.decode(enc, Base64.NO_WRAP);
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
                return new String(cipher.doFinal(ct), "UTF-8");
            } catch (Exception ignored) {
                return "";
            }
        }
        return prefs.getString("bio_pwd", "");
    }

    void launchBiometricPrompt() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        final String savedPwd = loadBiometricPassword();
        if (savedPwd == null || savedPwd.isEmpty()) {
            new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                    .setTitle("Huella no configurada")
                    .setMessage("Inicia sesion una vez con tu contrasena para activar el acceso rapido con huella.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        pendingBioPwd = savedPwd;
        BiometricHelper.authenticate(this, this);
    }

    @Override
    public void onBiometricSuccess() {
        final String pwd = pendingBioPwd;
        pendingBioPwd = "";
        handler.post(() -> webView.evaluateJavascript(
                "if(window.__onBiometricUnlock){window.__onBiometricUnlock(" + JSONObject.quote(pwd) + ");}",
                null
        ));
    }

    @Override
    public void onBiometricError(final String message) {
        pendingBioPwd = "";
        handler.post(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
    }

    // =========================================================
    // RESILIENT WAKE-ON-LAN ENGINE (Wi-Fi Bound + Multi-Target Burst)
    // =========================================================
    private Network findWifiNetwork() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return null;
            Network[] networks = cm.getAllNetworks();
            if (networks == null) return null;
            for (Network net : networks) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return net;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String detectLocalWifiBroadcast() {
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                String n = nif.getName() == null ? "" : nif.getName().toLowerCase();
                if (!n.contains("wlan") && !n.contains("wifi") && !n.contains("eth")) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress addr = ia.getAddress();
                    InetAddress bcast = ia.getBroadcast();
                    if (addr instanceof Inet4Address && bcast != null) {
                        String bStr = bcast.getHostAddress();
                        if (bStr != null && !bStr.isEmpty() && !bStr.equals("0.0.0.0")) {
                            return bStr;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return "";
    }

    private static class WolBurstResult {
        int sentCount = 0;
        boolean boundWifi = false;
        String targetsSummary = "";
        String lastError = "";
    }

    private WolBurstResult sendWolBurst(String mac, String bcast, String unicastIp, int rounds) {
        WolBurstResult res = new WolBurstResult();
        byte[] packet;
        try {
            byte[] macBytes = parseMac(mac);
            packet = new byte[6 + 16 * macBytes.length];
            for (int i = 0; i < 6; i++) packet[i] = (byte) 0xFF;
            for (int i = 6; i < packet.length; i += macBytes.length) {
                System.arraycopy(macBytes, 0, packet, i, macBytes.length);
            }
        } catch (Exception e) {
            res.lastError = e.getMessage();
            return res;
        }

        Set<String> targets = new LinkedHashSet<>();
        String detectedBcast = detectLocalWifiBroadcast();
        if (bcast != null && !bcast.trim().isEmpty()) targets.add(bcast.trim());
        if (!detectedBcast.isEmpty()) targets.add(detectedBcast);
        targets.add("255.255.255.255");
        if (unicastIp != null && !unicastIp.trim().isEmpty()) targets.add(unicastIp.trim());

        Network wifiNet = findWifiNetwork();
        int[] ports = new int[]{9, 7};
        StringBuilder summary = new StringBuilder();
        for (String t : targets) {
            if (summary.length() > 0) summary.append(", ");
            summary.append(t);
        }
        res.targetsSummary = summary.toString();

        for (int r = 0; r < rounds; r++) {
            for (String ipStr : targets) {
                for (int port : ports) {
                    boolean sentWifi = false;
                    if (wifiNet != null) {
                        try (DatagramSocket s = new DatagramSocket()) {
                            wifiNet.bindSocket(s);
                            s.setBroadcast(true);
                            InetAddress address = InetAddress.getByName(ipStr);
                            s.send(new DatagramPacket(packet, packet.length, address, port));
                            res.sentCount++;
                            res.boundWifi = true;
                            sentWifi = true;
                        } catch (Exception e) {
                            res.lastError = e.getMessage();
                        }
                    }
                    if (!sentWifi) {
                        try (DatagramSocket s = new DatagramSocket()) {
                            s.setBroadcast(true);
                            InetAddress address = InetAddress.getByName(ipStr);
                            s.send(new DatagramPacket(packet, packet.length, address, port));
                            res.sentCount++;
                        } catch (Exception e) {
                            res.lastError = e.getMessage();
                        }
                    }
                }
            }
            if (r + 1 < rounds) {
                try { Thread.sleep(130); } catch (InterruptedException ignored) { break; }
            }
        }
        return res;
    }

    void sendTestWolFromJs(final String mac, final String bcast, final String unicastIp) {
        executor.execute(() -> sendWolBurst(mac, bcast, unicastIp, 2));
    }

    private static class ThunderWebClient extends WebViewClient {
        private final MainActivity act;
        ThunderWebClient(MainActivity act) { this.act = act; }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request != null && request.isForMainFrame()) {
                act.showOfflineState("Conexion perdida con el PC (" + act.getTargetUrl() + ")");
            }
        }
    }

    private static String normalizeUrl(String raw) {
        if (raw == null) return DEFAULT_URL;
        String s = raw.trim();
        if (s.isEmpty()) return DEFAULT_URL;
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            s = "http://" + s;
        }
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String normalizeMac(String raw) {
        if (raw == null) return DEFAULT_MAC;
        String clean = raw.replaceAll("[^0-9a-fA-F]", "").toUpperCase();
        if (clean.length() == 12) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12; i += 2) {
                if (i > 0) sb.append(':');
                sb.append(clean.substring(i, i + 2));
            }
            return sb.toString();
        }
        return raw.trim().toUpperCase();
    }

    private String getTargetUrl() {
        return normalizeUrl(prefs.getString("url", DEFAULT_URL));
    }

    private String getMac() {
        return normalizeMac(prefs.getString("mac", DEFAULT_MAC));
    }

    private String getBroadcast() {
        String b = prefs.getString("bcast", DEFAULT_BROADCAST);
        return (b == null || b.trim().isEmpty()) ? DEFAULT_BROADCAST : b.trim();
    }

    private void checkAndConnect(boolean fromWakeLoop) {
        final int token = sessionToken.incrementAndGet();
        if (!fromWakeLoop) {
            pollingWake = false;
            pcPowerDetected = false;
            bootProgress = 0;
            refreshTargetMetaLabel();
            spinner.setVisibility(View.VISIBLE);
            bootProgressBar.setVisibility(View.GONE);
            bootPhaseText.setVisibility(View.GONE);
            wolInfoText.setVisibility(View.GONE);
            statusText.setTextColor(Color.parseColor("#C2CEDE"));
            wakeBtn.setVisibility(View.GONE);
            resendWolBtn.setVisibility(View.GONE);
            retryBtn.setVisibility(View.GONE);
            statusText.setText("Conectando con tu PC...");
        }
        final String urlStr = getTargetUrl();
        executor.execute(() -> {
            boolean reachable = isServerAlive(urlStr);
            handler.post(() -> {
                if (token != sessionToken.get()) return;
                if (reachable) {
                    pollingWake = false;
                    openWebUi(urlStr);
                } else if (!fromWakeLoop) {
                    showOfflineState("PC apagado o ThunderRemote no responde.");
                }
            });
        });
    }

    private void openWebUi(String urlStr) {
        launcherScroll.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(urlStr);
        checkApkUpdate(urlStr);
    }

    private void showOfflineState(String msg) {
        sessionToken.incrementAndGet();
        pollingWake = false;
        refreshTargetMetaLabel();
        webView.setVisibility(View.GONE);
        launcherScroll.setVisibility(View.VISIBLE);
        spinner.setVisibility(View.GONE);
        bootProgressBar.setVisibility(View.GONE);
        bootPhaseText.setVisibility(View.GONE);
        wolInfoText.setVisibility(View.GONE);
        resendWolBtn.setVisibility(View.GONE);
        statusText.setTextColor(Color.parseColor("#C2CEDE"));
        wakeBtn.setVisibility(View.VISIBLE);
        retryBtn.setVisibility(View.VISIBLE);
        statusText.setText(msg);
    }

    private boolean isServerAlive(String baseUrl) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(normalizeUrl(baseUrl) + "/api/auth/status");
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(1200);
            conn.setReadTimeout(1200);
            conn.setRequestMethod("GET");
            int code = conn.getResponseCode();
            return code == 200 || code == 401 || code == 403;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void sendWolBurstAsync(final boolean showToastFeedback) {
        final String mac = getMac();
        final String bcast = getBroadcast();
        final String targetHost = extractHost(getTargetUrl());
        lastWolBurstElapsedMs = SystemClock.elapsedRealtime();

        executor.execute(() -> {
            final WolBurstResult r = sendWolBurst(mac, bcast, targetHost, 3);
            handler.post(() -> {
                if (isFinishing()) return;
                wolInfoText.setVisibility(View.VISIBLE);
                if (r.sentCount > 0) {
                    String via = r.boundWifi ? "Wi-Fi LAN" : "Red por defecto";
                    wolInfoText.setTextColor(Color.parseColor("#768499"));
                    wolInfoText.setText("WoL enviado (" + r.sentCount + " paquetes via " + via + ")");
                    if (showToastFeedback) {
                        Toast.makeText(MainActivity.this, "Rafaga WoL reenviada (" + via + ")", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    wolInfoText.setTextColor(Color.parseColor("#FCA5A5"));
                    wolInfoText.setText("Error WoL: " + (r.lastError == null ? "Sin red Wi-Fi" : r.lastError));
                }
            });
        });
    }

    private void triggerWakeAndPoll() {
        final int token = sessionToken.incrementAndGet();
        pollingWake = true;
        pcPowerDetected = false;
        bootProgress = 0;
        wakeStartElapsedMs = SystemClock.elapsedRealtime();

        refreshTargetMetaLabel();
        spinner.setVisibility(View.VISIBLE);
        bootProgressBar.setVisibility(View.GONE);
        bootPhaseText.setVisibility(View.VISIBLE);
        bootPhaseText.setText("Enviando rafaga Wake-on-LAN...");
        wolInfoText.setVisibility(View.VISIBLE);
        wolInfoText.setTextColor(Color.parseColor("#768499"));
        wolInfoText.setText("Conectando por Wi-Fi local...");
        statusText.setTextColor(Color.parseColor("#EEF2F8"));
        statusText.setText("Encendiendo PC...");
        wakeBtn.setVisibility(View.GONE);
        resendWolBtn.setVisibility(View.VISIBLE);
        retryBtn.setVisibility(View.VISIBLE);

        sendWolBurstAsync(false);
        scheduleWakePoll(token);
    }

    private String extractHost(String urlStr) {
        try {
            String host = new URL(normalizeUrl(urlStr)).getHost();
            return host == null ? "" : host.trim();
        } catch (Exception e) {
            return "";
        }
    }

    private boolean isPcNetworkAlive(String host) {
        if (host == null || host.isEmpty()) return false;
        try {
            if (InetAddress.getByName(host).isReachable(300)) {
                return true;
            }
        } catch (Exception ignored) {}
        int[] probePorts = new int[]{8765, 445, 135};
        for (int port : probePorts) {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(host, port), 280);
                return true;
            } catch (ConnectException ce) {
                return true;
            } catch (Exception ignored) {}
        }
        return false;
    }

    private void scheduleWakePoll(final int token) {
        if (!pollingWake || token != sessionToken.get()) return;
        final long elapsedMs = SystemClock.elapsedRealtime() - wakeStartElapsedMs;
        if (elapsedMs > WAKE_TIMEOUT_MS) {
            pollingWake = false;
            showOfflineState("El PC tardo mas de " + (WAKE_TIMEOUT_MS / 1000) + "s en responder.\nVerifica Wi-Fi local, cable Ethernet y que Windows haya iniciado sesion.");
            return;
        }

        // Auto-resend Magic Packet every 4.5s during initial window while PC has not responded yet
        if (!pcPowerDetected && elapsedMs < WOL_RESEND_WINDOW_MS
                && (SystemClock.elapsedRealtime() - lastWolBurstElapsedMs) >= 4500L) {
            sendWolBurstAsync(false);
        }

        handler.postDelayed(() -> {
            if (!pollingWake || token != sessionToken.get()) return;
            final String urlStr = getTargetUrl();
            final String host = extractHost(urlStr);
            executor.execute(() -> {
                boolean up = isServerAlive(urlStr);
                boolean netAlive = up || pcPowerDetected || isPcNetworkAlive(host);
                handler.post(() -> {
                    if (!pollingWake || token != sessionToken.get()) return;
                    long secNow = (SystemClock.elapsedRealtime() - wakeStartElapsedMs) / 1000L;
                    if (up) {
                        pollingWake = false;
                        statusText.setText("PC encendido y listo");
                        statusText.setTextColor(Color.parseColor("#22C55E"));
                        spinner.setVisibility(View.GONE);
                        resendWolBtn.setVisibility(View.GONE);
                        bootProgressBar.setVisibility(View.VISIBLE);
                        bootProgressBar.setProgress(100);
                        bootPhaseText.setVisibility(View.VISIBLE);
                        bootPhaseText.setText("Conectando... 100%");
                        handler.postDelayed(() -> {
                            if (token == sessionToken.get() && !isFinishing()) {
                                openWebUi(urlStr);
                            }
                        }, 300);
                    } else {
                        if (netAlive) {
                            if (!pcPowerDetected) {
                                pcPowerDetected = true;
                                bootProgress = 22;
                            } else {
                                bootProgress = Math.min(94, bootProgress + 4);
                            }
                            statusText.setText("PC detectado en red");
                            statusText.setTextColor(Color.parseColor("#22C55E"));
                            spinner.setVisibility(View.GONE);
                            resendWolBtn.setVisibility(View.GONE);
                            bootProgressBar.setVisibility(View.VISIBLE);
                            bootProgressBar.setProgress(bootProgress);
                            bootPhaseText.setVisibility(View.VISIBLE);
                            bootPhaseText.setText("Iniciando ThunderRemote... " + bootProgress + "% (" + secNow + "s)");
                        } else {
                            statusText.setText("Esperando encendido del PC... (" + secNow + "s)");
                            bootPhaseText.setText("Aguardando BIOS, Windows y red LAN...");
                        }
                        scheduleWakePoll(token);
                    }
                });
            });
        }, 900);
    }

    private byte[] parseMac(String macStr) {
        String clean = macStr == null ? "" : macStr.replaceAll("[^0-9a-fA-F]", "");
        if (clean.length() != 12) throw new IllegalArgumentException("MAC invalida: " + macStr);
        byte[] bytes = new byte[6];
        for (int i = 0; i < 6; i++) {
            bytes[i] = (byte) Integer.parseInt(clean.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }

    private TextView buildDialogLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#94A3B8"));
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(0, dp(10), 0, dp(4));
        return tv;
    }

    private EditText buildDialogInput(String value, String hint, int inputType) {
        EditText et = new EditText(this);
        et.setText(value);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#566378"));
        et.setTextColor(Color.parseColor("#EEF2F8"));
        et.setTextSize(14f);
        et.setTypeface(Typeface.MONOSPACE);
        et.setInputType(inputType);
        et.setBackground(roundedBox(Color.parseColor("#0B0F16"), Color.parseColor("#2B384E"), 1, 10));
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        return et;
    }

    private void showSettingsDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));

        box.addView(buildDialogLabel("URL DEL SERVIDOR (ETHERNET / TAILSCALE)"));
        final EditText etUrl = buildDialogInput(getTargetUrl(), "http://192.168.1.15:8765", InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(etUrl);

        box.addView(buildDialogLabel("MAC ETHERNET DEL PC"));
        final EditText etMac = buildDialogInput(getMac(), "30:9C:23:16:22:A2", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        box.addView(etMac);

        box.addView(buildDialogLabel("BROADCAST LAN"));
        final EditText etBcast = buildDialogInput(getBroadcast(), "192.168.1.255", InputType.TYPE_CLASS_TEXT);
        box.addView(etBcast);

        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Ajustes de Conexion")
                .setView(box)
                .setPositiveButton("Guardar", (d, w) -> {
                    String newUrl = normalizeUrl(etUrl.getText().toString());
                    String newMac = normalizeMac(etMac.getText().toString());
                    String newBcast = etBcast.getText().toString().trim();
                    if (newBcast.isEmpty()) newBcast = DEFAULT_BROADCAST;
                    prefs.edit()
                            .putString("url", newUrl)
                            .putString("mac", newMac)
                            .putString("bcast", newBcast)
                            .apply();
                    refreshTargetMetaLabel();
                    checkAndConnect(false);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView.getVisibility() == View.VISIBLE && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        sessionToken.incrementAndGet();
        pollingWake = false;
        executor.shutdownNow();
        super.onDestroy();
    }

    private void checkApkUpdate(final String baseUrl) {
        if (updateCheckedThisSession) return;
        updateCheckedThisSession = true;
        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
                long localVer = Build.VERSION.SDK_INT >= 28 ? pInfo.getLongVersionCode() : pInfo.versionCode;
                URL u = new URL(normalizeUrl(baseUrl) + "/api/apk/version");
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(2500);
                conn.setReadTimeout(2500);
                if (conn.getResponseCode() != 200) return;

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject json = new JSONObject(sb.toString());
                if (!json.optBoolean("available", false)) return;
                int serverVer = json.optInt("versionCode", 0);
                final String verName = json.optString("versionName", String.valueOf(serverVer));
                final String expectedSha = json.optString("sha256", "");
                if (serverVer > localVer) {
                    handler.post(() -> {
                        if (isFinishing()) return;
                        new AlertDialog.Builder(MainActivity.this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                                .setTitle("Actualizacion ThunderRemote")
                                .setMessage("Hay una nueva version (v" + verName + ") disponible en tu PC. ¿Descargar e instalar ahora?")
                                .setPositiveButton("Actualizar", (d, w) -> downloadAndInstallApk(baseUrl, expectedSha))
                                .setNegativeButton("Luego", null)
                                .show();
                    });
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private void downloadAndInstallApk(final String baseUrl, final String expectedSha) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                    .setTitle("Permiso requerido")
                    .setMessage("Activa 'Permitir desde esta fuente' para que ThunderRemote pueda instalarse a si misma.")
                    .setPositiveButton("Abrir ajustes", (d, w) -> {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
            return;
        }
        final AlertDialog progDlg = new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Descargando actualizacion...")
                .setMessage("Descargando ThunderRemote.apk desde tu PC...")
                .setCancelable(false)
                .show();

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL u = new URL(normalizeUrl(baseUrl) + "/download/ThunderRemote.apk");
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(15000);
                if (conn.getResponseCode() != 200) throw new Exception("HTTP " + conn.getResponseCode());

                File outFile = new File(getFilesDir(), "update.apk");
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        fos.write(buf, 0, n);
                        md.update(buf, 0, n);
                    }
                }

                if (expectedSha != null && !expectedSha.isEmpty()) {
                    byte[] digest = md.digest();
                    StringBuilder hex = new StringBuilder();
                    for (byte b : digest) hex.append(String.format("%02x", b));
                    if (!hex.toString().equalsIgnoreCase(expectedSha)) {
                        outFile.delete();
                        throw new Exception("SHA-256 no coincide");
                    }
                }

                handler.post(() -> {
                    progDlg.dismiss();
                    Uri apkUri = Uri.parse("content://com.thundermc.remote.fileprovider/update.apk");
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                });
            } catch (Exception e) {
                handler.post(() -> {
                    progDlg.dismiss();
                    new AlertDialog.Builder(MainActivity.this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                            .setTitle("Error al actualizar")
                            .setMessage("No se pudo descargar/verificar el APK: " + e.getMessage())
                            .setPositiveButton("OK", null)
                            .show();
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }
}
