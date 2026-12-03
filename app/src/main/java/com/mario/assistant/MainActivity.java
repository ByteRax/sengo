package com.mario.assistant;

import com.mario.assistant.infrastructure.ui.Diag;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** 马里奥像素风主界面：游戏 HUD + 分组按钮 + SMB 对话底板运行结果。 */
public final class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView hudService;
    private TextView hudRun;
    private TextView hudState;
    private TextView resultStatus;
    private TextView runControl;
    private boolean displayedBusy;
    private FrameLayout stage;
    private ImageView hero;
    private ImageView pickupCoin;
    private ValueAnimator walker;
    private ValueAnimator jump;
    private float jumpLift;
    private boolean resumed;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final List<ImageView> skyCoins = new ArrayList<>();
    private final List<Long> skyCoinPeriods = new ArrayList<>();
    private final List<ValueAnimator> spins = new ArrayList<>();
    private final Runnable coinAction = this::collectCoin;
    private final Runnable statusAction = new Runnable() {
        @Override public void run() {
            TaskService service = TaskService.connected();
            boolean busy = service != null && service.busy();
            if (busy != displayedBusy) refreshAll(accessibilityEnabled());
            ticker.postDelayed(this, 500);
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Diag.init(this);
        prefs = getSharedPreferences("mario", MODE_PRIVATE);
        getWindow().setStatusBarColor(MarioTheme.SKY);
        getWindow().setNavigationBarColor(MarioTheme.SKY);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(MarioTheme.SKY);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MarioTheme.SKY);
        int pad = MarioTheme.dp(this, 18);
        root.setPadding(pad, pad, pad, MarioTheme.dp(this, 100)); // 底部留出地面装饰
        scroll.addView(root);

        root.addView(header());

        TextView hint = MarioTheme.button(this, "出发前检查",
                PixelArt.sprite(this, Sprites.exclaimBlock(), 18), MarioTheme.BRICK, 13, 54);
        hint.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("出发前检查")
                .setMessage(buildChecklist())
                .setNeutralButton("其他权限", (d, w) -> startActivity(overlaySettingsIntent()))
                .setPositiveButton("明白了", null)
                .show());
        root.addView(stacked(hint, 16, 10));
        root.addView(stacked(section("森林能量"), 14, 6));
        runControl = MarioTheme.button(this, "启动运行",
                PixelArt.sprite(this, Sprites.leaf(), 24), MarioTheme.PIPE, 17, 54);
        runControl.setOnClickListener(v -> {
            TaskService service = TaskService.connected();
            if (service != null && service.busy()) {
                service.cancel();
                return;
            }
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.eg.android.AlipayGphone");
            if (service == null || launch == null) {
                resultStatus.setText(service == null ? "请先开启无障碍服务。" : "未找到支付宝。");
                return;
            }
            service.armEnergy();
            prefs.edit().putInt("run_count", prefs.getInt("run_count", 0) + 1).apply();
            startActivity(launch);
        });
        root.addView(stacked(runControl, 0, 10));

        root.addView(stacked(section("设置"), 8, 6));
        LinearLayout settings = new LinearLayout(this);
        TextView a11y = MarioTheme.button(this, "无障碍服务",
                PixelArt.sprite(this, Sprites.questionBlock(), 16), MarioTheme.BRICK, 13, 46);
        a11y.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        TextView info = MarioTheme.button(this, "应用详情",
                PixelArt.sprite(this, Sprites.brickTile(), 16), MarioTheme.BRICK, 13, 46);
        info.setOnClickListener(v -> {
            Intent detail = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            detail.setData(android.net.Uri.fromParts("package", getPackageName(), null));
            startActivity(detail);
        });
        settings.addView(stretch(a11y));
        settings.addView(gap(10));
        settings.addView(stretch(info));
        root.addView(settings);

        root.addView(stacked(resultBox(), 18, 0));
        root.addView(skyDecor());

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(MarioTheme.SKY);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(footer(), new FrameLayout.LayoutParams(-1, MarioTheme.dp(this, 74), Gravity.BOTTOM));
        setContentView(frame);

        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

    }

    /** 云朵背景 + 游戏 HUD（服务 / RUN 金币计数 / 状态）+ 标题。 */
    private View header() {
        FrameLayout h = new FrameLayout(this);
        addCloud(h, Gravity.TOP | Gravity.START, 10, 2, 30);
        addCloud(h, Gravity.TOP | Gravity.END, 30, 24, 38);
        addCloud(h, Gravity.TOP | Gravity.START, 160, 0, 22);
        addSkyCoin(h, Gravity.TOP | Gravity.START, 300, 8, 13, 1500);
        addSkyCoin(h, Gravity.TOP | Gravity.END, 108, 34, 11, 2100);
        addSkyCoin(h, Gravity.TOP | Gravity.START, 34, 96, 12, 1800);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);

        LinearLayout hud = new LinearLayout(this);
        hudService = MarioTheme.label(this, "", 17, 0xFFFFFFFF);
        hud.addView(hudColumn("服务", hudService));
        LinearLayout runRow = new LinearLayout(this);
        runRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView coin = new ImageView(this);
        coin.setImageDrawable(PixelArt.sprite(this, Sprites.coin(), 14));
        runRow.addView(coin);
        hudRun = MarioTheme.label(this, "", 17, 0xFFFFFFFF);
        runRow.addView(hudRun);
        hud.addView(hudColumn("RUN", runRow));
        hudState = MarioTheme.label(this, "", 17, 0xFFFFFFFF);
        hud.addView(hudColumn("状态", hudState));
        inner.addView(hud);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView q1 = blockIcon(20);
        ImageView q2 = blockIcon(20);
        TextView title = MarioTheme.label(this, "MARIO 任务助手", 24, 0xFFFFFFFF);
        titleRow.addView(q1);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.leftMargin = MarioTheme.dp(this, 10);
        tlp.rightMargin = MarioTheme.dp(this, 10);
        titleRow.addView(title, tlp);
        titleRow.addView(q2);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-2, -2);
        titleLp.topMargin = MarioTheme.dp(this, 18);
        titleLp.gravity = Gravity.CENTER_HORIZONTAL;
        inner.addView(titleRow, titleLp);
        h.addView(inner);
        return h;
    }

    private LinearLayout hudColumn(String label, View value) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(MarioTheme.label(this, label, 11, 0xFFC7D4F8));
        col.addView(value);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        return col;
    }

    private ImageView blockIcon(float dp) {
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(PixelArt.sprite(this, Sprites.questionBlock(), dp));
        return iv;
    }

    private void addCloud(FrameLayout header, int gravity, int marginDp, int topDp, float sizeDp) {
        ImageView cloud = new ImageView(this);
        cloud.setImageDrawable(PixelArt.sprite(this, Sprites.cloud(), sizeDp));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, gravity);
        if ((gravity & Gravity.START) != 0) lp.leftMargin = MarioTheme.dp(this, marginDp);
        else lp.rightMargin = MarioTheme.dp(this, marginDp);
        lp.topMargin = MarioTheme.dp(this, topDp);
        header.addView(cloud, lp);
    }

    private TextView section(String text) {
        return MarioTheme.label(this, "▶ " + text, 13, 0xFFFFFFFF);
    }

    private View resultBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(MarioTheme.messageBoxBg(this));
        int bp = MarioTheme.dp(this, 14);
        box.setPadding(bp, bp, bp, bp);
        box.addView(MarioTheme.label(this, "运行结果", 12, 0xFF8A8A8A, false));
        resultStatus = MarioTheme.label(this, "", 14, 0xFF1A1A1A, false);
        box.addView(resultStatus);
        return box;
    }

    /** 底部地面装饰：砖块地坪 + 来回跑动的马里奥 + 头顶待拾取的金币。 */
    private View footer() {
        FrameLayout f = new FrameLayout(this);
        BitmapDrawable ground = new BitmapDrawable(getResources(),
                PixelArt.scale(Sprites.brickTile(), MarioTheme.dp(this, 22), MarioTheme.dp(this, 22)));
        ground.setFilterBitmap(false);
        ground.setTileModeX(Shader.TileMode.REPEAT);
        View groundView = new View(this);
        groundView.setBackground(ground);
        f.addView(groundView, new FrameLayout.LayoutParams(-1, MarioTheme.dp(this, 22), Gravity.BOTTOM));

        hero = new ImageView(this);
        hero.setImageDrawable(PixelArt.sprite(this, Sprites.mario(), 34));
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        mlp.leftMargin = 0;
        mlp.bottomMargin = MarioTheme.dp(this, 20);
        f.addView(hero, mlp);

        pickupCoin = new ImageView(this);
        pickupCoin.setImageDrawable(PixelArt.sprite(this, Sprites.coin(), 14));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        plp.leftMargin = 0;
        plp.bottomMargin = MarioTheme.dp(this, 54);
        f.addView(pickupCoin, plp);
        pickupCoin.setVisibility(View.INVISIBLE);

        f.setClipChildren(false); // 起跳时头顶金币会越过 footer 上沿
        stage = f;
        return f;
    }

    /** 内容下方的空天空：散布会转动的金币。 */
    private View skyDecor() {
        FrameLayout f = new FrameLayout(this);
        f.setLayoutParams(new LinearLayout.LayoutParams(-1, MarioTheme.dp(this, 250)));
        addSkyCoin(f, Gravity.TOP | Gravity.START, 42, 26, 14, 1500);
        addSkyCoin(f, Gravity.TOP | Gravity.END, 72, 10, 12, 2100);
        addSkyCoin(f, Gravity.TOP | Gravity.START, 252, 88, 13, 1800);
        addSkyCoin(f, Gravity.TOP | Gravity.END, 168, 68, 11, 2400);
        addSkyCoin(f, Gravity.TOP | Gravity.START, 150, 158, 12, 2000);
        return f;
    }

    private void addSkyCoin(FrameLayout parent, int gravity, int marginDp, int topDp, float sizeDp, int periodMs) {
        ImageView coin = new ImageView(this);
        coin.setImageDrawable(PixelArt.sprite(this, Sprites.coin(), sizeDp));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, gravity);
        if ((gravity & Gravity.START) != 0) lp.leftMargin = MarioTheme.dp(this, marginDp);
        else lp.rightMargin = MarioTheme.dp(this, marginDp);
        lp.topMargin = MarioTheme.dp(this, topDp);
        parent.addView(coin, lp);
        skyCoins.add(coin);
        skyCoinPeriods.add((long) periodMs);
    }

    /** 马里奥从画面左侧跑到右侧，循环往返；途中不定期起跳收集头顶金币。 */
    private void startAnimations() {
        if (hero == null || stage == null) return;
        stopAnimations();
        hero.post(() -> {
            if (!resumed || hero.getWidth() == 0) return;
            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(12000);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            final int margin = MarioTheme.dp(this, 6);
            anim.addUpdateListener(a -> {
                float travel = Math.max(1f, stage.getWidth() - hero.getWidth() - margin * 2f);
                float f = (float) a.getAnimatedValue();
                hero.setTranslationX(margin + f * travel);
                if (jumpLift == 0f) {
                    float steps = f * travel / MarioTheme.dp(this, 10);
                    hero.setTranslationY(-Math.abs((float) Math.sin(steps * Math.PI)) * MarioTheme.dp(this, 2));
                } else {
                    hero.setTranslationY(-jumpLift);
                }
                if (pickupCoin.getVisibility() == View.VISIBLE) {
                    pickupCoin.setTranslationX(hero.getTranslationX()
                            + (hero.getWidth() - pickupCoin.getWidth()) / 2f);
                }
            });
            walker = anim;
            anim.start();
            ticker.postDelayed(coinAction, 2600);
        });
        for (int i = 0; i < skyCoins.size(); i++) {
            final ImageView coin = skyCoins.get(i);
            ValueAnimator spin = ValueAnimator.ofFloat(1f, 0.15f, 1f);
            spin.setDuration(skyCoinPeriods.get(i));
            spin.setStartDelay(i * 300L);
            spin.setRepeatCount(ValueAnimator.INFINITE);
            spin.setInterpolator(new LinearInterpolator());
            spin.addUpdateListener(a -> coin.setScaleX((float) a.getAnimatedValue()));
            spin.start();
            spins.add(spin);
        }
    }

    private void collectCoin() {
        if (hero == null || pickupCoin == null || walker == null) return;
        if (jump != null && jump.isRunning()) return;
        pickupCoin.setAlpha(1f);
        pickupCoin.setVisibility(View.VISIBLE);
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(700);
        final float hop = MarioTheme.dp(this, 24);
        anim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            jumpLift = (float) Math.sin(t * Math.PI) * hop;
            pickupCoin.setTranslationX(hero.getTranslationX()
                    + (hero.getWidth() - pickupCoin.getWidth()) / 2f);
            pickupCoin.setTranslationY(-jumpLift - t * MarioTheme.dp(this, 16));
            pickupCoin.setAlpha(t < 0.7f ? 1f : Math.max(0f, (1f - t) / 0.3f));
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                jumpLift = 0f;
                pickupCoin.setVisibility(View.INVISIBLE);
                if (walker != null) {
                    ticker.postDelayed(coinAction, 3600 + (long) (Math.random() * 2600));
                }
            }
        });
        jump = anim;
        anim.start();
    }

    private void stopAnimations() {
        ticker.removeCallbacks(coinAction);
        if (walker != null) { walker.cancel(); walker = null; }
        if (jump != null) { jump.cancel(); jump = null; }
        jumpLift = 0f;
        for (ValueAnimator spin : spins) spin.cancel();
        spins.clear();
        if (pickupCoin != null) pickupCoin.setVisibility(View.INVISIBLE);
    }

    private View stacked(View child, int topMarginDp, int bottomMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = MarioTheme.dp(this, topMarginDp);
        lp.bottomMargin = MarioTheme.dp(this, bottomMarginDp);
        child.setLayoutParams(lp);
        return child;
    }

    private View stretch(View child) {
        child.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        return child;
    }

    private View gap(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(MarioTheme.dp(this, dp), 1));
        return v;
    }

    /** 出发前检查：逐项读取实际授权状态；读不到的系统权限如实标注，不假装满足。 */
    private String buildChecklist() {
        boolean a11y = accessibilityEnabled();
        boolean notify = notificationsEnabled();
        boolean overlay = Settings.canDrawOverlays(this);
        boolean battery = batteryUnrestricted();
        Boolean popup = isMiui() ? miuiBackgroundPopup() : null;
        StringBuilder sb = new StringBuilder();
        appendCheck(sb, a11y, "无障碍服务");
        appendCheck(sb, notify, "通知权限");
        appendCheck(sb, overlay, "显示悬浮窗（后台启动豁免）");
        if (isMiui()) {
            if (popup == null) sb.append("⚠️ 后台弹出界面（MIUI）：系统未开放读取，请到「其他权限」确认\n");
            else appendCheck(sb, popup, "后台弹出界面（MIUI）");
        }
        appendCheck(sb, battery, "省电策略：无限制");
        boolean all = a11y && notify && overlay && battery && (!isMiui() || Boolean.TRUE.equals(popup));
        if (!all) {
            sb.append("\n未满足项请先修复。请检查系统权限设置。\n")
                    .append("另：最近任务里锁定本应用，运行期间不要划掉。");
        }
        return sb.toString().trim();
    }

    private static void appendCheck(StringBuilder sb, boolean ok, String label) {
        sb.append(ok ? "✅ " : "❌ ").append(label).append('\n');
    }

    private Intent overlaySettingsIntent() {
        return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.fromParts("package", getPackageName(), null));
    }

    private boolean notificationsEnabled() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return false;
        return android.os.Build.VERSION.SDK_INT < 33
                || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private boolean batteryUnrestricted() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private static boolean isMiui() {
        try {
            Class<?> props = Class.forName("android.os.SystemProperties");
            Object name = props.getMethod("get", String.class).invoke(null, "ro.miui.ui.version.name");
            return name instanceof String && !((String) name).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /** MIUI 自定义 op 10021 = 后台弹出界面；无公开 API，只能反射隐藏方法读取。 */
    private Boolean miuiBackgroundPopup() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            if (ops == null) return null;
            java.lang.reflect.Method check = AppOpsManager.class.getMethod(
                    "checkOpNoThrow", int.class, int.class, String.class);
            Object result = check.invoke(ops, 10021, android.os.Process.myUid(), getPackageName());
            if (!(result instanceof Integer)) return null;
            Diag.i("MarioAdDiag", "miui op 10021 mode=" + result);
            return (Integer) result == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            Diag.i("MarioAdDiag", "miui op 10021 unavailable: " + e);
            return null;
        }
    }

    private boolean accessibilityEnabled() {
        AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        if (manager == null) return false;
        for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null
                    && getPackageName().equals(info.getResolveInfo().serviceInfo.packageName)
                    && TaskService.class.getName().equals(info.getResolveInfo().serviceInfo.name)) {
                return true;
            }
        }
        return false;
    }

    private void refreshAll(boolean accessibilityEnabled) {
        TaskService service = TaskService.connected();
        hudService.setText(accessibilityEnabled ? "ON" : "OFF");
        hudService.setTextColor(accessibilityEnabled ? 0xFFB8FF7A : 0xFFFF6B5A);
        displayedBusy = service != null && service.busy();
        hudState.setText(displayedBusy ? "进行中" : "待命");
        runControl.setText(displayedBusy ? "停止运行" : "启动运行");
        runControl.setBackground(MarioTheme.blockButtonBg(this, displayedBusy ? MarioTheme.DANGER : MarioTheme.PIPE));
        runControl.setCompoundDrawablesWithIntrinsicBounds(
                PixelArt.sprite(this, displayedBusy ? Sprites.bomb() : Sprites.leaf(), 24), null, null, null);
        hudRun.setText(" ×" + prefs.getInt("run_count", 0));
        resultStatus.setText(prefs.getString("last_result", "尚无运行记录。"));
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refreshAll(accessibilityEnabled());
        ticker.post(statusAction);
        startAnimations();
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false;
        ticker.removeCallbacks(statusAction);
        stopAnimations();
    }
}
