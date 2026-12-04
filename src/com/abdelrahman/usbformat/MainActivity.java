/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-usbformat-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.abdelrahman.usbformat;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final String ACTION_PERM = "com.abdelrahman.usbformat.USB_PERMISSION";
    private static final int BG = 0xFF121212, CARD = 0xFF1E1E1E, TXT = 0xFFF5F5F5, SUB = 0xFFB0B0B0, RED = 0xFFD32F2F;
    private static final int AMBER_BG = 0xFF2E2410, AMBER_EDGE = 0xFFB8860B, AMBER_TXT = 0xFFE0B040;

    private UsbManager mgr;
    private final List<UsbDevice> devs = new ArrayList<>();
    private UsbDevice selDev;
    private UsbMassStorage stick;
    private boolean formatting;
    private boolean helpVisible;
    private boolean wipeVisible, benchVisible, benchHelpVisible, wiping, benching;
    private Wiper activeWiper;
    private Bencher activeBencher;
    private int selWipeMethod, selBenchMode, selBenchType;
    private boolean otgVisible;
    private TextView otgStatusTxt, otgSubTxt;
    private View mainView;
    private SharedPreferences prefs;

    private Spinner devSpin, fsSpin, clSpin, ptSpin;
    private EditText labelEdit;
    private TextView infoTxt, logTxt;
    private Button refreshBtn, formatBtn;
    private ProgressBar bar;
    private ScrollView logScroll;

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (ACTION_PERM.equals(a)) {
                UsbDevice d = i.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                if (i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && d != null) connect(d);
                else toast("تم رفض إذن USB");
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(a)) {
                refresh();
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(a)) {
                closeStick();
                refresh();
            }
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        mgr = (UsbManager) getSystemService(USB_SERVICE);
        prefs = getSharedPreferences("usbformat", 0);
        buildUi();
        IntentFilter f = new IntentFilter();
        f.addAction(ACTION_PERM);
        f.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rx, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(rx, f);
        if (getPackageManager().hasSystemFeature("android.hardware.usb.host"))
            refresh();
        else
            infoTxt.setText("هذا الهاتف لا يدعم USB OTG");
        if (!prefs.getBoolean("help_seen", false)) showHelp();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(rx); } catch (Exception ignored) {}
        if (activeWiper != null) activeWiper.cancel();
        if (activeBencher != null) activeBencher.cancel();
        closeStick();
    }

    @Override public void onBackPressed() {
        if (wiping || benching) { toast("التشغيل جاري — استخدم زر الإلغاء"); return; }
        if (helpVisible) closeHelp();
        else if (wipeVisible || benchVisible || benchHelpVisible || otgVisible) closeSub();
        else super.onBackPressed();
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(24));
        sv.addView(root);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("تهيئة USB", 24, TXT, true);
        title.setGravity(Gravity.CENTER);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView help = text("؟", 22, TXT, true);
        help.setGravity(Gravity.CENTER);
        GradientDrawable hg = new GradientDrawable();
        hg.setColor(CARD);
        hg.setCornerRadius(dp(20));
        help.setBackground(hg);
        help.setOnClickListener(v -> showHelpDialog());
        titleRow.addView(help, new LinearLayout.LayoutParams(dp(40), dp(40)));
        titleRow.setPadding(0, dp(8), 0, dp(16));
        root.addView(titleRow);

        LinearLayout devCard = card();
        devCard.addView(text("الجهاز", 16, SUB, true));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        devSpin = new Spinner(this);
        row.addView(devSpin, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        refreshBtn = new Button(this);
        refreshBtn.setText("تحديث");
        refreshBtn.setOnClickListener(v -> refresh());
        row.addView(refreshBtn);
        devCard.addView(row);
        infoTxt = text("وصّل فلاشة USB بمدخل OTG", 14, SUB, false);
        infoTxt.setPadding(0, dp(8), 0, 0);
        devCard.addView(infoTxt);
        root.addView(devCard);

        LinearLayout optCard = card();
        optCard.addView(text("خيارات التهيئة", 16, SUB, true));
        fsSpin = spinner(optCard, "نظام الملفات", new String[]{"FAT32", "EXFAT", "FAT16"});
        clSpin = spinner(optCard, "حجم الكتلة", new String[]{"القيمة الافتراضية"});
        ptSpin = spinner(optCard, "جدول التقسيم", new String[]{"MBR", "GPT"});
        optCard.addView(text("اسم الوحدة", 15, TXT, false));
        labelEdit = new EditText(this);
        labelEdit.setTextColor(TXT);
        labelEdit.setHint("USB");
        labelEdit.setHintTextColor(SUB);
        labelEdit.setSingleLine();
        labelEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        optCard.addView(labelEdit);
        TextView warn = text("⚠ التهيئة تمسح جميع البيانات على الفلاشة نهائياً", 14, RED, true);
        warn.setPadding(0, dp(12), 0, 0);
        optCard.addView(warn);
        root.addView(optCard);

        formatBtn = new Button(this);
        formatBtn.setText("تهيئة");
        formatBtn.setTextSize(18);
        formatBtn.setTextColor(Color.WHITE);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(RED);
        gd.setCornerRadius(dp(10));
        formatBtn.setBackground(gd);
        formatBtn.setEnabled(false);
        formatBtn.setOnClickListener(v -> confirm());
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, dp(56));
        flp.setMargins(0, dp(16), 0, dp(8));
        root.addView(formatBtn, flp);

        Button wipeBtn = outlineBtn("مسح آمن (Wipe)", RED);
        wipeBtn.setOnClickListener(v -> showWipe());
        root.addView(wipeBtn);
        Button benchBtn = outlineBtn("اختبار السرعة (Benchmark)", 0xFF888888);
        benchBtn.setOnClickListener(v -> showBench());
        root.addView(benchBtn);

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        root.addView(bar, new LinearLayout.LayoutParams(-1, dp(10)));

        logScroll = new ScrollView(this);
        logTxt = text("", 13, SUB, false);
        logScroll.addView(logTxt);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, 0, 1);
        llp.setMargins(0, dp(12), 0, 0);
        root.addView(logScroll, llp);

        devSpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { onDevicePicked(pos); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        fsSpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { updateClusterOptions(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        ptSpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { updateClusterOptions(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        mainView = sv;
        setContentView(sv);
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(10), dp(16), dp(14));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(CARD);
        gd.setCornerRadius(dp(14));
        l.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6));
        l.setLayoutParams(lp);
        return l;
    }

    private Spinner spinner(LinearLayout parent, String label, String[] items) {
        parent.addView(text(label, 15, TXT, false));
        Spinner s = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(ad);
        parent.addView(s);
        return s;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // -------------------------------------------------------------- help

    private void showHelp() {
        helpVisible = true;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(24));
        sv.addView(root);

        TextView title = text("مساعدة", 24, TXT, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView intro = text("التطبيق بيمسح الفلاشة بالكامل ويجهّزها بقسم واحد نضيف بنظام الملفات اللي بتختاره.", 15, TXT, false);
        root.addView(intro);

        root.addView(text("طريقة الاستخدام", 18, TXT, true));
        LinearLayout steps = card();
        step(steps, 1, "وصّل الفلاشة بمدخل OTG واختارها من قايمة الجهاز.");
        step(steps, 2, "اختار نظام الملفات (لو مش متأكد: FAT32، أو EXFAT للملفات 4 جيجا أو أكتر).");
        step(steps, 3, "اكتب اسم للوحدة لو حابب.");
        step(steps, 4, "اضغط «تهيئة» واكتب كلمة التأكيد.");
        root.addView(steps);

        root.addView(text("مهم", 18, TXT, true));
        LinearLayout imp = new LinearLayout(this);
        imp.setOrientation(LinearLayout.VERTICAL);
        imp.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable ig = new GradientDrawable();
        ig.setColor(AMBER_BG);
        ig.setStroke(dp(1), AMBER_EDGE);
        ig.setCornerRadius(dp(14));
        imp.setBackground(ig);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.setMargins(0, dp(6), 0, dp(6));
        imp.setLayoutParams(ilp);
        imp.addView(text("⚠ كل حاجة على الفلاشة بتتمسح نهائياً ومفيش تراجع.", 15, AMBER_TXT, false));
        imp.addView(text("⚠ لو التهيئة اتقطعت في النص (فصلت الفلاشة أو قفلت التطبيق) الفلاشة ممكن ما تشتغلش لحد ما تعيد تهيئتها.", 15, AMBER_TXT, false));
        root.addView(imp);

        root.addView(text("الأزرار والاختيارات", 18, TXT, true));
        LinearLayout opts = card();
        opts.addView(text("نظام الملفات", 16, TXT, true));
        opts.addView(text("FAT32 بيشتغل في كل حتة تقريباً لكن مش بيستوعب ملف واحد 4 جيجا أو أكتر. EXFAT مناسب للملفات الكبيرة وبيشتغل على ويندوز وماك ومعظم الشاشات والعربيات الحديثة. FAT16 للأجهزة القديمة بس ولحد 4 جيجا. الاختيارات اللي مش بتناسب حجم فلاشتك بتتخفي من القايمة.", 14, SUB, false));
        opts.addView(text("حجم الكتلة", 16, TXT, true));
        opts.addView(text("سيبها على «القيمة الافتراضية» لو مش متأكد. القيم اللي مش بتتوافق مع الفلاشة بتتخفي.", 14, SUB, false));
        opts.addView(text("جدول التقسيم", 16, TXT, true));
        opts.addView(text("MBR (الافتراضي) بيشتغل مع الكمبيوترات القديمة والجديدة ومعظم الأجهزة. GPT مطلوب للأقراص أكبر من 2 تيرا.", 14, SUB, false));
        root.addView(opts);

        root.addView(text("أسئلة شائعة", 18, TXT, true));
        LinearLayout faq = card();
        qa(faq, "ليه FAT16 أو FAT32 مش ظاهرين في القايمة؟",
                "التطبيق بيخفي اللي مش هيشتغل مع حجم فلاشتك: FAT16 للفلاشات لحد 4 جيجا بس، وFAT32 بيحتاج مساحة كافية (فلاشة صغيرة أوي مش هتنفع)، وفوق 2 تيرا لازم GPT.");
        qa(faq, "موبايلي مش بيقرا الفلاشة بعد التهيئة، ليه؟",
                "موبايلك ممكن ما يدعمش الصيغة نفسها (زي EXFAT على موبايلات قديمة). الفلاشة سليمة وهتشتغل على الأجهزة اللي بتدعم الصيغة دي.");
        qa(faq, "أقدر أرجّع ملفاتي بعد التهيئة؟",
                "مش من التطبيق. برامج استرجاع الملفات ممكن ترجّع بعضها طالما ما اتكتبش حاجة جديدة على الفلاشة، لكن مفيش ضمان.");
        qa(faq, "إيه الفرق بين التهيئة والمسح الآمن؟",
                "التهيئة بتجهّز الفلاشة للاستخدام بسرعة (بتمسح الفهارس بس). المسح الآمن بيكتب على كل قطاع مرة أو أكتر عشان يصعّب استرجاع الملفات، وبياخد وقت أطول بكتير.");
        root.addView(faq);

        Button got = new Button(this);
        got.setText("فهمت");
        got.setTextSize(18);
        got.setTextColor(Color.WHITE);
        GradientDrawable gg = new GradientDrawable();
        gg.setColor(RED);
        gg.setCornerRadius(dp(10));
        got.setBackground(gg);
        got.setOnClickListener(v -> closeHelp());
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(56));
        glp.setMargins(0, dp(16), 0, dp(8));
        root.addView(got, glp);

        setContentView(sv);
    }

    private void step(LinearLayout parent, int n, String s) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView num = new TextView(this);
        num.setText(String.valueOf(n));
        num.setTextColor(TXT);
        num.setTextSize(16);
        num.setGravity(Gravity.CENTER);
        GradientDrawable ng = new GradientDrawable();
        ng.setShape(GradientDrawable.OVAL);
        ng.setColor(0xFF3A3A3A);
        num.setBackground(ng);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(32), dp(32));
        nlp.setMargins(dp(8), 0, dp(12), 0);
        row.addView(num, nlp);
        TextView t = text(s, 15, TXT, false);
        t.setPadding(0, 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row);
    }

    private void qa(LinearLayout parent, String q, String a) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView qt = text(q, 15, TXT, true);
        head.addView(qt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = text("˅", 16, SUB, true);
        head.addView(arrow);
        box.addView(head);
        TextView at = text(a, 14, SUB, false);
        at.setVisibility(View.GONE);
        box.addView(at);
        head.setOnClickListener(v -> {
            boolean show = at.getVisibility() == View.GONE;
            at.setVisibility(show ? View.VISIBLE : View.GONE);
            arrow.setText(show ? "˄" : "˅");
        });
        parent.addView(box);
        View div = new View(this);
        div.setBackgroundColor(0xFF333333);
        parent.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void closeHelp() {
        prefs.edit().putBoolean("help_seen", true).apply();
        closeSub();
    }

    private void closeSub() {
        helpVisible = false;
        wipeVisible = false;
        benchVisible = false;
        benchHelpVisible = false;
        otgVisible = false;
        otgStatusTxt = null;
        otgSubTxt = null;
        setContentView(mainView);
    }

    private Button outlineBtn(String label, int edge) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setTextColor(TXT);
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setStroke(dp(1), edge);
        g.setCornerRadius(dp(10));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private TextView helpLine(LinearLayout parent, String s) {
        TextView t = text(s, 13, SUB, false);
        parent.addView(t);
        return t;
    }



    // ---------------------------------------------------- help dialog/otg

    private void showHelpDialog() {
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, pad, pad, dp(8));
        TextView title = text("مساعدة", 20, TXT, true);
        box.addView(title);

        Button otg = bigDarkBtn("إزاي تفعّل توصيل OTG");
        otg.setOnClickListener(v -> { });
        box.addView(otg);
        Button how = bigDarkBtn("شرح التهيئة والخيارات");
        box.addView(how);

        LinearLayout brow = new LinearLayout(this);
        brow.setOrientation(LinearLayout.HORIZONTAL);
        brow.setGravity(Gravity.CENTER_VERTICAL);
        brow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        brow.setPadding(0, dp(10), 0, dp(4));
        TextView about = text("حول", 15, TXT, true);
        brow.addView(about);
        TextView sig = text("عبدالرحمن عبدالونيس\n01029045206", 12, SUB, false);
        sig.setGravity(Gravity.CENTER);
        sig.setPadding(0, 0, 0, 0);
        brow.addView(sig, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cancel = text("إلغاء", 15, TXT, true);
        brow.addView(cancel);
        box.addView(brow);

        b.setView(box);
        AlertDialog d = b.show();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        otg.setOnClickListener(v -> { d.dismiss(); showOtg(); });
        how.setOnClickListener(v -> { d.dismiss(); showHelp(); });
        about.setOnClickListener(v -> { d.dismiss(); showAbout(); });
        cancel.setOnClickListener(v -> d.dismiss());
    }

    private Button bigDarkBtn(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setTextColor(TXT);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF0D0D0D);
        g.setCornerRadius(dp(10));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(58));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private void showAbout() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog)
                .setTitle("تهيئة USB")
                .setMessage("الإصدار 1.1\n\nتهيئة ومسح آمن واختبار سرعة فلاشات USB من غير روت.\nمجاني وبدون إعلانات.\n\nعبدالرحمن عبدالونيس\n01029045206")
                .setPositiveButton("تمام", null)
                .show();
    }

    private void updateOtgStatus() {
        if (otgStatusTxt == null) return;
        if (devs.isEmpty()) {
            otgStatusTxt.setText("لم يتم العثور على جهاز USB");
            otgSubTxt.setText("وصّل الفلاشة بالموبايل بمحوّل OTG. الحالة بتتحدث أول ما تتوصل.");
        } else {
            UsbDevice d = devs.get(0);
            String n = d.getProductName();
            if (n == null || n.trim().isEmpty()) n = "USB";
            otgStatusTxt.setText("متصل: " + n);
            otgSubTxt.setText("الجهاز متوصل وجاهز. ارجع واختاره من قايمة الجهاز.");
        }
    }

    private void showOtg() {
        otgVisible = true;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(24));
        sv.addView(root);

        LinearLayout trow = new LinearLayout(this);
        trow.setOrientation(LinearLayout.HORIZONTAL);
        trow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("التوصيل بـ OTG", 22, TXT, true);
        title.setGravity(Gravity.CENTER);
        trow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView back = text("رجوع", 15, SUB, true);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> closeSub());
        trow.addView(back, new LinearLayout.LayoutParams(dp(70), dp(40)));
        root.addView(trow);

        LinearLayout status = card();
        LinearLayout srow = new LinearLayout(this);
        srow.setOrientation(LinearLayout.HORIZONTAL);
        srow.setGravity(Gravity.CENTER_VERTICAL);
        TextView ic = text("🔌", 30, TXT, false);
        srow.addView(ic);
        LinearLayout scol = new LinearLayout(this);
        scol.setOrientation(LinearLayout.VERTICAL);
        scol.setPadding(dp(12), 0, 0, 0);
        otgStatusTxt = text("...", 17, TXT, true);
        otgSubTxt = text("", 13, SUB, false);
        scol.addView(otgStatusTxt);
        scol.addView(otgSubTxt);
        srow.addView(scol, new LinearLayout.LayoutParams(0, -2, 1));
        status.addView(srow);
        root.addView(status);

        String man = android.os.Build.MANUFACTURER == null ? "" : android.os.Build.MANUFACTURER;
        LinearLayout brand = card();
        brand.addView(text("على جهازك (" + man + ")", 16, SUB, true));
        String ml = man.toLowerCase(java.util.Locale.US);
        if (ml.contains("oppo") || ml.contains("realme") || ml.contains("oneplus")) {
            brand.addView(text("الموبايل ده بيقفل OTG لتوفير البطارية. فعّله:", 15, TXT, false));
            step(brand, 1, "افتح الإعدادات");
            step(brand, 2, "اضغط «إعدادات إضافية»");
            step(brand, 3, "فعّل «توصيل OTG»");
            brand.addView(text("بيتقفل لوحده بعد حوالي 10 دقايق من غير جهاز متوصل، فممكن تحتاج تفعّله تاني كل مرة. مش لاقيه؟ ابحث في الإعدادات عن «OTG».", 13, SUB, false));
        } else if (ml.contains("vivo")) {
            step(brand, 1, "افتح الإعدادات");
            step(brand, 2, "اضغط «المزيد من الإعدادات»");
            step(brand, 3, "فعّل «OTG»");
        } else if (ml.contains("xiaomi") || ml.contains("redmi") || ml.contains("poco")) {
            step(brand, 1, "افتح الإعدادات");
            step(brand, 2, "اضغط «إعدادات إضافية»");
            step(brand, 3, "فعّل «OTG» (في الموديلات اللي بتدعمه)");
            brand.addView(text("لو مش موجود، ابحث في الإعدادات عن «OTG».", 13, SUB, false));
        } else if (ml.contains("samsung") || ml.contains("huawei") || ml.contains("honor")) {
            brand.addView(text("OTG شغال تلقائياً في معظم أجهزة " + man + " — وصّل الفلاشة مباشرة بمحوّل OTG.", 15, TXT, false));
        } else {
            brand.addView(text("ابحث في الإعدادات عن «OTG» وفعّله لو موجود، وبعدين وصّل الفلاشة.", 15, TXT, false));
        }
        Button open = bigDarkBtn("فتح الإعدادات");
        open.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
            catch (Exception e) { toast("مش قادر أفتح الإعدادات"); }
        });
        brand.addView(open);
        root.addView(brand);

        LinearLayout tips = card();
        tips.addView(text("مش لاقي الجهاز؟", 16, SUB, true));
        tips.addView(text("• استخدم محوّل OTG أو فلاشة USB-C. كابلات الشحن فقط ما بتوصلش بيانات.", 14, TXT, false));
        tips.addView(text("• الهاردات ممكن تحتاج طاقة أكتر من اللي الموبايل بيديها. جرّب Hub بطاقة خارجية.", 14, TXT, false));
        tips.addView(text("• افصل الفلاشة، استنى ثواني، ووصّلها تاني.", 14, TXT, false));
        root.addView(tips);

        Button done = new Button(this);
        done.setText("تم");
        done.setTextSize(18);
        done.setTextColor(Color.WHITE);
        GradientDrawable dg = new GradientDrawable();
        dg.setColor(RED);
        dg.setCornerRadius(dp(10));
        done.setBackground(dg);
        done.setOnClickListener(v -> closeSub());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(56));
        dlp.setMargins(0, dp(16), 0, dp(8));
        root.addView(done, dlp);

        updateOtgStatus();
        setContentView(sv);
    }

    // --------------------------------------------------------------- wipe

    private static final String[] WIPE_NAMES = {
            "NIST SP 800-88 Clear (مرور واحد)",
            "Australian ISM (مروران)",
            "DoD 5220.22-M (3 مرورات)",
            "Schneier (7 مرورات)",
            "Gutmann (35 مروراً)"
    };
    private static final String[] WIPE_DESCS = {
            "مرور واحد: أصفار على كل قطاع. التوصية الأمريكية الحالية وتكفي لمعظم الناس. الأسرع.",
            "مروران ببيانات عشوائية ثم قراءة تحقق كاملة دايماً. مناسب للفلاش ميموري لأن موازنة التآكل ممكن تخلي المرور الواحد ما يوصلش لكل الخلايا.",
            "3 مرورات: أصفار، 0xFF، بيانات عشوائية، ثم تحقق كامل دايماً. معيار وزارة الدفاع الأمريكية من 1995؛ مش مستخدم رسمياً دلوقتي.",
            "7 مرورات: 0xFF، 0x00، ثم بيانات عشوائية 5 مرات. من كتاب Bruce Schneier سنة 1996.",
            "35 مروراً: 4 عشوائية + 27 نمط ثابت بترتيب عشوائي + 4 عشوائية. اتصمم سنة 1996 لأقراص مغناطيسية قديمة؛ صاحبه نفسه بيقول الأقراص الحديثة مش محتاجاه. بطيء جداً."
    };

    private void showWipe() {
        wipeVisible = true;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(24));
        sv.addView(root);

        LinearLayout trow = new LinearLayout(this);
        trow.setOrientation(LinearLayout.HORIZONTAL);
        trow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("مسح آمن", 24, TXT, true);
        title.setGravity(Gravity.CENTER);
        trow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView back = text("رجوع", 15, SUB, true);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> { if (!wiping) closeSub(); });
        trow.addView(back, new LinearLayout.LayoutParams(dp(70), dp(40)));
        root.addView(trow);

        root.addView(text("بيكتب على الفلاشة كلها مرة أو أكتر عشان يصعّب استرجاع الملفات. بعد المسح الفلاشة محتاجة تهيئة.", 14, SUB, false));

        final LinearLayout[] cards = new LinearLayout[WIPE_NAMES.length];
        final TextView[] dots = new TextView[WIPE_NAMES.length];
        for (int i = 0; i < WIPE_NAMES.length; i++) {
            final int idx = i;
            LinearLayout c = card();
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView dot = text("○", 20, SUB, true);
            dots[i] = dot;
            head.addView(dot);
            TextView nm = text(WIPE_NAMES[i], 15, TXT, true);
            head.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(head);
            c.addView(text(WIPE_DESCS[i], 13, SUB, false));
            c.setOnClickListener(v -> {
                selWipeMethod = idx;
                for (int j = 0; j < dots.length; j++) {
                    dots[j].setText(j == idx ? "◉" : "○");
                    dots[j].setTextColor(j == idx ? RED : SUB);
                }
            });
            cards[i] = c;
            root.addView(c);
        }
        selWipeMethod = 0;
        dots[0].setText("◉");
        dots[0].setTextColor(RED);

        root.addView(text("التحقق بعد المسح", 15, TXT, false));
        Spinner verSpin = new Spinner(this);
        ArrayAdapter<String> vad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                new String[]{"تحقق بعينات عشوائية", "بدون تحقق", "تحقق كامل (أبطأ)"});
        vad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        verSpin.setAdapter(vad);
        root.addView(verSpin);

        LinearLayout warn = new LinearLayout(this);
        warn.setOrientation(LinearLayout.VERTICAL);
        warn.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable wg = new GradientDrawable();
        wg.setColor(AMBER_BG);
        wg.setStroke(dp(1), AMBER_EDGE);
        wg.setCornerRadius(dp(14));
        warn.setBackground(wg);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
        wlp.setMargins(0, dp(10), 0, dp(6));
        warn.setLayoutParams(wlp);
        warn.addView(text("⚠ المسح بيمسح كل حاجة على الفلاشة نهائياً.", 14, AMBER_TXT, true));
        warn.addView(text("⚠ فلاش ميموري: موازنة التآكل ممكن تمنع وصول المسح لكل الخلايا، فمفيش ضمان 100% للمسح البرمجي.", 14, AMBER_TXT, false));
        warn.addView(text("⚠ ممكن ياخد من دقائق لساعات حسب الحجم وعدد المرورات.", 14, AMBER_TXT, false));
        root.addView(warn);

        Button go = new Button(this);
        go.setText("مسح");
        go.setTextSize(18);
        go.setTextColor(Color.WHITE);
        GradientDrawable gg = new GradientDrawable();
        gg.setColor(RED);
        gg.setCornerRadius(dp(10));
        go.setBackground(gg);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(56));
        glp.setMargins(0, dp(14), 0, dp(6));
        root.addView(go, glp);

        ProgressBar wbar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        wbar.setMax(100);
        wbar.setVisibility(View.GONE);
        root.addView(wbar, new LinearLayout.LayoutParams(-1, dp(10)));

        TextView wlog = text("", 13, SUB, false);
        root.addView(wlog);

        Button cancel = outlineBtn("إلغاء المسح", 0xFF888888);
        cancel.setVisibility(View.GONE);
        cancel.setOnClickListener(v -> { if (activeWiper != null) activeWiper.cancel(); });
        root.addView(cancel);

        go.setOnClickListener(v -> {
            if (stick == null) { toast("وصّل فلاشة واختارها الأول"); return; }
            if (wiping) return;
            confirmTyped("تأكيد المسح", "هيمسح كل حاجة على الفلاشة نهائياً:\n" + infoTxt.getText(), "مسح",
                    () -> startWipe(Wiper.Method.values()[selWipeMethod], verSpin.getSelectedItemPosition(),
                            go, wbar, wlog, cancel));
        });

        setContentView(sv);
    }

    private void startWipe(Wiper.Method m, int verPos, Button go, ProgressBar wbar, TextView wlog, Button cancel) {
        final Wiper.Verify v = verPos == 1 ? Wiper.Verify.NONE : verPos == 2 ? Wiper.Verify.FULL : Wiper.Verify.SAMPLED;
        wiping = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        go.setEnabled(false);
        wbar.setVisibility(View.VISIBLE);
        wbar.setProgress(0);
        cancel.setVisibility(View.VISIBLE);
        wlog.setText("");
        log2(wlog, "بدأ المسح... " + WIPE_NAMES[selWipeMethod]);
        new Thread(() -> {
            Wiper w = new Wiper();
            activeWiper = w;
            try {
                w.wipe(stick, m, v, new Wiper.Progress() {
                    @Override public void stage(String s) { log2(wlog, "• " + s); }
                    @Override public void percent(int p) { runOnUiThread(() -> wbar.setProgress(p)); }
                });
                runOnUiThread(() -> {
                    wbar.setProgress(100);
                    log2(wlog, "✔ اكتمل المسح");
                    doneDialog("اكتمل المسح", "الفلاشة اتمسحت بالكامل. اعمل تهيئة قبل الاستخدام.");
                });
            } catch (Wiper.CancelledException e) {
                runOnUiThread(() -> {
                    log2(wlog, "✖ اتلغى");
                    doneDialog("اتلغى المسح", "الفلاشة مش ممسوحة بالكامل. اعمل مسح أو تهيئة قبل الاستخدام.");
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                runOnUiThread(() -> {
                    log2(wlog, "✖ فشل: " + msg);
                    doneDialog("فشل المسح", msg);
                });
            } finally {
                runOnUiThread(() -> {
                    wiping = false;
                    activeWiper = null;
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    go.setEnabled(true);
                    cancel.setVisibility(View.GONE);
                });
            }
        }).start();
    }

    // ----------------------------------------------------------- benchmark

    private void showBench() {
        benchVisible = true;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(24));
        sv.addView(root);

        LinearLayout trow = new LinearLayout(this);
        trow.setOrientation(LinearLayout.HORIZONTAL);
        trow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("اختبار السرعة", 24, TXT, true);
        title.setGravity(Gravity.CENTER);
        trow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView hlp = text("؟", 20, TXT, true);
        hlp.setGravity(Gravity.CENTER);
        GradientDrawable hg2 = new GradientDrawable();
        hg2.setColor(CARD);
        hg2.setCornerRadius(dp(18));
        hlp.setBackground(hg2);
        hlp.setOnClickListener(v -> showBenchHelp());
        trow.addView(hlp, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView back = text("رجوع", 15, SUB, true);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> { if (!benching) closeSub(); });
        trow.addView(back, new LinearLayout.LayoutParams(dp(70), dp(40)));
        root.addView(trow);

        root.addView(text("الوضع:", 16, TXT, true));
        String[] modes = {"تتابعي (Sequential)", "عشوائي (Random)", "الاتنين (Both)"};
        TextView[] mdots = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView dot = text(i == 0 ? "◉" : "○", 18, i == 0 ? RED : SUB, true);
            mdots[i] = dot;
            r.addView(dot);
            r.addView(text("  " + modes[i], 15, TXT, false));
            r.setPadding(dp(10), dp(4), 0, dp(4));
            r.setOnClickListener(v -> {
                selBenchMode = idx;
                for (int j = 0; j < 3; j++) { mdots[j].setText(j == idx ? "◉" : "○"); mdots[j].setTextColor(j == idx ? RED : SUB); }
            });
            root.addView(r);
        }
        selBenchMode = 0;

        root.addView(text("النوع:", 16, TXT, true));
        String[] types = {"قراءة فقط (آمن)", "قراءة / كتابة (نفس البيانات بترجع مكانها)"};
        TextView[] tdots = new TextView[2];
        TextView rwWarn = text("⚠ لو حصل انقطاع (فصلت الفلاشة لحظة كتابة) ممكن قطاع واحد يتأثر. الأفضل نسخة احتياطية.", 13, AMBER_TXT, false);
        rwWarn.setVisibility(View.GONE);
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView dot = text(i == 0 ? "◉" : "○", 18, i == 0 ? RED : SUB, true);
            tdots[i] = dot;
            r.addView(dot);
            r.addView(text("  " + types[i], 15, TXT, false));
            r.setPadding(dp(10), dp(4), 0, dp(4));
            r.setOnClickListener(v -> {
                selBenchType = idx;
                for (int j = 0; j < 2; j++) { tdots[j].setText(j == idx ? "◉" : "○"); tdots[j].setTextColor(j == idx ? RED : SUB); }
                rwWarn.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
            });
            root.addView(r);
        }
        selBenchType = 0;
        root.addView(rwWarn);

        Button go = new Button(this);
        go.setText("ابدأ");
        go.setTextSize(18);
        go.setTextColor(Color.WHITE);
        GradientDrawable gg = new GradientDrawable();
        gg.setColor(RED);
        gg.setCornerRadius(dp(10));
        go.setBackground(gg);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(56));
        glp.setMargins(0, dp(14), 0, dp(6));
        root.addView(go, glp);

        ProgressBar bbar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bbar.setMax(100);
        bbar.setVisibility(View.GONE);
        root.addView(bbar, new LinearLayout.LayoutParams(-1, dp(10)));

        TextView blog = text("", 13, SUB, false);
        root.addView(blog);

        TextView results = text("", 16, TXT, true);
        root.addView(results);

        Button cancel = outlineBtn("إلغاء", 0xFF888888);
        cancel.setVisibility(View.GONE);
        cancel.setOnClickListener(v -> { if (activeBencher != null) activeBencher.cancel(); });
        root.addView(cancel);

        go.setOnClickListener(v -> {
            if (stick == null) { toast("وصّل فلاشة واختارها الأول"); return; }
            if (benching) return;
            startBench(go, bbar, blog, results, cancel);
        });

        setContentView(sv);
    }

    private void showBenchHelp() {
        benchHelpVisible = true;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(24));
        sv.addView(root);

        TextView title = text("اختبار السرعة", 24, TXT, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        root.addView(text("بيقيس سرعة قراءة وكتابة الفلاشة بوحدة MB/s. ملفاتك بتفضل زي ما هي.", 15, TXT, false));

        root.addView(text("طريقة الاستخدام", 18, TXT, true));
        LinearLayout steps = card();
        step(steps, 1, "اختار الوضع والنوع.");
        step(steps, 2, "اضغط «ابدأ» واستنى في نفس الشاشة لما يخلص.");
        step(steps, 3, "اقرا السرعات في النتيجة.");
        root.addView(steps);

        root.addView(text("الأزرار والاختيارات", 18, TXT, true));
        LinearLayout opts = card();
        opts.addView(text("الوضع", 16, TXT, true));
        opts.addView(text("تتابعي (الافتراضي): ملفات كبيرة بتتقري أو تتكتب مرة واحدة، زي الفيديو. عشوائي: قطع صغيرة كتير في أماكن مختلفة، زي ملفات صغيرة كتير. الاتنين: واحد ورا التاني.", 14, SUB, false));
        opts.addView(text("النوع", 16, TXT, true));
        opts.addView(text("قراءة فقط (الافتراضي) ما بيكتبش حاجة خالص. قراءة / كتابة بيقيس الكتابة كمان، وبيكتب نفس البيانات اللي قراها مكانها بالظبط، فملفاتك بتفضل سليمة.", 14, SUB, false));
        root.addView(opts);

        root.addView(text("أسئلة شائعة", 18, TXT, true));
        LinearLayout faq = card();
        qa(faq, "ليه الفلاشة بطيئة؟",
                "فلاشات كتير رخيصة أو قديمة بتكون بطيئة، خصوصاً في العشوائي. الموبايل والكابل أو المحوّل وامتلاء الفلاشة كمان بيأثروا على السرعة.");
        qa(faq, "ليه نتيجة العشوائي أقل بكتير؟",
                "قراءة وكتابة قطع صغيرة كتير في أماكن مختلفة أبطأ دايماً من قطعة واحدة كبيرة متصلة.");
        qa(faq, "ليه النتيجة بتتغير كل مرة؟",
                "السرعة بتتأثر بحرارة الفلاشة وامتلائها وضغط التشغيل على الموبايل وقت الاختبار.");
        root.addView(faq);

        Button got = new Button(this);
        got.setText("فهمت");
        got.setTextSize(18);
        got.setTextColor(Color.WHITE);
        GradientDrawable gg = new GradientDrawable();
        gg.setColor(RED);
        gg.setCornerRadius(dp(10));
        got.setBackground(gg);
        got.setOnClickListener(v -> { benchHelpVisible = false; showBench(); });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(56));
        glp.setMargins(0, dp(16), 0, dp(8));
        root.addView(got, glp);

        setContentView(sv);
    }

    private void startBench(Button go, ProgressBar bbar, TextView blog, TextView results, Button cancel) {
        final Bencher.Mode mode = Bencher.Mode.values()[selBenchMode == 0 ? 0 : selBenchMode == 1 ? 1 : 2];
        final boolean rw = selBenchType == 1;
        benching = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        go.setEnabled(false);
        bbar.setVisibility(View.VISIBLE);
        bbar.setProgress(0);
        cancel.setVisibility(View.VISIBLE);
        blog.setText("");
        results.setText("");
        log2(blog, "بدأ الاختبار...");
        new Thread(() -> {
            Bencher b = new Bencher();
            activeBencher = b;
            try {
                Bencher.Result r = b.run(stick, mode, rw, new Bencher.Progress() {
                    @Override public void stage(String s) { log2(blog, "• " + s); }
                    @Override public void percent(int p) { runOnUiThread(() -> bbar.setProgress(p)); }
                });
                StringBuilder sb = new StringBuilder();
                if (r.seqReadMBs >= 0) sb.append(String.format("قراءة تتابعية: %.1f MB/s\n", r.seqReadMBs));
                if (r.seqWriteMBs >= 0) sb.append(String.format("كتابة تتابعية: %.1f MB/s\n", r.seqWriteMBs));
                if (r.randReadIOPS >= 0) sb.append(String.format("قراءة عشوائية: %.0f IOPS (%.2f MB/s)\n", r.randReadIOPS, r.randReadIOPS * 4096 / 1048576));
                if (r.randWriteIOPS >= 0) sb.append(String.format("كتابة عشوائية: %.0f IOPS (%.2f MB/s)", r.randWriteIOPS, r.randWriteIOPS * 4096 / 1048576));
                String out = sb.toString().trim();
                runOnUiThread(() -> {
                    bbar.setProgress(100);
                    log2(blog, "✔ خلص الاختبار");
                    results.setText(out);
                });
            } catch (Bencher.CancelledException e) {
                runOnUiThread(() -> log2(blog, "✖ اتلغى"));
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                runOnUiThread(() -> {
                    log2(blog, "✖ فشل: " + msg);
                    doneDialog("فشل الاختبار", msg);
                });
            } finally {
                runOnUiThread(() -> {
                    benching = false;
                    activeBencher = null;
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    go.setEnabled(true);
                    cancel.setVisibility(View.GONE);
                });
            }
        }).start();
    }

    private void log2(TextView t, String s) {
        runOnUiThread(() -> t.append(s + "\n"));
    }

    private interface OnOk { void run(); }

    private void confirmTyped(String title, String msg, String word, OnOk ok) {
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog);
        b.setTitle(title);
        b.setMessage(msg + "\n\nللتأكيد اكتب: " + word);
        final EditText in = new EditText(this);
        in.setHint(word);
        int pad = dp(20);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(pad, 0, pad, 0);
        wrap.addView(in, new LinearLayout.LayoutParams(-1, -2));
        b.setView(wrap);
        b.setPositiveButton(word, (dlg, w) -> {
            if (word.equals(in.getText().toString().trim())) ok.run();
            else toast("النص غير مطابق، اتلغى");
        });
        b.setNegativeButton("إلغاء", null);
        b.show();
    }

    // -------------------------------------------------------------- devices

    private void refresh() {
        closeStick();
        devs.clear();
        List<String> names = new ArrayList<>();
        for (UsbDevice d : mgr.getDeviceList().values()) {
            if (!UsbMassStorage.isMassStorage(d)) continue;
            devs.add(d);
            String n = d.getProductName();
            if (n == null || n.trim().isEmpty())
                n = String.format("USB %04X:%04X", d.getVendorId(), d.getProductId());
            names.add(n);
        }
        if (names.isEmpty()) names.add("لا يوجد جهاز USB");
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        devSpin.setAdapter(ad);
        devSpin.setSelection(0);
        selDev = null;
        infoTxt.setText(devs.isEmpty() ? "وصّل فلاشة USB بمدخل OTG واضغط تحديث" : "اختار الجهاز من القايمة");
        formatBtn.setEnabled(false);
        updateFsOptions(new String[]{"FAT32", "EXFAT", "FAT16"});
        updateClusterOptions();
        updateOtgStatus();
    }

    private void onDevicePicked(int pos) {
        if (pos < 0 || pos >= devs.size()) return;
        UsbDevice d = devs.get(pos);
        if (d.equals(selDev) && stick != null) return;
        closeStick();
        selDev = d;
        if (mgr.hasPermission(d)) connect(d);
        else {
            Intent i = new Intent(ACTION_PERM).setPackage(getPackageName());
            PendingIntent pi = PendingIntent.getBroadcast(this, 0, i, PendingIntent.FLAG_IMMUTABLE);
            mgr.requestPermission(d, pi);
            infoTxt.setText("جاري طلب إذن USB...");
        }
    }

    private void connect(UsbDevice d) {
        new Thread(() -> {
            try {
                UsbMassStorage u = UsbMassStorage.open(mgr, d);
                stick = u;
                runOnUiThread(() -> {
                    infoTxt.setText(u.deviceName() + " — " + sizeStr(u.blockCount() * (long) u.blockSize()));
                    formatBtn.setEnabled(true);
                    // hide filesystems that cannot work with this drive
                    String[] all = {"FAT32", "EXFAT", "FAT16"};
                    List<String> ok = new ArrayList<>();
                    for (String f : all) {
                        Formatter.Options o = new Formatter.Options();
                        o.fs = fsByName(f);
                        o.pt = pt();
                        try { Formatter.plan(u.blockSize(), u.blockCount(), o); ok.add(f); }
                        catch (IllegalArgumentException ignored) {}
                    }
                    updateFsOptions(ok.isEmpty() ? all : ok.toArray(new String[0]));
                    updateClusterOptions();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    infoTxt.setText("فشل فتح الجهاز: " + e.getMessage());
                    formatBtn.setEnabled(false);
                });
            }
        }).start();
    }

    private void updateFsOptions(String[] items) {
        Object prev = fsSpin.getSelectedItem();
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        fsSpin.setAdapter(ad);
        if (prev != null) {
            for (int i = 0; i < items.length; i++)
                if (items[i].equals(prev)) { fsSpin.setSelection(i); break; }
        }
    }

    private void closeStick() {
        if (stick != null) {
            try { stick.close(); } catch (Exception ignored) {}
            stick = null;
        }
    }

    private void updateClusterOptions() {
        if (stick == null) return;
        Formatter.Fs fs = fs();
        Formatter.Pt pt = pt();
        List<String> items = new ArrayList<>();
        try {
            Formatter.Options o = new Formatter.Options();
            o.fs = fs; o.pt = pt;
            Formatter.Plan p0 = Formatter.plan(stick.blockSize(), stick.blockCount(), o);
            items.add("القيمة الافتراضية (" + kb(p0.clusterBytes) + ")");
            for (int sz = 512; sz <= 32 * 1024 * 1024; sz *= 2) {
                if (sz == p0.clusterBytes) continue;
                Formatter.Options t = new Formatter.Options();
                t.fs = fs; t.pt = pt; t.clusterBytes = sz;
                try {
                    Formatter.plan(stick.blockSize(), stick.blockCount(), t);
                    items.add(kb(sz));
                } catch (IllegalArgumentException ignored) {}
            }
        } catch (IllegalArgumentException e) {
            items.add("القيمة الافتراضية");
        }
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        clSpin.setAdapter(ad);
        clSpin.setSelection(0);
    }

    private String kb(int bytes) {
        return bytes < 1024 * 1024 ? (bytes / 1024) + " KB" : (bytes / (1024 * 1024)) + " MB";
    }

    private Formatter.Fs fsByName(String n) {
        if ("EXFAT".equals(n)) return Formatter.Fs.EXFAT;
        if ("FAT16".equals(n)) return Formatter.Fs.FAT16;
        return Formatter.Fs.FAT32;
    }

    private Formatter.Fs fs() {
        Object s = fsSpin.getSelectedItem();
        return s == null ? Formatter.Fs.FAT32 : fsByName(s.toString());
    }

    private Formatter.Pt pt() {
        return ptSpin.getSelectedItemPosition() == 1 ? Formatter.Pt.GPT : Formatter.Pt.MBR;
    }

    private String sizeStr(long bytes) {
        if (bytes >= 1L << 30) return String.format("%.1f GB", bytes / (double) (1L << 30));
        return String.format("%.0f MB", bytes / (double) (1L << 20));
    }

    // --------------------------------------------------------------- format

    private void confirm() {
        if (stick == null || formatting) return;
        final String devInfo = infoTxt.getText().toString();
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog);
        b.setTitle("تأكيد التهيئة");
        b.setMessage("هيمسح كل حاجة على:\n" + devInfo + "\n\nللتأكيد اكتب: تهيئة");
        final EditText in = new EditText(this);
        in.setHint("تهيئة");
        int pad = dp(20);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(pad, 0, pad, 0);
        wrap.addView(in, new LinearLayout.LayoutParams(-1, -2));
        b.setView(wrap);
        b.setPositiveButton("تهيئة", (dlg, w) -> {
            if ("تهيئة".equals(in.getText().toString().trim())) startFormat();
            else toast("النص غير مطابق، اتلغت التهيئة");
        });
        b.setNegativeButton("إلغاء", null);
        b.show();
    }

    private void startFormat() {
        final Formatter.Options o = new Formatter.Options();
        o.fs = fs();
        o.pt = pt();
        int clPos = clSpin.getSelectedItemPosition();
        if (clPos > 0) {
            String s = (String) clSpin.getSelectedItem();
            o.clusterBytes = parseKb(s);
        }
        o.label = labelEdit.getText().toString().trim();
        if (o.label.isEmpty()) o.label = "USB";
        try {
            Formatter.plan(stick.blockSize(), stick.blockCount(), o);
        } catch (IllegalArgumentException e) {
            toast("مش ممكن: " + e.getMessage());
            return;
        }
        formatting = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        formatBtn.setEnabled(false);
        bar.setVisibility(View.VISIBLE);
        bar.setProgress(0);
        logTxt.setText("");
        log("بدأت التهيئة... " + o.fs + " / " + o.pt);
        new Thread(() -> {
            try {
                Formatter.format(stick, o, new Formatter.Progress() {
                    @Override public void stage(String s) { log("• " + s); }
                    @Override public void percent(int p) { runOnUiThread(() -> bar.setProgress(p)); }
                });
                runOnUiThread(() -> {
                    bar.setProgress(100);
                    log("✔ تمت التهيئة بنجاح (" + o.fs + ")");
                    doneDialog("تمت التهيئة بنجاح", "افصل الفلاشة ووصّلها تاني عشان تتعرف.");
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                runOnUiThread(() -> {
                    log("✖ فشل: " + msg);
                    doneDialog("فشلت التهيئة", msg);
                });
            } finally {
                runOnUiThread(() -> {
                    formatting = false;
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    formatBtn.setEnabled(stick != null);
                });
            }
        }).start();
    }

    private int parseKb(String s) {
        try {
            String[] parts = s.trim().split(" ");
            int v = Integer.parseInt(parts[0]);
            return parts.length > 1 && parts[1].startsWith("MB") ? v * 1024 * 1024 : v * 1024;
        } catch (Exception e) {
            return 0;
        }
    }

    private void log(String s) {
        runOnUiThread(() -> {
            logTxt.append(s + "\n");
            logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void doneDialog(String title, String msg) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("تمام", null)
                .show();
    }
}
