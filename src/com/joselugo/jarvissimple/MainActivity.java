package com.joselugo.jarvissimple;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * JARVIS Simple: launcher sencillo y práctico con estética tipo iOS 27 original.
 * Sin anuncios, sin cuentas, sin analítica. Todo local salvo abrir enlaces.
 */
public class MainActivity extends Activity {

    // ---------- Estado ----------
    private boolean workMode = false;
    private String searchQuery = "";
    private boolean torchOn = false;
    private String torchCameraId = null;
    private boolean stopwatchRunning = false;
    private long stopwatchStart = 0L;
    private long stopwatchElapsed = 0L;
    private long timerEndAt = 0L;
    private boolean timerRunning = false;
    private String currentScreen = "home";
    private String theme = "rojo"; // "rojo" | "nieve"
    private WallpaperView wallpaperView;
    private AnalogClockView analogClock;
    private boolean snowWeather = false;
    private long downloadId = -1L;
    private boolean updateReceiverRegistered = false;

    private FrameLayout root;
    private LinearLayout content;
    private TextView islandText;
    private TextView clockWidgetTime;
    private TextView clockWidgetDate;
    private LinearLayout gridContainer;
    private TextView stopwatchView;
    private TextView timerView;
    private TextView clockBigView;
    private TextView statusTime;
    private TextView weatherTemp;
    private TextView weatherCond;
    private TextView weatherSun;
    private TextView batteryPct;
    private BatteryView batteryIcon;
    private TextView widgetWeekday;
    private TextView widgetDayNum;
    private boolean weatherLoading = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private static class AppItem {
        final String name; final int c1; final int c2; final String icon; final String action;
        final int glyph;
        AppItem(String name, int c1, int c2, String icon, String action) {
            this(name, c1, c2, icon, action, Color.WHITE);
        }
        AppItem(String name, int c1, int c2, String icon, String action, int glyph) {
            this.name = name; this.c1 = c1; this.c2 = c2; this.icon = icon;
            this.action = action; this.glyph = glyph;
        }
    }

    private final List<AppItem> basicApps = new ArrayList<>();
    private final List<AppItem> workApps = new ArrayList<>();
    private final List<AppItem> homeApps = new ArrayList<>();
    private final List<AppItem> workHomeApps = new ArrayList<>();
    private final List<AppItem> snowApps = new ArrayList<>();
    private final List<AppItem> workSnowApps = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        prefs = getSharedPreferences("jarvis_simple", MODE_PRIVATE);
        workMode = prefs.getBoolean("workMode", false);
        theme = prefs.getString("theme", "rojo");
        buildAppLists();

        root = new FrameLayout(this);
        wallpaperView = new WallpaperView(this);
        root.addView(wallpaperView,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        if ("nieve".equals(theme)) showLockScreen(); else showHome();
        handler.post(ticker);
        checkForUpdate(false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        showHome();
    }

    @Override
    public void onBackPressed() {
        if ("lock".equals(currentScreen)) {
            // La pantalla tipo bloqueo se abre deslizando o con su botón.
        } else if (!"home".equals(currentScreen)) {
            showHome();
        }
        // En Inicio no se cierra: es el launcher.
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            tick();
            handler.postDelayed(this, 250);
        }
    };

    private void tick() {
        Date now = new Date();
        if ("home".equals(currentScreen)) {
            if (statusTime != null) {
                statusTime.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now));
            }
            if (widgetWeekday != null) {
                widgetWeekday.setText(new SimpleDateFormat("EEEE", new Locale("es", "CO"))
                        .format(now).toUpperCase(new Locale("es", "CO")));
                widgetDayNum.setText(new SimpleDateFormat("d", Locale.getDefault()).format(now));
            }
            updateBattery();
            if (analogClock != null) analogClock.invalidate();
        }
        if ("lock".equals(currentScreen) && clockBigView != null) {
            clockBigView.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now));
        }
        if (clockBigView != null && "clock".equals(currentScreen)) {
            clockBigView.setText(new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now));
        }
        if (stopwatchView != null && "clock".equals(currentScreen)) {
            stopwatchView.setText(formatDuration(currentStopwatch()));
        }
        if (timerRunning) {
            long left = timerEndAt - System.currentTimeMillis();
            if (left <= 0) {
                timerRunning = false;
                onTimerFinished();
            } else if (timerView != null && "clock".equals(currentScreen)) {
                timerView.setText(formatDuration(left));
            }
        }
        updateIsland();
    }

    private long currentStopwatch() {
        return stopwatchElapsed + (stopwatchRunning
                ? System.currentTimeMillis() - stopwatchStart : 0L);
    }

    private void updateIsland() {
        if (islandText == null) return;
        String s;
        if (timerRunning) {
            s = "Temporizador  " + formatDuration(Math.max(0, timerEndAt - System.currentTimeMillis()));
        } else if (stopwatchRunning) {
            s = "Cronómetro  " + formatDuration(currentStopwatch());
        } else if (torchOn) {
            s = "Linterna encendida";
        } else {
            s = "JARVIS";
        }
        if (!s.equals(islandText.getText().toString())) islandText.setText(s);
    }

    private String formatDuration(long ms) {
        long totalSec = ms / 1000;
        long h = totalSec / 3600, m = (totalSec % 3600) / 60, s = totalSec % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    private String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---------- Utilidades de UI ----------
    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable glass(int radiusDp, int alpha) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(Color.argb(Math.min(255, alpha + 70), 24, 20, 28));
        g.setStroke(Math.max(1, dp(1)), Color.argb(110, 255, 255, 255));
        return g;
    }

    private GradientDrawable gradient(int c1, int c2, int radiusDp) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(Math.max(1, dp(1)), Color.argb(90, 255, 255, 255));
        return g;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private LinearLayout.LayoutParams lpMargins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private Button glassButton(String label, int sp) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(sp);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setBackground(glass(18, 70));
        b.setMinHeight(dp(56));
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    /** Fondo de la referencia: mitad izquierda roja, mitad derecha hueso, textura rugosa. */
    private class WallpaperView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        WallpaperView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if ("nieve".equals(theme)) { drawSnowWallpaper(canvas, w, h, paint); return; }
            // Mitad izquierda: rojo intenso con leve degradado vertical
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{0xFFE0231C, 0xFFC8101A, 0xFFA80D16},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w / 2f, h, paint);
            // Mitad derecha: blanco hueso
            paint.setShader(new LinearGradient(w / 2f, 0, w, h,
                    new int[]{0xFFF2EFE9, 0xFFE7E2D8, 0xFFDCD5C8},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(w / 2f, 0, w, h, paint);
            paint.setShader(null);
            // Textura tipo pared/papel: pinceladas cortas deterministas
            Random rnd = new Random(20261228L);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 2600; i++) {
                float x = rnd.nextFloat() * w;
                float y = rnd.nextFloat() * h;
                float len = 6 + rnd.nextFloat() * 26;
                float ang = (rnd.nextFloat() - 0.5f) * 0.9f;
                boolean left = x < w / 2f;
                int alpha = 14 + rnd.nextInt(30);
                paint.setColor(left
                        ? (rnd.nextBoolean() ? Color.argb(alpha, 255, 120, 110)
                                             : Color.argb(alpha, 90, 0, 8))
                        : (rnd.nextBoolean() ? Color.argb(alpha, 255, 255, 255)
                                             : Color.argb(alpha, 120, 112, 96)));
                paint.setStrokeWidth(1f + rnd.nextFloat() * 2.2f);
                canvas.drawLine(x, y, x + (float) Math.cos(ang) * len,
                        y + (float) Math.sin(ang) * len, paint);
            }
            // Sombra suave en la división central
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(w / 2f - dp(14), 0, w / 2f + dp(6), 0,
                    new int[]{Color.TRANSPARENT, Color.argb(70, 60, 0, 0), Color.TRANSPARENT},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(w / 2f - dp(14), 0, w / 2f + dp(6), h, paint);
            paint.setShader(null);
        }
    }

    private void drawSnowWallpaper(Canvas canvas, int w, int h, Paint paint) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFFDCE9F5, 0xFFB9CFE8, 0xFF9FB9DC},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        // Resplandor rosado a la derecha, como en la referencia
        paint.setShader(new RadialGradient(w * 0.95f, h * 0.42f, w * 0.75f,
                new int[]{Color.argb(150, 255, 170, 175), Color.TRANSPARENT},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        // Dunas de nieve suaves en la parte baja
        paint.setColor(Color.argb(90, 255, 255, 255));
        Path dune = new Path();
        dune.moveTo(0, h * 0.86f);
        dune.quadTo(w * 0.35f, h * 0.78f, w * 0.7f, h * 0.88f);
        dune.quadTo(w * 0.9f, h * 0.93f, w, h * 0.9f);
        dune.lineTo(w, h); dune.lineTo(0, h); dune.close();
        canvas.drawPath(dune, paint);
    }

    /** Reloj analógico en vivo del tema Nieve. */
    private class AnalogClockView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        AnalogClockView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) * 0.46f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            canvas.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 60; i++) {
                double a = i * Math.PI / 30;
                boolean hour = i % 5 == 0;
                p.setColor(hour ? Color.rgb(30, 34, 44) : Color.rgb(170, 178, 192));
                p.setStrokeWidth(hour ? r * 0.035f : r * 0.016f);
                float r1 = r * (hour ? 0.84f : 0.9f);
                canvas.drawLine(cx + (float) Math.sin(a) * r1, cy - (float) Math.cos(a) * r1,
                        cx + (float) Math.sin(a) * r * 0.95f,
                        cy - (float) Math.cos(a) * r * 0.95f, p);
            }
            Calendar cal = Calendar.getInstance();
            double sec = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000.0;
            double min = cal.get(Calendar.MINUTE) + sec / 60.0;
            double hour = (cal.get(Calendar.HOUR) % 12) + min / 60.0;
            p.setColor(Color.rgb(25, 28, 38));
            p.setStrokeWidth(r * 0.07f);
            double ha = hour * Math.PI / 6;
            canvas.drawLine(cx, cy, cx + (float) Math.sin(ha) * r * 0.52f,
                    cy - (float) Math.cos(ha) * r * 0.52f, p);
            p.setStrokeWidth(r * 0.045f);
            double ma = min * Math.PI / 30;
            canvas.drawLine(cx, cy, cx + (float) Math.sin(ma) * r * 0.78f,
                    cy - (float) Math.cos(ma) * r * 0.78f, p);
            p.setColor(Color.rgb(230, 40, 45));
            p.setStrokeWidth(r * 0.02f);
            double sa = sec * Math.PI / 30;
            canvas.drawLine(cx - (float) Math.sin(sa) * r * 0.18f,
                    cy + (float) Math.cos(sa) * r * 0.18f,
                    cx + (float) Math.sin(sa) * r * 0.85f,
                    cy - (float) Math.cos(sa) * r * 0.85f, p);
            p.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, r * 0.045f, p);
        }
    }

    /** Escena de la pantalla tipo bloqueo Nieve: sol rojo, montaña y capa roja. */
    private class LockSceneView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        LockSceneView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            // Sol rojo detrás de la hora
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(w * 0.5f, h * 0.34f, w * 0.34f,
                    new int[]{0xFFFF2A26, 0xFFE01418}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(w * 0.5f, h * 0.34f, w * 0.3f, p);
            p.setShader(null);
            // Montaña nevada (polígonos propios con sombreado)
            float base = h * 0.72f;
            float[][] peaks = {
                    {0f, 0.60f}, {0.16f, 0.47f}, {0.30f, 0.56f}, {0.44f, 0.40f},
                    {0.58f, 0.55f}, {0.72f, 0.45f}, {0.86f, 0.57f}, {1f, 0.50f}};
            Path mountain = new Path();
            mountain.moveTo(0, base);
            for (float[] pk : peaks) mountain.lineTo(w * pk[0], h * pk[1]);
            mountain.lineTo(w, base); mountain.close();
            p.setShader(new LinearGradient(0, h * 0.4f, 0, base,
                    new int[]{0xFFF4F8FC, 0xFFB9CBDE}, null, Shader.TileMode.CLAMP));
            canvas.drawPath(mountain, p);
            p.setShader(null);
            // Facetas de sombra
            p.setColor(Color.argb(70, 110, 140, 175));
            for (int i = 1; i < peaks.length - 1; i += 2) {
                Path facet = new Path();
                facet.moveTo(w * peaks[i][0], h * peaks[i][1]);
                facet.lineTo(w * peaks[i + 1][0], h * peaks[i + 1][1]);
                facet.lineTo(w * peaks[i][0] + w * 0.05f, base);
                facet.close();
                canvas.drawPath(facet, p);
            }
            // Campo de nieve con dunas
            p.setColor(Color.rgb(238, 245, 252));
            Path snow = new Path();
            snow.moveTo(0, base);
            snow.quadTo(w * 0.3f, h * 0.68f, w * 0.55f, h * 0.76f);
            snow.quadTo(w * 0.8f, h * 0.83f, w, h * 0.78f);
            snow.lineTo(w, h); snow.lineTo(0, h); snow.close();
            canvas.drawPath(snow, p);
            p.setColor(Color.argb(80, 150, 180, 215));
            Path shadow = new Path();
            shadow.moveTo(0, h * 0.84f);
            shadow.quadTo(w * 0.4f, h * 0.78f, w, h * 0.88f);
            shadow.lineTo(w, h); shadow.lineTo(0, h); shadow.close();
            canvas.drawPath(shadow, p);
            // Figura pequeña con capa roja
            float fx = w * 0.5f, fy = h * 0.80f, u = w / 100f;
            p.setColor(Color.rgb(200, 18, 24));
            Path cloak = new Path();
            cloak.moveTo(fx, fy - 9 * u);
            cloak.quadTo(fx - 5.5f * u, fy + 2 * u, fx - 6.5f * u, fy + 11 * u);
            cloak.lineTo(fx + 6.5f * u, fy + 11 * u);
            cloak.quadTo(fx + 5.5f * u, fy + 2 * u, fx, fy - 9 * u);
            cloak.close();
            canvas.drawPath(cloak, p);
            p.setColor(Color.rgb(70, 30, 28));
            canvas.drawCircle(fx, fy - 10.5f * u, 3.2f * u, p);
        }
    }

    /** Icono de batería dibujado con el nivel real. */
    private class BatteryView extends View {
        private int level = -1;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        BatteryView(Context c) { super(c); }
        void setLevel(int pct) { if (pct != level) { level = pct; invalidate(); } }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float bodyW = w * 0.86f, r = h * 0.28f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, h * 0.09f));
            p.setColor(Color.rgb(40, 16, 18));
            canvas.drawRoundRect(new RectF(2, 2, bodyW, h - 2), r, r, p);
            p.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(new RectF(bodyW + 2, h * 0.32f, w - 1, h * 0.68f),
                    r * 0.5f, r * 0.5f, p);
            if (level >= 0) {
                float inset = h * 0.16f;
                float fillW = (bodyW - inset * 2) * Math.min(100, level) / 100f;
                p.setColor(level <= 20 ? Color.rgb(200, 30, 30) : Color.rgb(0, 190, 130));
                if (fillW > 4) {
                    canvas.drawRoundRect(new RectF(inset, inset, inset + fillW, h - inset),
                            r * 0.6f, r * 0.6f, p);
                }
            }
        }
    }

    /** Icono squircle con glifo propio dibujado en Canvas (sin recursos de terceros). */
    private class IconView extends View {
        private final AppItem item;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        IconView(AppItem item) { super(MainActivity.this); this.item = item; }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float r = w * 0.28f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, 0, w, h, item.c1, item.c2, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, w * 0.02f));
            p.setColor(Color.argb(120, 255, 255, 255));
            canvas.drawRoundRect(new RectF(1, 1, w - 1, h - 1), r, r, p);
            drawGlyph(canvas, w, h);
        }
        private void drawGlyph(Canvas c, float w, float h) {
            float cx = w / 2f, cy = h / 2f, u = w / 100f;
            p.setColor(item.glyph);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            String k = item.icon;
            if ("phone".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7 * u);
                android.graphics.Path path = new android.graphics.Path();
                path.moveTo(cx - 16 * u, cy - 18 * u);
                path.quadTo(cx - 18 * u, cy + 14 * u, cx + 14 * u, cy + 18 * u);
                path.lineTo(cx + 18 * u, cy + 8 * u);
                path.lineTo(cx + 6 * u, cy + 2 * u);
                path.quadTo(cx - 2 * u, cy - 4 * u, cx - 4 * u, cy - 12 * u);
                path.lineTo(cx + 4 * u, cy - 20 * u);
                path.close();
                c.drawPath(path, p);
            } else if ("chat".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 20 * u, cy - 16 * u, cx + 20 * u, cy + 10 * u),
                        10 * u, 10 * u, p);
                android.graphics.Path tail = new android.graphics.Path();
                tail.moveTo(cx - 10 * u, cy + 10 * u);
                tail.lineTo(cx - 14 * u, cy + 20 * u);
                tail.lineTo(cx + 2 * u, cy + 10 * u);
                c.drawPath(tail, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - 9 * u, cy - 3 * u, 3 * u, p);
                c.drawCircle(cx, cy - 3 * u, 3 * u, p);
                c.drawCircle(cx + 9 * u, cy - 3 * u, 3 * u, p);
            } else if ("camera".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 21 * u, cy - 13 * u, cx + 21 * u, cy + 16 * u),
                        7 * u, 7 * u, p);
                c.drawCircle(cx, cy + 2 * u, 8 * u, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx + 14 * u, cy - 7 * u, 2.6f * u, p);
            } else if ("photo".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 19 * u, cy - 17 * u, cx + 19 * u, cy + 17 * u),
                        6 * u, 6 * u, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - 8 * u, cy - 7 * u, 4 * u, p);
                android.graphics.Path m = new android.graphics.Path();
                m.moveTo(cx - 19 * u, cy + 17 * u);
                m.lineTo(cx - 4 * u, cy + 1 * u);
                m.lineTo(cx + 5 * u, cy + 9 * u);
                m.lineTo(cx + 11 * u, cy + 3 * u);
                m.lineTo(cx + 19 * u, cy + 17 * u);
                m.close();
                c.drawPath(m, p);
            } else if ("mail".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 20 * u, cy - 14 * u, cx + 20 * u, cy + 14 * u),
                        6 * u, 6 * u, p);
                android.graphics.Path v = new android.graphics.Path();
                v.moveTo(cx - 20 * u, cy - 12 * u);
                v.lineTo(cx, cy + 3 * u);
                v.lineTo(cx + 20 * u, cy - 12 * u);
                c.drawPath(v, p);
            } else if ("person".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - 10 * u, 9 * u, p);
                c.drawArc(new RectF(cx - 17 * u, cy + 2 * u, cx + 17 * u, cy + 30 * u),
                        180, 180, true, p);
            } else if ("note".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(cx - 15 * u, cy - 19 * u, cx + 15 * u, cy + 19 * u),
                        5 * u, 5 * u, p);
                p.setColor(Color.rgb(60,50,20)); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4 * u);
                c.drawLine(cx - 9 * u, cy - 9 * u, cx + 9 * u, cy - 9 * u, p);
                c.drawLine(cx - 9 * u, cy, cx + 9 * u, cy, p);
                c.drawLine(cx - 9 * u, cy + 9 * u, cx + 3 * u, cy + 9 * u, p);
            } else if ("calc".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 15 * u, cy - 19 * u, cx + 15 * u, cy + 19 * u),
                        6 * u, 6 * u, p);
                p.setStyle(Paint.Style.FILL);
                for (int i = -1; i <= 1; i++)
                    for (int j = 0; j < 3; j++)
                        c.drawCircle(cx + i * 8 * u, cy - 2 * u + j * 9 * u, 2.4f * u, p);
                c.drawRoundRect(new RectF(cx - 10 * u, cy - 15 * u, cx + 10 * u, cy - 9 * u),
                        3 * u, 3 * u, p);
            } else if ("clock".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawCircle(cx, cy, 19 * u, p);
                c.drawLine(cx, cy, cx, cy - 11 * u, p);
                c.drawLine(cx, cy, cx + 8 * u, cy + 4 * u, p);
            } else if ("calendar".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.WHITE);
                c.drawRoundRect(new RectF(cx - 18 * u, cy - 16 * u, cx + 18 * u, cy + 18 * u),
                        6 * u, 6 * u, p);
                p.setColor(item.glyph);
                c.drawRect(cx - 18 * u, cy - 16 * u, cx + 18 * u, cy - 6 * u, p);
                p.setColor(item.glyph); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5 * u);
                c.drawLine(cx - 10 * u, cy - 20 * u, cx - 10 * u, cy - 12 * u, p);
                c.drawLine(cx + 10 * u, cy - 20 * u, cx + 10 * u, cy - 12 * u, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy + 7 * u, 4 * u, p);
            } else if ("flash".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                android.graphics.Path bolt = new android.graphics.Path();
                bolt.moveTo(cx + 4 * u, cy - 21 * u);
                bolt.lineTo(cx - 11 * u, cy + 3 * u);
                bolt.lineTo(cx - 1 * u, cy + 3 * u);
                bolt.lineTo(cx - 4 * u, cy + 21 * u);
                bolt.lineTo(cx + 11 * u, cy - 3 * u);
                bolt.lineTo(cx + 1 * u, cy - 3 * u);
                bolt.close();
                c.drawPath(bolt, p);
            } else if ("globe".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5.5f * u);
                c.drawCircle(cx, cy, 19 * u, p);
                c.drawLine(cx - 19 * u, cy, cx + 19 * u, cy, p);
                c.drawArc(new RectF(cx - 9 * u, cy - 19 * u, cx + 9 * u, cy + 19 * u),
                        90, 180, false, p);
                c.drawArc(new RectF(cx - 9 * u, cy - 19 * u, cx + 9 * u, cy + 19 * u),
                        270, 180, false, p);
            } else if ("gear".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawCircle(cx, cy, 8 * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    c.drawLine(cx + (float) Math.cos(a) * 13 * u, cy + (float) Math.sin(a) * 13 * u,
                            cx + (float) Math.cos(a) * 19 * u, cy + (float) Math.sin(a) * 19 * u, p);
                }
            } else if ("sos".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(Typeface.create("sans", Typeface.BOLD));
                p.setTextSize(30 * u);
                c.drawText("SOS", cx, cy + 11 * u, p);
            } else if ("play".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                android.graphics.Path tri = new android.graphics.Path();
                tri.moveTo(cx - 9 * u, cy - 15 * u);
                tri.lineTo(cx + 16 * u, cy);
                tri.lineTo(cx - 9 * u, cy + 15 * u);
                tri.close();
                c.drawPath(tri, p);
            } else if ("music".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - 8 * u, cy + 13 * u, 7 * u, p);
                c.drawCircle(cx + 13 * u, cy + 9 * u, 7 * u, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5.5f * u);
                c.drawLine(cx - 2 * u, cy + 13 * u, cx - 2 * u, cy - 15 * u, p);
                c.drawLine(cx + 19 * u, cy + 9 * u, cx + 19 * u, cy - 19 * u, p);
                c.drawLine(cx - 2 * u, cy - 15 * u, cx + 19 * u, cy - 19 * u, p);
            } else if ("grid".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 2; i++)
                    for (int j = 0; j < 2; j++)
                        c.drawRoundRect(new RectF(cx - 18 * u + i * 20 * u, cy - 18 * u + j * 20 * u,
                                cx - 2 * u + i * 20 * u, cy - 2 * u + j * 20 * u), 5 * u, 5 * u, p);
            } else if ("store".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 16 * u, cy - 8 * u, cx + 16 * u, cy + 19 * u),
                        6 * u, 6 * u, p);
                c.drawArc(new RectF(cx - 9 * u, cy - 20 * u, cx + 9 * u, cy + 2 * u),
                        180, 180, false, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - 7 * u, cy + 2 * u, 2.6f * u, p);
                c.drawCircle(cx + 7 * u, cy + 2 * u, 2.6f * u, p);
            } else if ("pin".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                android.graphics.Path pin = new android.graphics.Path();
                pin.moveTo(cx, cy + 21 * u);
                pin.quadTo(cx - 17 * u, cy + 2 * u, cx - 15 * u, cy - 8 * u);
                pin.arcTo(new RectF(cx - 15 * u, cy - 22 * u, cx + 15 * u, cy + 8 * u),
                        180, 180, false);
                pin.quadTo(cx + 17 * u, cy + 2 * u, cx, cy + 21 * u);
                pin.close();
                c.drawPath(pin, p);
                p.setColor(Color.rgb(20, 20, 24));
                c.drawCircle(cx, cy - 7 * u, 6 * u, p);
            } else if ("cloud".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.rgb(255, 196, 0));
                c.drawCircle(cx + 11 * u, cy - 10 * u, 8 * u, p);
                p.setColor(Color.WHITE);
                c.drawCircle(cx - 9 * u, cy + 4 * u, 11 * u, p);
                c.drawCircle(cx + 5 * u, cy - 1 * u, 13 * u, p);
                c.drawRoundRect(new RectF(cx - 20 * u, cy + 2 * u, cx + 19 * u, cy + 15 * u),
                        7 * u, 7 * u, p);
            } else if ("compass".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.rgb(10, 132, 255));
                c.drawCircle(cx, cy, 20 * u, p);
                android.graphics.Path needle = new android.graphics.Path();
                needle.moveTo(cx + 11 * u, cy - 11 * u);
                needle.lineTo(cx + 3 * u, cy + 3 * u);
                needle.lineTo(cx - 11 * u, cy + 11 * u);
                needle.lineTo(cx - 3 * u, cy - 3 * u);
                needle.close();
                p.setColor(Color.WHITE);
                c.drawPath(needle, p);
                p.setColor(Color.rgb(255, 59, 48));
                android.graphics.Path tip = new android.graphics.Path();
                tip.moveTo(cx + 11 * u, cy - 11 * u);
                tip.lineTo(cx + 3 * u, cy + 3 * u);
                tip.lineTo(cx - 3 * u, cy - 3 * u);
                tip.close();
                c.drawPath(tip, p);
            } else if ("flower".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                int[] petals = {0xFFFF3B30, 0xFFFF9500, 0xFFFFCC02, 0xFF34C759,
                        0xFF32ADE6, 0xFFBF5AF2};
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    p.setColor(petals[i]);
                    c.drawCircle(cx + (float) Math.cos(a) * 10 * u,
                            cy + (float) Math.sin(a) * 10 * u, 8 * u, p);
                }
                p.setColor(Color.WHITE);
                c.drawCircle(cx, cy, 4.5f * u, p);
            } else if ("remind".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5.5f * u);
                int[] dots = {0xFF32ADE6, 0xFFFF9500, 0xFFFF3B30};
                for (int i = 0; i < 3; i++) {
                    float y = cy - 12 * u + i * 12 * u;
                    p.setColor(dots[i]); p.setStyle(Paint.Style.FILL);
                    c.drawCircle(cx - 14 * u, y, 3.4f * u, p);
                    p.setColor(Color.WHITE); p.setStyle(Paint.Style.STROKE);
                    c.drawLine(cx - 6 * u, y, cx + 16 * u, y, p);
                }
            } else if ("video".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 21 * u, cy - 14 * u, cx + 8 * u, cy + 14 * u),
                        7 * u, 7 * u, p);
                p.setStyle(Paint.Style.FILL);
                android.graphics.Path tri = new android.graphics.Path();
                tri.moveTo(cx + 11 * u, cy - 6 * u);
                tri.lineTo(cx + 21 * u, cy - 13 * u);
                tri.lineTo(cx + 21 * u, cy + 13 * u);
                tri.lineTo(cx + 11 * u, cy + 6 * u);
                tri.close();
                c.drawPath(tri, p);
            } else if ("heart".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                android.graphics.Path heart = new android.graphics.Path();
                heart.moveTo(cx, cy + 18 * u);
                heart.cubicTo(cx - 24 * u, cy + 2 * u, cx - 16 * u, cy - 18 * u, cx - 7 * u, cy - 18 * u);
                heart.cubicTo(cx - 2 * u, cy - 18 * u, cx, cy - 13 * u, cx, cy - 10 * u);
                heart.cubicTo(cx, cy - 13 * u, cx + 2 * u, cy - 18 * u, cx + 7 * u, cy - 18 * u);
                heart.cubicTo(cx + 16 * u, cy - 18 * u, cx + 24 * u, cy + 2 * u, cx, cy + 18 * u);
                heart.close();
                c.drawPath(heart, p);
            } else if ("wallet".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawRoundRect(new RectF(cx - 20 * u, cy - 14 * u, cx + 20 * u, cy + 15 * u),
                        7 * u, 7 * u, p);
                c.drawLine(cx - 20 * u, cy - 5 * u, cx + 20 * u, cy - 5 * u, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx + 11 * u, cy + 6 * u, 3.4f * u, p);
            } else if ("folder".equals(k)) {
                p.setStyle(Paint.Style.FILL);
                android.graphics.Path folder = new android.graphics.Path();
                folder.moveTo(cx - 20 * u, cy + 15 * u);
                folder.lineTo(cx - 20 * u, cy - 13 * u);
                folder.lineTo(cx - 6 * u, cy - 13 * u);
                folder.lineTo(cx - 1 * u, cy - 6 * u);
                folder.lineTo(cx + 20 * u, cy - 6 * u);
                folder.lineTo(cx + 20 * u, cy + 15 * u);
                folder.close();
                c.drawPath(folder, p);
            } else if ("search".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6.5f * u);
                c.drawCircle(cx - 5 * u, cy - 5 * u, 13 * u, p);
                c.drawLine(cx + 5 * u, cy + 5 * u, cx + 18 * u, cy + 18 * u, p);
            } else if ("bell".equals(k)) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                android.graphics.Path bell = new android.graphics.Path();
                bell.moveTo(cx - 14 * u, cy + 12 * u);
                bell.quadTo(cx - 14 * u, cy - 12 * u, cx, cy - 16 * u);
                bell.quadTo(cx + 14 * u, cy - 12 * u, cx + 14 * u, cy + 12 * u);
                bell.close();
                c.drawPath(bell, p);
                c.drawLine(cx - 17 * u, cy + 15 * u, cx + 17 * u, cy + 15 * u, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy + 20 * u, 3.4f * u, p);
            } else { // núcleo JARVIS
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6 * u);
                c.drawCircle(cx, cy, 17 * u, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, 6 * u, p);
            }
        }
    }

    // ---------- Catálogo de apps ----------
    private void buildAppLists() {
        basicApps.add(new AppItem("Llamar", 0xFF34C759, 0xFF1E9E4A, "phone", "dial"));
        basicApps.add(new AppItem("WhatsApp", 0xFF25D366, 0xFF128C4B, "chat", "whatsapp"));
        basicApps.add(new AppItem("Cámara", 0xFF5E5CE6, 0xFF3634A3, "camera", "camera"));
        basicApps.add(new AppItem("Fotos", 0xFFFF9500, 0xFFFF5E3A, "photo", "photos"));
        basicApps.add(new AppItem("Mensajes", 0xFF32ADE6, 0xFF0A6CFF, "mail", "sms"));
        basicApps.add(new AppItem("Contactos", 0xFFBF5AF2, 0xFF7D2AE8, "person", "contacts"));
        basicApps.add(new AppItem("Notas", 0xFFFFCC02, 0xFFFF9500, "note", "notes"));
        basicApps.add(new AppItem("Calculadora", 0xFF636366, 0xFF1C1C1E, "calc", "calculator"));
        basicApps.add(new AppItem("Reloj", 0xFF1C1C1E, 0xFF48484A, "clock", "clock"));
        basicApps.add(new AppItem("Calendario", 0xFFFF3B30, 0xFFD70015, "calendar", "calendar"));
        basicApps.add(new AppItem("Linterna", 0xFFFFD60A, 0xFFF5A623, "flash", "torch"));
        basicApps.add(new AppItem("Internet", 0xFF64D2FF, 0xFF0A84FF, "globe", "browser"));
        basicApps.add(new AppItem("Ajustes", 0xFF8E8E93, 0xFF48484A, "gear", "settings"));
        basicApps.add(new AppItem("Emergencia", 0xFFFF453A, 0xFFB00020, "sos", "emergency"));
        basicApps.add(new AppItem("Ser inicio", 0xFFBF8A2E, 0xFF7A5410, "core", "home_role"));
        basicApps.add(new AppItem("Control", 0xFF30D5C8, 0xFF0E7C86, "grid", "control"));

        workApps.add(new AppItem("CRM Pro", 0xFFBF8A2E, 0xFF5C3D05, "core", "crm"));
        workApps.add(new AppItem("WhatsApp", 0xFF25D366, 0xFF128C4B, "chat", "whatsapp"));
        workApps.add(new AppItem("TikTok", 0xFF1C1C1E, 0xFFFE2C55, "music", "tiktok"));
        workApps.add(new AppItem("Instagram", 0xFFF58529, 0xFF8134AF, "camera", "instagram"));
        workApps.add(new AppItem("YouTube", 0xFFFF3B30, 0xFFB00020, "play", "youtube"));
        workApps.add(new AppItem("Notas", 0xFFFFCC02, 0xFFFF9500, "note", "notes"));
        workApps.add(new AppItem("Contactos", 0xFFBF5AF2, 0xFF7D2AE8, "person", "contacts"));
        workApps.add(new AppItem("Llamar", 0xFF34C759, 0xFF1E9E4A, "phone", "dial"));

        // Cuadrícula derecha estilo referencia: iconos oscuros, glifo de color propio
        int d1 = 0xFF1B1B20, d2 = 0xFF050507;
        homeApps.add(new AppItem("Tienda", d1, d2, "store", "store", 0xFF32ADE6));
        homeApps.add(new AppItem("Cámara", d1, d2, "camera", "camera", 0xFFD8D8DE));
        homeApps.add(new AppItem("YouTube", d1, d2, "play", "youtube", 0xFFFF3B30));
        homeApps.add(new AppItem("Internet", d1, d2, "globe", "browser", 0xFF64D2FF));
        homeApps.add(new AppItem("Notas", d1, d2, "note", "notes", 0xFFFFCC02));
        homeApps.add(new AppItem("Mensajes", d1, d2, "chat", "sms", 0xFF30D158));
        homeApps.add(new AppItem("Mapas", d1, d2, "pin", "maps", 0xFF0A84FF));
        homeApps.add(new AppItem("Correo", d1, d2, "mail", "gmail", 0xFFFF9500));
        homeApps.add(new AppItem("TikTok", d1, d2, "music", "tiktok", 0xFFFE2C55));
        homeApps.add(new AppItem("Clima", d1, d2, "cloud", "weather", 0xFFFFFFFF));
        homeApps.add(new AppItem("Calculadora", d1, d2, "calc", "calculator", 0xFFF5A623));
        homeApps.add(new AppItem("Ajustes", d1, d2, "gear", "settings", 0xFFC7C7CC));

        workHomeApps.add(new AppItem("CRM Pro", d1, d2, "core", "crm", 0xFFF5C542));
        workHomeApps.add(new AppItem("WhatsApp", d1, d2, "chat", "whatsapp", 0xFF30D158));
        workHomeApps.add(new AppItem("TikTok", d1, d2, "music", "tiktok", 0xFFFE2C55));
        workHomeApps.add(new AppItem("Instagram", d1, d2, "camera", "instagram", 0xFFF58529));
        workHomeApps.add(new AppItem("YouTube", d1, d2, "play", "youtube", 0xFFFF3B30));
        workHomeApps.add(new AppItem("Notas", d1, d2, "note", "notes", 0xFFFFCC02));
        workHomeApps.add(new AppItem("Contactos", d1, d2, "person", "contacts", 0xFFBF5AF2));
        workHomeApps.add(new AppItem("Llamar", d1, d2, "phone", "dial", 0xFF30D158));
        workHomeApps.add(new AppItem("Mensajes", d1, d2, "chat", "sms", 0xFF32ADE6));
        workHomeApps.add(new AppItem("Cámara", d1, d2, "camera", "camera", 0xFFD8D8DE));
        workHomeApps.add(new AppItem("Calculadora", d1, d2, "calc", "calculator", 0xFFF5A623));
        workHomeApps.add(new AppItem("Ajustes", d1, d2, "gear", "settings", 0xFFC7C7CC));

        // Tema Nieve: iconos de colores vivos, glifos propios
        snowApps.add(new AppItem("Videollamada", 0xFF34C759, 0xFF1E9E4A, "video", "videocall"));
        snowApps.add(new AppItem("Calendario", 0xFFFFFFFF, 0xFFE8ECF2, "calendar", "calendar", 0xFFFF3B30));
        snowApps.add(new AppItem("Fotos", 0xFFFFFFFF, 0xFFE8ECF2, "flower", "photos"));
        snowApps.add(new AppItem("Cámara", 0xFF48484A, 0xFF1C1C1E, "camera", "camera"));
        snowApps.add(new AppItem("Correo", 0xFF32ADE6, 0xFF0A6CFF, "mail", "gmail"));
        snowApps.add(new AppItem("Notas", 0xFFFFCC02, 0xFFFF9500, "note", "notes"));
        snowApps.add(new AppItem("Recordatorios", 0xFFFFFFFF, 0xFFE8ECF2, "remind", "reminders", 0xFF333340));
        snowApps.add(new AppItem("Reloj", 0xFF1C1C1E, 0xFF48484A, "clock", "clock"));
        snowApps.add(new AppItem("Mapas", 0xFF7ED957, 0xFF0A84FF, "pin", "maps"));
        snowApps.add(new AppItem("Clima", 0xFF64D2FF, 0xFF0A84FF, "cloud", "weather"));
        snowApps.add(new AppItem("Tienda", 0xFF32ADE6, 0xFF0A6CFF, "store", "store"));
        snowApps.add(new AppItem("Ajustes", 0xFFC7C7CC, 0xFF8E8E93, "gear", "settings", 0xFF333340));
        snowApps.add(new AppItem("Bienestar", 0xFFFFFFFF, 0xFFE8ECF2, "heart", "bienestar", 0xFFFF2D55));
        snowApps.add(new AppItem("Billetera", 0xFF1C1C1E, 0xFF48484A, "wallet", "wallet", 0xFFFFCC02));
        snowApps.add(new AppItem("Buscar", 0xFF30D5C8, 0xFF0E7C86, "search", "control"));
        snowApps.add(new AppItem("Archivos", 0xFF64D2FF, 0xFF0A84FF, "folder", "files"));

        workSnowApps.add(new AppItem("CRM Pro", 0xFFBF8A2E, 0xFF5C3D05, "core", "crm", 0xFFF5C542));
        workSnowApps.add(new AppItem("WhatsApp", 0xFF25D366, 0xFF128C4B, "chat", "whatsapp"));
        workSnowApps.add(new AppItem("TikTok", 0xFF1C1C1E, 0xFFFE2C55, "music", "tiktok"));
        workSnowApps.add(new AppItem("Instagram", 0xFFF58529, 0xFF8134AF, "camera", "instagram"));
        workSnowApps.add(new AppItem("YouTube", 0xFFFF3B30, 0xFFB00020, "play", "youtube"));
        workSnowApps.add(new AppItem("Notas", 0xFFFFCC02, 0xFFFF9500, "note", "notes"));
        workSnowApps.add(new AppItem("Contactos", 0xFFBF5AF2, 0xFF7D2AE8, "person", "contacts"));
        workSnowApps.add(new AppItem("Llamar", 0xFF34C759, 0xFF1E9E4A, "phone", "dial"));
        workSnowApps.add(new AppItem("Mensajes", 0xFF32ADE6, 0xFF0A6CFF, "chat", "sms"));
        workSnowApps.add(new AppItem("Cámara", 0xFF48484A, 0xFF1C1C1E, "camera", "camera"));
        workSnowApps.add(new AppItem("Calculadora", 0xFF636366, 0xFF1C1C1E, "calc", "calculator"));
        workSnowApps.add(new AppItem("Ajustes", 0xFFC7C7CC, 0xFF8E8E93, "gear", "settings", 0xFF333340));
    }

    // ---------- Pantalla de inicio ----------
    private void showHome() {
        if (wallpaperView != null) wallpaperView.invalidate();
        if ("nieve".equals(theme)) { showSnowHome(); return; }
        showRedHome();
    }

    private void clearHomeRefs() {
        stopwatchView = null; timerView = null; clockBigView = null;
        clockWidgetTime = null; clockWidgetDate = null; gridContainer = null;
        analogClock = null; snowWeather = false;
        weatherTemp = null; weatherCond = null; weatherSun = null;
        batteryPct = null; batteryIcon = null;
        widgetWeekday = null; widgetDayNum = null;
    }

    // Tema Rojo/Blanco (referencia 1)
    private void showRedHome() {
        currentScreen = "home";
        clearHomeRefs();
        content.removeAllViews();
        content.setPadding(dp(14), dp(8), dp(14), dp(10));

        // Barra de estado: hora a la izquierda, píldora central, indicadores a la derecha
        FrameLayout topBar = new FrameLayout(this);
        statusTime = text("--:--", 17, Color.WHITE, true);
        statusTime.setShadowLayer(5, 0, 1, Color.argb(140, 90, 0, 0));
        FrameLayout.LayoutParams timeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timeLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        timeLp.leftMargin = dp(10);
        topBar.addView(statusTime, timeLp);

        islandText = text("JARVIS", 14, Color.WHITE, true);
        islandText.setGravity(Gravity.CENTER);
        islandText.setPadding(dp(18), dp(7), dp(18), dp(7));
        GradientDrawable islandBg = new GradientDrawable();
        islandBg.setColor(Color.rgb(8, 8, 10));
        islandBg.setCornerRadius(dp(20));
        islandText.setBackground(islandBg);
        FrameLayout.LayoutParams islandLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        islandLp.gravity = Gravity.CENTER;
        topBar.addView(islandText, islandLp);

        TextView indicators = text("▂▄▆  Wi-Fi  ▭", 13, Color.rgb(45, 42, 38), true);
        FrameLayout.LayoutParams indLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        indLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        indLp.rightMargin = dp(8);
        topBar.addView(indicators, indLp);
        content.addView(topBar, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        // Fila principal: widgets a la izquierda, cuadrícula a la derecha
        LinearLayout mainRow = new LinearLayout(this);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.addView(weatherWidget(), widgetLp(true));
        leftCol.addView(batteryWidget(), widgetLp(true));
        leftCol.addView(agendaWidget(), widgetLp(false));
        LinearLayout.LayoutParams leftLp = lp(0, ViewGroup.LayoutParams.MATCH_PARENT);
        leftLp.weight = 1.04f;
        leftLp.setMargins(0, dp(4), dp(7), 0);
        mainRow.addView(leftCol, leftLp);

        LinearLayout rightGrid = new LinearLayout(this);
        rightGrid.setOrientation(LinearLayout.VERTICAL);
        List<AppItem> apps = workMode ? workHomeApps : homeApps;
        for (int i = 0; i < apps.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(appCellDark(apps.get(i), Color.rgb(52, 48, 44), 56, 14), weighted());
            if (i + 1 < apps.size()) {
                row.addView(appCellDark(apps.get(i + 1), Color.rgb(52, 48, 44), 56, 14), weighted());
            } else {
                row.addView(new View(this), weighted());
            }
            LinearLayout.LayoutParams rowLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
            rowLp.weight = 1f;
            rightGrid.addView(row, rowLp);
        }
        LinearLayout.LayoutParams rightLp = lp(0, ViewGroup.LayoutParams.MATCH_PARENT);
        rightLp.weight = 1f;
        rightLp.setMargins(dp(7), dp(2), 0, 0);
        mainRow.addView(rightGrid, rightLp);

        LinearLayout.LayoutParams mainLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        mainLp.weight = 1f;
        content.addView(mainRow, mainLp);

        // Puntos de página
        TextView dots = text("●  ○  ○  ○", 11, Color.argb(190, 70, 60, 58), false);
        dots.setGravity(Gravity.CENTER);
        content.addView(dots, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(22)));

        // Segmentado Básico / Trabajo discreto sobre el dock
        LinearLayout segmented = new LinearLayout(this);
        segmented.setOrientation(LinearLayout.HORIZONTAL);
        segmented.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable segBg = new GradientDrawable();
        segBg.setColor(Color.argb(120, 30, 24, 30));
        segBg.setCornerRadius(dp(22));
        segmented.setBackground(segBg);
        segmented.addView(segmentButton("Básico", !workMode), weighted());
        segmented.addView(segmentButton("Trabajo", workMode), weighted());
        content.addView(segmented, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(50), 30, 0, 30, 8));

        // Dock flotante ahumado: Llamar, Música, Fotos, Internet
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(12), dp(8), dp(12), dp(6));
        GradientDrawable dockBg = new GradientDrawable();
        dockBg.setColor(Color.argb(165, 38, 32, 38));
        dockBg.setCornerRadius(dp(32));
        dockBg.setStroke(Math.max(1, dp(1)), Color.argb(70, 255, 255, 255));
        dock.setBackground(dockBg);
        int d1 = 0xFF1B1B20, d2 = 0xFF050507;
        AppItem[] dockApps = {
                new AppItem("Llamar", d1, d2, "phone", "dial", 0xFF30D158),
                new AppItem("Música", d1, d2, "music", "music", 0xFFFF2D55),
                new AppItem("Fotos", d1, d2, "flower", "photos", 0xFFFFFFFF),
                new AppItem("Internet", d1, d2, "compass", "browser", 0xFFFFFFFF)
        };
        for (AppItem item : dockApps) {
            dock.addView(appCellDark(item, Color.WHITE, 56, 12), weighted());
        }
        content.addView(dock, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        tick();
        refreshWeather(false);
    }

    private LinearLayout.LayoutParams widgetLp(boolean marginBottom) {
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        p.weight = 1f;
        if (marginBottom) p.setMargins(0, 0, 0, dp(12));
        return p;
    }

    private GradientDrawable widgetBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.argb(112, 255, 158, 150));
        g.setCornerRadius(dp(26));
        g.setStroke(Math.max(1, dp(1)), Color.argb(70, 255, 255, 255));
        return g;
    }

    private LinearLayout widgetShell(String action) {
        LinearLayout w = new LinearLayout(this);
        w.setOrientation(LinearLayout.VERTICAL);
        w.setPadding(dp(15), dp(12), dp(15), dp(12));
        w.setBackground(widgetBg());
        w.setMinimumHeight(dp(56));
        w.setOnClickListener(v -> runAction(action));
        return w;
    }

    private View weatherWidget() {
        LinearLayout w = widgetShell("weather");
        int ink = Color.rgb(42, 14, 16);
        TextView place = text("◎  La Estrella", 17, ink, true);
        w.addView(place);
        weatherCond = text("Consultando el clima…", 15, ink, false);
        w.addView(weatherCond);
        LinearLayout tempRow = new LinearLayout(this);
        tempRow.setOrientation(LinearLayout.HORIZONTAL);
        tempRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView cloud = text("☁", 36, Color.WHITE, false);
        cloud.setShadowLayer(4, 0, 1, Color.argb(90, 90, 0, 0));
        tempRow.addView(cloud);
        weatherTemp = text("--°", 46, ink, false);
        weatherTemp.setTypeface(Typeface.create("sans-light", Typeface.NORMAL));
        weatherTemp.setPadding(dp(8), 0, 0, 0);
        tempRow.addView(weatherTemp);
        LinearLayout.LayoutParams tempLp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tempLp.setMargins(0, dp(2), 0, 0);
        w.addView(tempRow, tempLp);
        weatherSun = text("", 13, ink, false);
        weatherSun.setGravity(Gravity.END);
        w.addView(weatherSun, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        showCachedWeather();
        return w;
    }

    private View batteryWidget() {
        LinearLayout w = widgetShell("clock");
        int ink = Color.rgb(30, 10, 12);
        LinearLayout battRow = new LinearLayout(this);
        battRow.setOrientation(LinearLayout.HORIZONTAL);
        battRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(Color.argb(90, 120, 20, 24));
        pill.setCornerRadius(dp(16));
        battRow.setBackground(pill);
        battRow.setPadding(dp(12), dp(7), dp(12), dp(7));
        batteryIcon = new BatteryView(this);
        battRow.addView(batteryIcon, lp(dp(58), dp(28)));
        batteryPct = text("--%", 27, ink, true);
        batteryPct.setPadding(dp(12), 0, 0, 0);
        battRow.addView(batteryPct);
        w.addView(battRow, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        widgetWeekday = text("", 18, ink, true);
        widgetWeekday.setLetterSpacing(0.08f);
        widgetWeekday.setPadding(0, dp(10), 0, 0);
        w.addView(widgetWeekday);
        LinearLayout dayRow = new LinearLayout(this);
        dayRow.setOrientation(LinearLayout.HORIZONTAL);
        dayRow.setGravity(Gravity.BOTTOM);
        widgetDayNum = text("", 62, ink, true);
        dayRow.addView(widgetDayNum);
        TextView calMini = text("▦", 26, ink, false);
        calMini.setPadding(dp(10), 0, 0, dp(10));
        dayRow.addView(calMini);
        w.addView(dayRow);
        return w;
    }

    private View agendaWidget() {
        LinearLayout w = widgetShell("calendar");
        int ink = Color.rgb(42, 14, 16);
        Date now = new Date();
        Locale es = new Locale("es", "CO");
        TextView weekday = text(capitalize(new SimpleDateFormat("EEEE", es).format(now)),
                19, ink, true);
        w.addView(weekday);
        TextView date = text(new SimpleDateFormat("d / MM", Locale.getDefault()).format(now),
                36, ink, false);
        w.addView(date);
        View divider = new View(this);
        divider.setBackgroundColor(Color.argb(90, 90, 20, 24));
        w.addView(divider, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)), 0, 8, 0, 8));
        JSONArray notes = loadArray("notes");
        if (notes.length() == 0) {
            w.addView(eventLine("Sin eventos hoy", 0xFF34C759, ink));
            w.addView(eventLine("Toca para abrir el calendario", 0xFFFFCC02, ink));
        } else {
            int[] bars = {0xFF34C759, 0xFFFFCC02};
            for (int i = 0; i < Math.min(2, notes.length()); i++) {
                JSONObject note = notes.optJSONObject(i);
                String title = note != null ? note.optString("title", "Nota") : "Nota";
                w.addView(eventLine(shorten(title, 26), bars[i], ink));
            }
            if (notes.length() == 1) {
                w.addView(eventLine("Toca para abrir el calendario", 0xFFFFCC02, ink));
            }
        }
        return w;
    }

    private View eventLine(String label, int barColor, int ink) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(barColor);
        barBg.setCornerRadius(dp(3));
        bar.setBackground(barBg);
        row.addView(bar, lp(dp(5), dp(24)));
        TextView t = text(label, 16, ink, false);
        t.setPadding(dp(10), dp(3), 0, dp(3));
        t.setSingleLine(true);
        row.addView(t, weighted());
        return row;
    }


    // ---------- Tema Nieve: pantalla tipo bloqueo (referencia 2) ----------
    private void showLockScreen() {
        currentScreen = "lock";
        clearHomeRefs();
        content.removeAllViews();
        content.setPadding(0, 0, 0, 0);
        FrameLayout frame = new FrameLayout(this);
        final LockSceneView scene = new LockSceneView(this);
        frame.addView(scene, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout overlay = new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setPadding(dp(22), dp(34), dp(22), dp(18));
        Locale es = new Locale("es", "CO");
        TextView date = text(capitalize(new SimpleDateFormat("EEEE, d 'de' MMMM", es)
                .format(new Date())), 20, Color.rgb(52, 66, 88), false);
        date.setGravity(Gravity.CENTER);
        overlay.addView(date, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        clockBigView = text("--:--", 104, Color.argb(225, 255, 255, 255), true);
        clockBigView.setTypeface(Typeface.create("sans", Typeface.BOLD));
        clockBigView.setGravity(Gravity.CENTER);
        clockBigView.setShadowLayer(18, 0, 4, Color.argb(110, 190, 30, 40));
        overlay.addView(clockBigView, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        View spacer = new View(this);
        LinearLayout.LayoutParams spacerLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        spacerLp.weight = 1f;
        overlay.addView(spacer, spacerLp);

        // Tarjeta de cristal con contenido real (sin avisos inventados)
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.argb(150, 255, 255, 255));
        cardBg.setCornerRadius(dp(26));
        cardBg.setStroke(Math.max(1, dp(1)), Color.argb(160, 255, 255, 255));
        card.setBackground(cardBg);
        AppItem flower = new AppItem("Fotos", 0xFFFFFFFF, 0xFFE8ECF2, "flower", "photos");
        card.addView(new IconView(flower), lp(dp(52), dp(52)));
        LinearLayout cardText = new LinearLayout(this);
        cardText.setOrientation(LinearLayout.VERTICAL);
        cardText.setPadding(dp(14), 0, 0, 0);
        JSONArray notes = loadArray("notes");
        String cardTitle;
        String cardBody;
        if (notes.length() > 0) {
            JSONObject note = notes.optJSONObject(0);
            cardTitle = "Notas";
            cardBody = note != null ? shorten(note.optString("title", "Tu nota"), 44)
                    : "Tu nota guardada";
        } else {
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            cardTitle = hour < 12 ? "Buenos días, José"
                    : hour < 19 ? "Buenas tardes, José" : "Buenas noches, José";
            cardBody = "Tu teléfono sencillo está listo.";
        }
        cardText.addView(text(cardTitle, 17, Color.rgb(28, 36, 52), true));
        TextView bodyView = text(cardBody, 16, Color.rgb(52, 66, 88), false);
        cardText.addView(bodyView);
        card.addView(cardText, weighted());
        card.setMinimumHeight(dp(56));
        card.setOnClickListener(v -> showHome());
        overlay.addView(card, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 18));

        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setGravity(Gravity.CENTER_VERTICAL);
        Button torchBtn = circleButton("Linterna", "flash");
        torchBtn.setOnClickListener(v -> toggleTorch());
        quick.addView(torchBtn, lp(dp(72), dp(72)));
        View mid = new View(this);
        quick.addView(mid, weighted());
        Button camBtn = circleButton("Cámara", "camera");
        camBtn.setOnClickListener(v -> runAction("camera"));
        quick.addView(camBtn, lp(dp(72), dp(72)));
        overlay.addView(quick, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        Button open = new Button(this);
        open.setText("Deslizar para abrir");
        open.setTextSize(17);
        open.setAllCaps(false);
        open.setTextColor(Color.rgb(28, 36, 52));
        GradientDrawable openBg = new GradientDrawable();
        openBg.setColor(Color.argb(170, 255, 255, 255));
        openBg.setCornerRadius(dp(24));
        open.setBackground(openBg);
        open.setMinHeight(dp(56));
        open.setOnClickListener(v -> showHome());
        overlay.addView(open, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(56), 40, 16, 40, 6));
        TextView note = text("Pantalla de presentación dentro de JARVIS Simple; "
                + "no reemplaza el bloqueo de Android.", 13,
                Color.argb(200, 52, 66, 88), false);
        note.setGravity(Gravity.CENTER);
        overlay.addView(note, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Gesto: deslizar hacia arriba abre el inicio
        final float[] downY = new float[1];
        frame.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downY[0] = event.getY();
            } else if (event.getAction() == MotionEvent.ACTION_UP
                    && downY[0] - event.getY() > dp(80)) {
                showHome();
                return true;
            }
            return false;
        });
        content.addView(frame, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        tick();
    }

    private Button circleButton(String label, String glyph) {
        Button b = new Button(this);
        b.setText("flash".equals(glyph) ? "⚡" : "◎");
        b.setTextSize(26);
        b.setTextColor(Color.rgb(28, 36, 52));
        b.setContentDescription(label);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Color.argb(160, 255, 255, 255));
        g.setStroke(Math.max(1, dp(1)), Color.argb(170, 255, 255, 255));
        b.setBackground(g);
        b.setMinWidth(dp(72));
        b.setMinHeight(dp(72));
        return b;
    }

    // ---------- Tema Nieve: inicio claro (referencia 2) ----------
    private void showSnowHome() {
        currentScreen = "home";
        clearHomeRefs();
        snowWeather = true;
        content.removeAllViews();
        content.setPadding(dp(16), dp(8), dp(16), dp(10));
        int ink = Color.rgb(34, 44, 62);

        FrameLayout topBar = new FrameLayout(this);
        statusTime = text("--:--", 17, ink, true);
        FrameLayout.LayoutParams timeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timeLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        timeLp.leftMargin = dp(8);
        topBar.addView(statusTime, timeLp);
        islandText = text("JARVIS", 13, Color.WHITE, true);
        islandText.setGravity(Gravity.CENTER);
        islandText.setPadding(dp(16), dp(6), dp(16), dp(6));
        GradientDrawable islandBg = new GradientDrawable();
        islandBg.setColor(Color.rgb(10, 12, 18));
        islandBg.setCornerRadius(dp(18));
        islandText.setBackground(islandBg);
        FrameLayout.LayoutParams islandLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        islandLp.gravity = Gravity.CENTER;
        topBar.addView(islandText, islandLp);
        TextView indicators = text("▂▄▆  Wi-Fi  ▭", 13, ink, true);
        FrameLayout.LayoutParams indLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        indLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        indLp.rightMargin = dp(8);
        topBar.addView(indicators, indLp);
        content.addView(topBar, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        // Widgets superiores: clima real + reloj analógico en vivo
        LinearLayout widgets = new LinearLayout(this);
        widgets.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout weatherCard = new LinearLayout(this);
        weatherCard.setOrientation(LinearLayout.VERTICAL);
        weatherCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        weatherCard.setBackground(gradient(0xFF5B8DEF, 0xFF2B4C9B, 26));
        weatherCard.setMinimumHeight(dp(56));
        weatherCard.setOnClickListener(v -> runAction("weather"));
        weatherCard.addView(text("La Estrella ↗", 17, Color.WHITE, true));
        weatherTemp = text("--°", 44, Color.WHITE, false);
        weatherCard.addView(weatherTemp);
        weatherCond = text("Consultando el clima…", 15, Color.WHITE, false);
        weatherCard.addView(weatherCond);
        weatherSun = text("", 14, Color.argb(230, 255, 255, 255), false);
        weatherCard.addView(weatherSun);
        LinearLayout.LayoutParams weatherLp = lp(0, ViewGroup.LayoutParams.MATCH_PARENT);
        weatherLp.weight = 1f;
        weatherLp.setMargins(0, 0, dp(6), 0);
        widgets.addView(weatherCard, weatherLp);

        LinearLayout clockCard = new LinearLayout(this);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setGravity(Gravity.CENTER);
        clockCard.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable clockBg = new GradientDrawable();
        clockBg.setColor(Color.argb(210, 255, 255, 255));
        clockBg.setCornerRadius(dp(26));
        clockCard.setBackground(clockBg);
        clockCard.setMinimumHeight(dp(56));
        clockCard.setOnClickListener(v -> runAction("clock"));
        analogClock = new AnalogClockView(this);
        clockCard.addView(analogClock, lp(dp(104), dp(104)));
        TextView clockLabel = text("Reloj", 14, ink, true);
        clockLabel.setGravity(Gravity.CENTER);
        clockCard.addView(clockLabel);
        LinearLayout.LayoutParams clockLp = lp(0, ViewGroup.LayoutParams.MATCH_PARENT);
        clockLp.weight = 1f;
        clockLp.setMargins(dp(6), 0, 0, 0);
        widgets.addView(clockCard, clockLp);
        content.addView(widgets, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(158), 0, 4, 0, 8));

        // Cuadrícula 4 columnas de iconos de colores
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        List<AppItem> apps = workMode ? workSnowApps : snowApps;
        for (int i = 0; i < apps.size(); i += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 4, apps.size()); j++) {
                row.addView(appCellDark(apps.get(j), ink, 56, 13), weighted());
            }
            for (int j = apps.size(); j < i + 4; j++) row.addView(new View(this), weighted());
            LinearLayout.LayoutParams rowLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
            rowLp.weight = 1f;
            grid.addView(row, rowLp);
        }
        LinearLayout.LayoutParams gridLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        gridLp.weight = 1f;
        content.addView(grid, gridLp);

        // Píldora Buscar de cristal
        Button search = new Button(this);
        search.setText("⌕  Buscar");
        search.setTextSize(16);
        search.setAllCaps(false);
        search.setTextColor(ink);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(Color.argb(150, 255, 255, 255));
        searchBg.setCornerRadius(dp(22));
        search.setBackground(searchBg);
        search.setMinHeight(dp(48));
        search.setOnClickListener(v -> showControlCenter());
        content.addView(search, lpMargins(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48), 0, 4, 0, 8));
        // Centrar la píldora
        LinearLayout.LayoutParams searchLp = (LinearLayout.LayoutParams) search.getLayoutParams();
        searchLp.gravity = Gravity.CENTER_HORIZONTAL;
        search.setLayoutParams(searchLp);

        LinearLayout segmented = new LinearLayout(this);
        segmented.setOrientation(LinearLayout.HORIZONTAL);
        segmented.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable segBg = new GradientDrawable();
        segBg.setColor(Color.argb(120, 255, 255, 255));
        segBg.setCornerRadius(dp(22));
        segmented.setBackground(segBg);
        segmented.addView(segmentButtonSnow("Básico", !workMode), weighted());
        segmented.addView(segmentButtonSnow("Trabajo", workMode), weighted());
        content.addView(segmented, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(50), 30, 0, 30, 8));

        // Dock claro: Llamar, Mensajes, Internet, Música
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(12), dp(8), dp(12), dp(6));
        GradientDrawable dockBg = new GradientDrawable();
        dockBg.setColor(Color.argb(150, 255, 255, 255));
        dockBg.setCornerRadius(dp(32));
        dockBg.setStroke(Math.max(1, dp(1)), Color.argb(170, 255, 255, 255));
        dock.setBackground(dockBg);
        AppItem[] dockApps = {
                new AppItem("Llamar", 0xFF34C759, 0xFF1E9E4A, "phone", "dial"),
                new AppItem("Mensajes", 0xFF34C759, 0xFF1E9E4A, "chat", "sms"),
                new AppItem("Internet", 0xFFFFFFFF, 0xFFE8ECF2, "compass", "browser"),
                new AppItem("Música", 0xFFFF2D55, 0xFFD7003A, "music", "music")
        };
        for (AppItem item : dockApps) {
            dock.addView(appCellDark(item, ink, 56, 12), weighted());
        }
        content.addView(dock, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        showCachedWeather();
        tick();
        refreshWeather(false);
    }

    private Button segmentButtonSnow(final String label, boolean selected) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setMinHeight(dp(42));
        b.setTextColor(selected ? Color.WHITE : Color.rgb(34, 44, 62));
        if (selected) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(Color.rgb(43, 76, 155));
            g.setCornerRadius(dp(18));
            b.setBackground(g);
        } else {
            b.setBackgroundColor(Color.TRANSPARENT);
        }
        b.setOnClickListener(v -> {
            workMode = "Trabajo".equals(label);
            prefs.edit().putBoolean("workMode", workMode).apply();
            showHome();
        });
        return b;
    }

    private View appCellDark(final AppItem item, int labelColor, int iconSize, int labelSp) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(2), dp(4), dp(2), dp(4));
        cell.setMinimumHeight(dp(56));
        cell.setMinimumWidth(dp(56));
        IconView icon = new IconView(item);
        cell.addView(icon, lp(dp(iconSize), dp(iconSize)));
        TextView label = text(item.name, labelSp, labelColor, true);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setPadding(0, dp(3), 0, 0);
        cell.addView(label, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        cell.setOnClickListener(v -> runAction(item.action));
        cell.setContentDescription(item.name);
        return cell;
    }

    // ---------- Batería real ----------
    private void updateBattery() {
        if (batteryPct == null) return;
        Intent sticky = registerReceiver(null,
                new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int pct = -1;
        boolean charging = false;
        if (sticky != null) {
            int level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) pct = Math.round(level * 100f / scale);
            int status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
        }
        batteryPct.setText(pct >= 0 ? pct + "%" + (charging ? " ⚡" : "") : "--%");
        if (batteryIcon != null) batteryIcon.setLevel(pct);
    }

    // ---------- Clima real (Open-Meteo, sin clave) ----------
    private void showCachedWeather() {
        String cached = prefs.getString("weather_cache", null);
        if (cached != null) {
            try {
                applyWeather(new JSONObject(cached), false);
                return;
            } catch (Exception ignored) { }
        }
        if (weatherTemp != null) weatherTemp.setText("--°");
        if (weatherCond != null) weatherCond.setText("Consultando el clima…");
    }

    private void refreshWeather(boolean force) {
        long last = prefs.getLong("weather_time", 0L);
        if (!force && System.currentTimeMillis() - last < 30 * 60_000L
                && prefs.contains("weather_cache")) {
            return;
        }
        if (weatherLoading) return;
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo net = cm != null ? cm.getActiveNetworkInfo() : null;
        if (net == null || !net.isConnected()) {
            if (weatherCond != null) {
                String cached = prefs.getString("weather_cache", null);
                weatherCond.setText(cached != null
                        ? "Sin conexión · última lectura " + new SimpleDateFormat("HH:mm",
                                Locale.getDefault()).format(new Date(last))
                        : "Sin conexión");
                if (cached == null && weatherTemp != null) weatherTemp.setText("--°");
            }
            return;
        }
        weatherLoading = true;
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.open-meteo.com/v1/forecast"
                        + "?latitude=6.157&longitude=-75.643"
                        + "&current=temperature_2m,weather_code,is_day"
                        + "&daily=sunrise,sunset,temperature_2m_max,temperature_2m_min"
                        + "&timezone=America%2FBogota&forecast_days=1");
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                }
                JSONObject json = new JSONObject(sb.toString());
                prefs.edit().putString("weather_cache", json.toString())
                        .putLong("weather_time", System.currentTimeMillis()).apply();
                handler.post(() -> applyWeather(json, true));
            } catch (Exception e) {
                handler.post(() -> {
                    if (weatherCond != null && "home".equals(currentScreen)) {
                        weatherCond.setText(prefs.contains("weather_cache")
                                ? "Sin conexión · última lectura guardada" : "Sin conexión");
                    }
                });
            } finally {
                if (conn != null) conn.disconnect();
                weatherLoading = false;
            }
        }).start();
    }

    private void applyWeather(JSONObject json, boolean fresh) {
        if (!"home".equals(currentScreen) || weatherTemp == null) return;
        try {
            JSONObject current = json.getJSONObject("current");
            double temp = current.getDouble("temperature_2m");
            int code = current.optInt("weather_code", -1);
            int isDay = current.optInt("is_day", 1);
            weatherTemp.setText(Math.round(temp) + "°");
            weatherCond.setText(weatherCondition(code, isDay));
            JSONObject daily = json.optJSONObject("daily");
            if (daily != null && weatherSun != null) {
                if (snowWeather && daily.has("temperature_2m_max")) {
                    double max = daily.getJSONArray("temperature_2m_max").optDouble(0, temp);
                    double min = daily.getJSONArray("temperature_2m_min").optDouble(0, temp);
                    weatherSun.setText("Máx " + Math.round(max) + "° · Mín "
                            + Math.round(min) + "°");
                } else {
                    String sunrise = daily.getJSONArray("sunrise").optString(0, "");
                    String sunset = daily.getJSONArray("sunset").optString(0, "");
                    weatherSun.setText("☀ " + timePart(sunrise) + "   ☾ " + timePart(sunset));
                }
            }
        } catch (Exception ignored) { }
    }

    private String timePart(String iso) {
        int t = iso.indexOf('T');
        return t >= 0 && iso.length() >= t + 6 ? iso.substring(t + 1, t + 6) : iso;
    }

    private String weatherCondition(int code, int isDay) {
        String base;
        if (code == 0) base = "Despejado";
        else if (code == 1) base = "Mayormente despejado";
        else if (code == 2) base = "Parcialmente nublado";
        else if (code == 3) base = "Nublado";
        else if (code == 45 || code == 48) base = "Niebla";
        else if (code >= 51 && code <= 57) base = "Llovizna";
        else if (code >= 61 && code <= 67) base = "Lluvia";
        else if (code >= 80 && code <= 82) base = "Chubascos";
        else if (code >= 95) base = "Tormenta";
        else base = "Clima de La Estrella";
        return base + (isDay == 1 ? "" : " · noche");
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.weight = 1f;
        return p;
    }

    private Button segmentButton(final String label, boolean selected) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setMinHeight(dp(42));
        b.setTextColor(selected ? Color.rgb(20, 16, 40) : Color.WHITE);
        if (selected) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(Color.argb(235, 255, 255, 255));
            g.setCornerRadius(dp(18));
            b.setBackground(g);
        } else {
            b.setBackgroundColor(Color.TRANSPARENT);
        }
        b.setOnClickListener(v -> {
            workMode = "Trabajo".equals(label);
            prefs.edit().putBoolean("workMode", workMode).apply();
            showHome();
        });
        return b;
    }

    private AppItem findApp(String action) {
        for (AppItem a : homeApps) if (a.action.equals(action)) return a;
        for (AppItem a : basicApps) if (a.action.equals(action)) return a;
        for (AppItem a : workApps) if (a.action.equals(action)) return a;
        return null;
    }

    // ---------- Acciones ----------
    private void runAction(String action) {
        switch (action) {
            case "dial": startSafe(new Intent(Intent.ACTION_DIAL)); break;
            case "emergency":
                startSafe(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:123"))); break;
            case "whatsapp":
                if (!openPackage("com.whatsapp")) openUrl("https://wa.me/");
                break;
            case "camera": {
                Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                if (!startSafe(cam)) {
                    Intent still = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
                    if (!startSafe(still)) toast("No se encontró la cámara.");
                }
                break;
            }
            case "photos": {
                Intent pick = new Intent(Intent.ACTION_VIEW);
                pick.setType("image/*");
                if (!startSafe(pick)) toast("No se encontró la galería.");
                break;
            }
            case "sms": {
                String smsPkg = null;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                    smsPkg = android.provider.Telephony.Sms.getDefaultSmsPackage(this);
                }
                if (smsPkg == null || !openPackage(smsPkg)) {
                    startSafe(new Intent(Intent.ACTION_VIEW, Uri.parse("sms:")));
                }
                break;
            }
            case "contacts": showContacts(); break;
            case "notes": showNotes(); break;
            case "calculator": showCalculator(); break;
            case "clock": showClock(); break;
            case "calendar": {
                Intent cal = new Intent(Intent.ACTION_VIEW,
                        CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build());
                if (!startSafe(cal)) {
                    Intent main = new Intent(Intent.ACTION_MAIN);
                    main.addCategory(Intent.CATEGORY_APP_CALENDAR);
                    if (!startSafe(main)) toast("No se encontró el calendario.");
                }
                break;
            }
            case "torch": toggleTorch(); break;
            case "browser": openUrl("https://www.google.com/"); break;
            case "settings": startSafe(new Intent(Settings.ACTION_SETTINGS)); break;
            case "home_role": requestHomeRole(); break;
            case "control": showControlCenter(); break;
            case "crm": openUrl("https://networker-crm-pro.vercel.app/app"); break;
            case "tiktok":
                if (!openPackage("com.zhiliaoapp.musically")
                        && !openPackage("com.ss.android.ugc.trill")) {
                    openUrl("https://www.tiktok.com/@joselugooficial");
                }
                break;
            case "instagram":
                if (!openPackage("com.instagram.android")) {
                    openUrl("https://www.instagram.com/joselugoofficial/");
                }
                break;
            case "youtube":
                if (!openPackage("com.google.android.youtube")) {
                    openUrl("https://www.youtube.com/@joselugoofficial");
                }
                break;
            case "store":
                if (!openPackage("com.android.vending")) {
                    openUrl("https://play.google.com/store");
                }
                break;
            case "maps":
                if (!startSafe(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("geo:6.157,-75.643?q=La+Estrella,+Antioquia")))) {
                    openUrl("https://www.google.com/maps/search/La+Estrella+Antioquia");
                }
                break;
            case "gmail":
                if (!openPackage("com.google.android.gm")) {
                    if (!startSafe(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")))) {
                        openUrl("https://mail.google.com/");
                    }
                }
                break;
            case "music":
                if (!openPackage("com.spotify.music")) {
                    Intent music = new Intent(Intent.ACTION_MAIN);
                    music.addCategory(Intent.CATEGORY_APP_MUSIC);
                    if (!startSafe(music)) {
                        Intent audio = new Intent(Intent.ACTION_VIEW);
                        audio.setType("audio/*");
                        if (!startSafe(audio)) toast("No se encontró una app de música.");
                    }
                }
                break;
            case "weather":
                openUrl("https://www.google.com/search?q=clima+La+Estrella+Antioquia");
                break;
            case "videocall":
                if (!openPackage("com.whatsapp")) openUrl("https://wa.me/");
                break;
            case "reminders": showNotes(); break;
            case "bienestar": openUrl("https://summitproleads.com/umuvo/joselugo"); break;
            case "wallet":
                if (!openPackage("com.google.android.apps.walletnfcrel")
                        && !openPackage("com.google.android.apps.nbu.paisa.user")) {
                    toast("No se encontró una billetera; abro Ajustes.");
                    startSafe(new Intent(Settings.ACTION_SETTINGS));
                }
                break;
            case "files": {
                Intent docs = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                docs.addCategory(Intent.CATEGORY_OPENABLE);
                docs.setType("*/*");
                if (!startSafe(docs)) {
                    if (!openPackage("com.google.android.documentsui")) {
                        toast("No se encontró el gestor de archivos.");
                    }
                }
                break;
            }
            default: toast("Acción no disponible.");
        }
    }

    private boolean startSafe(Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private boolean openPackage(String pkg) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        return launch != null && startSafe(launch);
    }

    private void openUrl(String url) {
        if (!startSafe(new Intent(Intent.ACTION_VIEW, Uri.parse(url)))) {
            toast("No se encontró un navegador.");
        }
    }

    private void requestHomeRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    toast("JARVIS Simple ya es tu pantalla de inicio.");
                    return;
                }
                try {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 41);
                    return;
                } catch (Exception ignored) { }
            }
        }
        if (!startSafe(new Intent(Settings.ACTION_HOME_SETTINGS))) {
            startSafe(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    // ---------- Linterna real ----------
    private void toggleTorch() {
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (torchCameraId == null) {
                for (String id : cm.getCameraIdList()) {
                    Boolean flash = cm.getCameraCharacteristics(id)
                            .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    Integer facing = cm.getCameraCharacteristics(id)
                            .get(CameraCharacteristics.LENS_FACING);
                    if (Boolean.TRUE.equals(flash)
                            && facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                        torchCameraId = id;
                        break;
                    }
                }
            }
            if (torchCameraId == null) throw new CameraAccessException(0);
            cm.setTorchMode(torchCameraId, !torchOn);
            torchOn = !torchOn;
            toast(torchOn ? "Linterna encendida." : "Linterna apagada.");
            updateIsland();
        } catch (Exception e) {
            showScreenFlashlight();
        }
    }

    private void showScreenFlashlight() {
        currentScreen = "flashlight";
        content.removeAllViews();
        content.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        GradientDrawable white = new GradientDrawable();
        white.setColor(Color.WHITE);
        white.setCornerRadius(dp(28));
        panel.setBackground(white);
        TextView t = text("Linterna de pantalla", 24, Color.rgb(30, 30, 40), true);
        t.setGravity(Gravity.CENTER);
        panel.addView(t);
        TextView sub = text("Este teléfono no dejó usar el flash; la pantalla ilumina.",
                16, Color.rgb(70, 70, 90), false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(dp(16), dp(8), dp(16), dp(16));
        panel.addView(sub);
        Button off = glassButton("Apagar y volver", 18);
        off.setTextColor(Color.rgb(20, 16, 40));
        off.setOnClickListener(v -> showHome());
        panel.addView(off, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(64), 16, 8, 16, 8));
        content.addView(panel, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ---------- Mini apps internas ----------
    private LinearLayout miniAppShell(String screen, String title) {
        currentScreen = screen;
        content.removeAllViews();
        content.setPadding(dp(16), dp(12), dp(16), dp(14));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = glassButton("‹ Volver", 17);
        back.setPadding(dp(16), 0, dp(16), 0);
        back.setOnClickListener(v -> showHome());
        header.addView(back, lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(54)));
        TextView titleView = text(title, 28, Color.WHITE, true);
        titleView.setShadowLayer(6, 0, 2, Color.argb(160, 0, 0, 0));
        titleView.setPadding(dp(14), 0, 0, 0);
        header.addView(titleView, weighted());
        content.addView(header, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(62)));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(14), dp(14), dp(14));
        body.setBackground(glass(28, 46));
        LinearLayout.LayoutParams bodyLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        bodyLp.weight = 1f;
        bodyLp.setMargins(0, dp(10), 0, 0);
        content.addView(body, bodyLp);
        return body;
    }

    private ScrollView scrollOf(LinearLayout inner) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.addView(inner, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    private EditText glassInput(String hint, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(18);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.argb(190, 255, 255, 255));
        e.setPadding(dp(16), dp(12), dp(16), dp(12));
        e.setBackground(glass(18, 60));
        if (multiline) {
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else {
            e.setSingleLine(true);
        }
        return e;
    }

    // ----- Notas -----
    private JSONArray loadArray(String key) {
        try {
            return new JSONArray(prefs.getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void saveArray(String key, JSONArray arr) {
        prefs.edit().putString(key, arr.toString()).apply();
    }

    private void showNotes() {
        LinearLayout body = miniAppShell("notes", "Notas");
        Button add = glassButton("+ Nueva nota", 18);
        add.setOnClickListener(v -> showNoteEditor(-1));
        body.addView(add, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(60), 0, 0, 0, 10));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        JSONArray notes = loadArray("notes");
        if (notes.length() == 0) {
            TextView empty = text("Todavía no tienes notas. Toca «Nueva nota» para crear la primera.",
                    17, Color.WHITE, false);
            empty.setPadding(dp(6), dp(14), dp(6), dp(14));
            list.addView(empty);
        }
        for (int i = 0; i < notes.length(); i++) {
            final int index = i;
            JSONObject note = notes.optJSONObject(i);
            String title = note != null ? note.optString("title", "Sin título") : "Sin título";
            String bodyText = note != null ? note.optString("body", "") : "";
            Button row = glassButton(title + (bodyText.isEmpty() ? "" : "\n" + shorten(bodyText, 60)), 17);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(10), dp(16), dp(10));
            row.setOnClickListener(v -> showNoteEditor(index));
            list.addView(row, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 8));
        }
        LinearLayout.LayoutParams listLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        listLp.weight = 1f;
        body.addView(scrollOf(list), listLp);
    }

    private String shorten(String s, int max) {
        String flat = s.replace('\n', ' ');
        return flat.length() <= max ? flat : flat.substring(0, max) + "…";
    }

    private void showNoteEditor(final int index) {
        LinearLayout body = miniAppShell("note_editor", index < 0 ? "Nueva nota" : "Editar nota");
        JSONArray notes = loadArray("notes");
        JSONObject existing = index >= 0 ? notes.optJSONObject(index) : null;
        final EditText titleInput = glassInput("Título", false);
        titleInput.setText(existing != null ? existing.optString("title", "") : "");
        body.addView(titleInput, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(58), 0, 0, 0, 10));
        final EditText bodyInput = glassInput("Escribe tu nota aquí", true);
        bodyInput.setText(existing != null ? existing.optString("body", "") : "");
        LinearLayout.LayoutParams bodyLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        bodyLp.weight = 1f;
        bodyLp.setMargins(0, 0, 0, dp(10));
        body.addView(bodyInput, bodyLp);
        Button save = glassButton("Guardar nota", 18);
        save.setOnClickListener(v -> {
            String title = titleInput.getText().toString().trim();
            String textBody = bodyInput.getText().toString().trim();
            if (title.isEmpty() && textBody.isEmpty()) {
                toast("Escribe algo antes de guardar.");
                return;
            }
            if (title.isEmpty()) title = shorten(textBody, 32);
            try {
                JSONObject note = new JSONObject();
                note.put("title", title);
                note.put("body", textBody);
                JSONArray arr = loadArray("notes");
                if (index >= 0 && index < arr.length()) arr.put(index, note);
                else arr.put(note);
                saveArray("notes", arr);
                toast("Nota guardada.");
                showNotes();
            } catch (JSONException e) {
                toast("No se pudo guardar la nota.");
            }
        });
        body.addView(save, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(62)));
        if (index >= 0) {
            Button delete = glassButton("Borrar esta nota", 17);
            delete.setOnClickListener(v -> {
                JSONArray arr = loadArray("notes");
                JSONArray kept = new JSONArray();
                for (int i = 0; i < arr.length(); i++) {
                    if (i != index) kept.put(arr.opt(i));
                }
                saveArray("notes", kept);
                toast("Nota borrada.");
                showNotes();
            });
            body.addView(delete, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(58), 0, 10, 0, 0));
        }
    }

    // ----- Contactos frecuentes -----
    private void showContacts() {
        LinearLayout body = miniAppShell("contacts", "Contactos");
        Button system = glassButton("Abrir contactos del teléfono", 17);
        system.setOnClickListener(v -> {
            if (!startSafe(new Intent(Intent.ACTION_VIEW,
                    ContactsContract.Contacts.CONTENT_URI))) {
                toast("No se encontró la app de contactos.");
            }
        });
        body.addView(system, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(58), 0, 0, 0, 12));

        TextView label = text("Tus contactos frecuentes", 18, Color.WHITE, true);
        body.addView(label);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        JSONArray contacts = loadArray("contacts");
        if (contacts.length() == 0) {
            TextView empty = text("Aún no agregas contactos frecuentes. Añade el primero abajo.",
                    16, Color.WHITE, false);
            empty.setPadding(dp(4), dp(10), dp(4), dp(10));
            list.addView(empty);
        }
        for (int i = 0; i < contacts.length(); i++) {
            final int index = i;
            JSONObject c = contacts.optJSONObject(i);
            final String name = c != null ? c.optString("name", "") : "";
            final String phone = c != null ? c.optString("phone", "") : "";
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(10), dp(14), dp(10));
            card.setBackground(glass(20, 60));
            TextView nameView = text(name, 19, Color.WHITE, true);
            card.addView(nameView);
            TextView phoneView = text(phone, 16, Color.argb(220, 255, 255, 255), false);
            card.addView(phoneView);
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            Button call = glassButton("Llamar", 16);
            call.setOnClickListener(v -> startSafe(new Intent(Intent.ACTION_DIAL,
                    Uri.parse("tel:" + phone.replaceAll("[^0-9+]", "")))));
            actions.addView(call, weighted());
            Button wa = glassButton("WhatsApp", 16);
            wa.setOnClickListener(v -> openUrl("https://wa.me/"
                    + phone.replaceAll("[^0-9]", "")));
            LinearLayout.LayoutParams waLp = weighted();
            waLp.setMargins(dp(8), 0, 0, 0);
            actions.addView(wa, waLp);
            Button del = glassButton("Borrar", 16);
            del.setOnClickListener(v -> {
                JSONArray arr = loadArray("contacts");
                JSONArray kept = new JSONArray();
                for (int j = 0; j < arr.length(); j++) if (j != index) kept.put(arr.opt(j));
                saveArray("contacts", kept);
                toast("Contacto borrado.");
                showContacts();
            });
            LinearLayout.LayoutParams delLp = weighted();
            delLp.setMargins(dp(8), 0, 0, 0);
            actions.addView(del, delLp);
            card.addView(actions, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(54), 0, 8, 0, 0));
            list.addView(card, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
        }
        LinearLayout.LayoutParams listLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        listLp.weight = 1f;
        body.addView(scrollOf(list), listLp);

        final EditText nameInput = glassInput("Nombre", false);
        body.addView(nameInput, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(56), 0, 12, 0, 8));
        final EditText phoneInput = glassInput("Número con indicativo, ej. +57…", false);
        phoneInput.setInputType(InputType.TYPE_CLASS_PHONE);
        body.addView(phoneInput, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(56), 0, 0, 0, 8));
        Button add = glassButton("+ Agregar contacto frecuente", 17);
        add.setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            String phone = phoneInput.getText().toString().trim();
            if (name.isEmpty() || phone.replaceAll("[^0-9]", "").length() < 7) {
                toast("Escribe nombre y un número válido.");
                return;
            }
            try {
                JSONObject c = new JSONObject();
                c.put("name", name);
                c.put("phone", phone);
                JSONArray arr = loadArray("contacts");
                arr.put(c);
                saveArray("contacts", arr);
                toast("Contacto guardado.");
                showContacts();
            } catch (JSONException e) {
                toast("No se pudo guardar el contacto.");
            }
        });
        body.addView(add, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));
    }

    // ----- Calculadora -----
    private String calcDisplay = "0";
    private double calcAccumulator = 0;
    private String calcOperator = null;
    private boolean calcFresh = true;

    private void showCalculator() {
        LinearLayout body = miniAppShell("calculator", "Calculadora");
        final TextView display = text(calcDisplay, 52, Color.WHITE, true);
        display.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        display.setPadding(dp(16), dp(10), dp(16), dp(10));
        display.setBackground(glass(22, 55));
        body.addView(display, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(96), 0, 0, 0, 14));
        String[][] keys = {
                {"C", "±", "%", "÷"},
                {"7", "8", "9", "×"},
                {"4", "5", "6", "−"},
                {"1", "2", "3", "+"},
                {"0", ".", "⌫", "="}
        };
        for (String[] rowKeys : keys) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (final String key : rowKeys) {
                Button b = new Button(this);
                b.setText(key);
                b.setTextSize(26);
                b.setAllCaps(false);
                boolean operator = "÷×−+=".contains(key);
                boolean utility = "C±%⌫".contains(key);
                b.setTextColor(operator || utility ? Color.WHITE : Color.WHITE);
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(operator ? Color.rgb(245, 166, 35)
                        : utility ? Color.argb(150, 120, 120, 140)
                        : Color.argb(90, 40, 40, 60));
                circle.setStroke(Math.max(1, dp(1)), Color.argb(110, 255, 255, 255));
                b.setBackground(circle);
                b.setOnClickListener(v -> {
                    pressCalc(key);
                    display.setText(calcDisplay);
                });
                LinearLayout.LayoutParams keyLp = lp(dp(72), dp(72));
                keyLp.setMargins(dp(5), dp(5), dp(5), dp(5));
                row.addView(b, keyLp);
            }
            body.addView(row, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView hint = text("Operaciones básicas: suma, resta, multiplicación, división y porcentaje.",
                15, Color.argb(220, 255, 255, 255), false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(8), dp(14), dp(8), 0);
        body.addView(hint);
    }

    private void pressCalc(String key) {
        try {
            if (key.length() == 1 && Character.isDigit(key.charAt(0))) {
                if (calcFresh || "0".equals(calcDisplay)) {
                    calcDisplay = key;
                    calcFresh = false;
                } else if (calcDisplay.replace("-", "").replace(".", "").length() < 12) {
                    calcDisplay += key;
                }
            } else if (".".equals(key)) {
                if (calcFresh) { calcDisplay = "0."; calcFresh = false; }
                else if (!calcDisplay.contains(".")) calcDisplay += ".";
            } else if ("C".equals(key)) {
                calcDisplay = "0"; calcAccumulator = 0; calcOperator = null; calcFresh = true;
            } else if ("±".equals(key)) {
                double v = parseCalc();
                calcDisplay = formatCalc(-v);
            } else if ("%".equals(key)) {
                calcDisplay = formatCalc(parseCalc() / 100.0);
                calcFresh = true;
            } else if ("⌫".equals(key)) {
                if (calcDisplay.length() > 1) {
                    calcDisplay = calcDisplay.substring(0, calcDisplay.length() - 1);
                    if ("-".equals(calcDisplay)) calcDisplay = "0";
                } else calcDisplay = "0";
            } else if ("=".equals(key)) {
                if (calcOperator != null) {
                    calcDisplay = formatCalc(applyCalc(calcAccumulator, parseCalc(), calcOperator));
                    calcOperator = null;
                    calcFresh = true;
                }
            } else { // operador
                double current = parseCalc();
                if (calcOperator != null && !calcFresh) {
                    current = applyCalc(calcAccumulator, current, calcOperator);
                    calcDisplay = formatCalc(current);
                }
                calcAccumulator = current;
                calcOperator = key;
                calcFresh = true;
            }
        } catch (ArithmeticException e) {
            calcDisplay = "Error";
            calcOperator = null;
            calcFresh = true;
        }
    }

    private double parseCalc() {
        try { return Double.parseDouble(calcDisplay); }
        catch (NumberFormatException e) { return 0; }
    }

    private double applyCalc(double a, double b, String op) {
        switch (op) {
            case "+": return a + b;
            case "−": return a - b;
            case "×": return a * b;
            case "÷":
                if (b == 0) throw new ArithmeticException("div0");
                return a / b;
            default: return b;
        }
    }

    private String formatCalc(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "Error";
        if (v == Math.rint(v) && Math.abs(v) < 1e12) {
            return String.valueOf((long) v);
        }
        String s = String.format(Locale.US, "%.8f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    // ----- Reloj, cronómetro y temporizador -----
    private void showClock() {
        LinearLayout body = miniAppShell("clock", "Reloj");
        clockBigView = text("--:--:--", 48, Color.WHITE, true);
        clockBigView.setGravity(Gravity.CENTER);
        body.addView(clockBigView, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 16));

        TextView swLabel = text("Cronómetro", 19, Color.WHITE, true);
        body.addView(swLabel);
        stopwatchView = text(formatDuration(currentStopwatch()), 42, Color.WHITE, true);
        stopwatchView.setGravity(Gravity.CENTER);
        stopwatchView.setBackground(glass(20, 55));
        stopwatchView.setPadding(dp(12), dp(10), dp(12), dp(10));
        body.addView(stopwatchView, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 8));
        LinearLayout swRow = new LinearLayout(this);
        swRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button swToggle = glassButton(stopwatchRunning ? "Pausar" : "Iniciar", 17);
        swToggle.setOnClickListener(v -> {
            if (stopwatchRunning) {
                stopwatchElapsed = currentStopwatch();
                stopwatchRunning = false;
                swToggle.setText("Iniciar");
            } else {
                stopwatchStart = System.currentTimeMillis();
                stopwatchRunning = true;
                swToggle.setText("Pausar");
            }
            updateIsland();
        });
        swRow.addView(swToggle, weighted());
        Button swReset = glassButton("Reiniciar", 17);
        swReset.setOnClickListener(v -> {
            stopwatchRunning = false;
            stopwatchElapsed = 0;
            swToggle.setText("Iniciar");
            if (stopwatchView != null) stopwatchView.setText(formatDuration(0));
            updateIsland();
        });
        LinearLayout.LayoutParams resetLp = weighted();
        resetLp.setMargins(dp(10), 0, 0, 0);
        swRow.addView(swReset, resetLp);
        body.addView(swRow, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(58), 0, 0, 0, 18));

        TextView timerLabel = text("Temporizador", 19, Color.WHITE, true);
        body.addView(timerLabel);
        timerView = text(timerRunning
                ? formatDuration(Math.max(0, timerEndAt - System.currentTimeMillis())) : "00:00",
                42, Color.WHITE, true);
        timerView.setGravity(Gravity.CENTER);
        timerView.setBackground(glass(20, 55));
        timerView.setPadding(dp(12), dp(10), dp(12), dp(10));
        body.addView(timerView, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 8));
        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] presets = {1, 5, 10, 25};
        for (final int minutes : presets) {
            Button preset = glassButton(minutes + " min", 16);
            preset.setOnClickListener(v -> startTimer(minutes));
            LinearLayout.LayoutParams p = weighted();
            if (minutes != presets[0]) p.setMargins(dp(8), 0, 0, 0);
            presetRow.addView(preset, p);
        }
        body.addView(presetRow, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(56), 0, 0, 0, 8));
        Button cancelTimer = glassButton("Cancelar temporizador", 17);
        cancelTimer.setOnClickListener(v -> {
            timerRunning = false;
            if (timerView != null) timerView.setText("00:00");
            updateIsland();
            toast("Temporizador cancelado.");
        });
        body.addView(cancelTimer, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
        tick();
    }

    private void startTimer(int minutes) {
        timerEndAt = System.currentTimeMillis() + minutes * 60_000L;
        timerRunning = true;
        toast("Temporizador de " + minutes + " min iniciado.");
        updateIsland();
        tick();
    }

    private void onTimerFinished() {
        try {
            ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
            tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1200);
        } catch (Exception ignored) { }
        toast("¡Temporizador terminado!");
        if (timerView != null && "clock".equals(currentScreen)) timerView.setText("00:00");
        updateIsland();
    }

    // ----- Centro de control -----
    private void showControlCenter() {
        LinearLayout body = miniAppShell("control", "Centro de control");
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(controlTile("Linterna", torchOn ? "Encendida" : "Apagada", torchOn,
                v -> { toggleTorch(); showControlCenter(); }), weighted());
        LinearLayout.LayoutParams secondLp = weighted();
        secondLp.setMargins(dp(12), 0, 0, 0);
        row1.addView(controlTile("Modo Trabajo", workMode ? "Activo" : "Inactivo", workMode,
                v -> {
                    workMode = !workMode;
                    prefs.edit().putBoolean("workMode", workMode).apply();
                    showHome();
                }), secondLp);
        grid.addView(row1, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 12));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(controlTile("Emergencia", "Marcar 123", false,
                v -> runAction("emergency")), weighted());
        LinearLayout.LayoutParams second2Lp = weighted();
        second2Lp.setMargins(dp(12), 0, 0, 0);
        row2.addView(controlTile("Ajustes", "Del sistema", false,
                v -> runAction("settings")), second2Lp);
        grid.addView(row2, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 16));
        body.addView(grid);

        // Buscador de apps (no cabía en Inicio sin romper la composición)
        final EditText search = glassInput("Buscar una app", false);
        body.addView(search, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(56), 0, 4, 0, 8));
        final LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        body.addView(results);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(new Locale("es"));
                results.removeAllViews();
                if (q.isEmpty()) return;
                java.util.Set<String> seen = new java.util.HashSet<>();
                List<AppItem> all = new ArrayList<>();
                all.addAll(homeApps); all.addAll(workHomeApps); all.addAll(snowApps);
                all.addAll(workSnowApps); all.addAll(basicApps);
                int shown = 0;
                for (final AppItem item : all) {
                    if (shown >= 6) break;
                    if (!seen.add(item.action)) continue;
                    if (!item.name.toLowerCase(new Locale("es")).contains(q)) continue;
                    Button row = glassButton(item.name, 17);
                    row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(16), 0, dp(16), 0);
                    row.setOnClickListener(v -> runAction(item.action));
                    results.addView(row, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(56), 0, 0, 0, 8));
                    shown++;
                }
                if (shown == 0) {
                    TextView none = text("Ninguna app coincide.", 16, Color.WHITE, false);
                    none.setPadding(dp(6), dp(8), dp(6), dp(8));
                    results.addView(none);
                }
            }
        });

        TextView themeLabel = text("Tema de la pantalla", 18, Color.WHITE, true);
        themeLabel.setPadding(dp(6), dp(10), dp(6), dp(8));
        body.addView(themeLabel);
        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        themeRow.addView(controlTile("Rojo / Blanco", "nieve".equals(theme) ? "Tocar para usar" : "En uso",
                !"nieve".equals(theme), v -> setTheme("rojo")), weighted());
        LinearLayout.LayoutParams themeSecond = weighted();
        themeSecond.setMargins(dp(12), 0, 0, 0);
        themeRow.addView(controlTile("Nieve", "nieve".equals(theme) ? "En uso" : "Tocar para usar",
                "nieve".equals(theme), v -> setTheme("nieve")), themeSecond);
        body.addView(themeRow, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 12));

        if ("nieve".equals(theme)) {
            Button lockBtn = glassButton("Ver pantalla tipo bloqueo Nieve", 17);
            lockBtn.setOnClickListener(v -> showLockScreen());
            body.addView(lockBtn, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(60), 0, 0, 0, 12));
        }

        Button updateBtn = glassButton("Buscar actualización", 18);
        updateBtn.setOnClickListener(v -> {
            toast("Buscando actualización…");
            checkForUpdate(true);
        });
        body.addView(updateBtn, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(62), 0, 0, 0, 12));

        Button homeRole = glassButton("Usar JARVIS Simple como pantalla de inicio", 18);
        homeRole.setOnClickListener(v -> requestHomeRole());
        body.addView(homeRole, lpMargins(ViewGroup.LayoutParams.MATCH_PARENT, dp(68), 0, 0, 0, 12));

        TextView about = text("JARVIS Simple 1.1 · Tema "
                + ("nieve".equals(theme) ? "Nieve" : "Rojo/Blanco")
                + " · Sin anuncios, sin cuentas y sin analítica. "
                + "Tus notas y contactos frecuentes se guardan solo en este teléfono.",
                16, Color.argb(230, 255, 255, 255), false);
        about.setPadding(dp(6), dp(6), dp(6), dp(6));
        body.addView(about);
    }

    private View controlTile(String title, String state, boolean active,
                             View.OnClickListener listener) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(12), dp(18), dp(12), dp(18));
        tile.setMinimumHeight(dp(104));
        if (active) {
            tile.setBackground(gradient(0xFFF5A623, 0xFFB97A1E, 26));
        } else {
            tile.setBackground(glass(26, 66));
        }
        TextView t = text(title, 19, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        tile.addView(t);
        TextView s = text(state, 16, Color.argb(235, 255, 255, 255), false);
        s.setGravity(Gravity.CENTER);
        tile.addView(s);
        tile.setOnClickListener(listener);
        tile.setContentDescription(title + ", " + state);
        return tile;
    }

    private void setTheme(String newTheme) {
        theme = newTheme;
        prefs.edit().putString("theme", theme).apply();
        if (wallpaperView != null) wallpaperView.invalidate();
        toast("Tema " + ("nieve".equals(theme) ? "Nieve" : "Rojo/Blanco") + " activado.");
        showHome();
    }

    // ---------- Actualizador desde GitHub Releases ----------
    private static final String UPDATE_REPO = "onemoreint/jarvis-simple";
    private static final long UPDATE_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000;

    /** Compara versiones "1.2.3" contra "1.2": >0 si a es mayor, <0 si menor, 0 si igual. */
    static int compareVersions(String a, String b) {
        String[] pa = a.replaceFirst("^v", "").split("\\.");
        String[] pb = b.replaceFirst("^v", "").split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? parseVersionPart(pa[i]) : 0;
            int vb = i < pb.length ? parseVersionPart(pb[i]) : 0;
            if (va != vb) return va > vb ? 1 : -1;
        }
        return 0;
    }

    private static int parseVersionPart(String part) {
        String digits = part.replaceAll("[^0-9].*$", "");
        try { return digits.isEmpty() ? 0 : Integer.parseInt(digits); }
        catch (NumberFormatException e) { return 0; }
    }

    private String installedVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.1";
        }
    }

    private void checkForUpdate(final boolean manual) {
        long last = prefs.getLong("update_check_time", 0L);
        if (!manual && System.currentTimeMillis() - last < UPDATE_CHECK_INTERVAL_MS) return;
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo net = cm != null ? cm.getActiveNetworkInfo() : null;
        if (net == null || !net.isConnected()) {
            if (manual) toast("No se pudo comprobar: sin conexión.");
            return;
        }
        prefs.edit().putLong("update_check_time", System.currentTimeMillis()).apply();
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.github.com/repos/" + UPDATE_REPO
                        + "/releases/latest");
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "JARVIS-Simple-Android");
                int code = conn.getResponseCode();
                if (code == 404) {
                    if (manual) handler.post(() ->
                            toast("Aún no hay versiones publicadas en GitHub."));
                    return;
                }
                if (code != 200) throw new java.io.IOException("HTTP " + code);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                }
                JSONObject release = new JSONObject(sb.toString());
                String tag = release.optString("tag_name", "");
                String notes = release.optString("body", "");
                String apkUrl = null;
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.optJSONObject(i);
                        if (asset == null) continue;
                        String name = asset.optString("name", "");
                        if (name.toLowerCase(Locale.US).endsWith(".apk")) {
                            apkUrl = asset.optString("browser_download_url", null);
                            break;
                        }
                    }
                }
                final String fTag = tag;
                final String fNotes = notes;
                final String fApk = apkUrl;
                handler.post(() -> {
                    if (isFinishing()) return;
                    if (!fTag.isEmpty()
                            && compareVersions(fTag, installedVersionName()) > 0
                            && fApk != null) {
                        showUpdateDialog(fTag, fNotes, fApk);
                    } else if (manual) {
                        toast("Ya tienes la última versión (" + installedVersionName() + ").");
                    }
                });
            } catch (Exception e) {
                if (manual) handler.post(() -> toast("No se pudo comprobar la actualización."));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void showUpdateDialog(final String tag, String notes, final String apkUrl) {
        String summary = notes == null ? "" : shorten(notes.replace("#", "").trim(), 280);
        String message = (summary.isEmpty() ? "Hay una versión nueva lista para instalar."
                : summary)
                + "\n\nSe descargará el APK y Android te pedirá confirmar la instalación. "
                + "Tus notas y contactos se conservan.";
        new AlertDialog.Builder(this)
                .setTitle("Nueva versión disponible: " + tag)
                .setMessage(message)
                .setPositiveButton("Actualizar ahora", (dialog, which) -> downloadUpdate(apkUrl))
                .setNegativeButton("Después", null)
                .show();
    }

    private void downloadUpdate(String apkUrl) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(apkUrl));
            request.setTitle("JARVIS Simple");
            request.setDescription("Descargando la nueva versión");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(
                    android.os.Environment.DIRECTORY_DOWNLOADS, "jarvis-simple.apk");
            request.setMimeType("application/vnd.android.package-archive");
            registerUpdateReceiver();
            downloadId = dm.enqueue(request);
            toast("Descargando la actualización…");
        } catch (Exception e) {
            toast("No se pudo iniciar la descarga.");
            openUrl("https://github.com/" + UPDATE_REPO + "/releases/latest");
        }
    }

    private void registerUpdateReceiver() {
        if (updateReceiverRegistered) return;
        updateReceiverRegistered = true;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
                if (id != downloadId) return;
                openDownloadedApk(id);
            }
        };
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
    }

    private void openDownloadedApk(long id) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            Cursor cursor = dm.query(new DownloadManager.Query().setFilterById(id));
            int status = -1;
            if (cursor != null) {
                if (cursor.moveToFirst()) {
                    status = cursor.getInt(cursor.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_STATUS));
                }
                cursor.close();
            }
            if (status != DownloadManager.STATUS_SUCCESSFUL) {
                toast("La descarga no se completó. Inténtalo de nuevo.");
                return;
            }
            Uri uri = dm.getUriForDownloadedFile(id);
            if (uri == null) {
                toast("No se encontró el archivo descargado.");
                return;
            }
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(install);
        } catch (Exception e) {
            toast("No se pudo abrir el instalador.");
            openUrl("https://github.com/" + UPDATE_REPO + "/releases/latest");
        }
    }
}
