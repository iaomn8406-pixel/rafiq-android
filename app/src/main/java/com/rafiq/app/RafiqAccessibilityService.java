package com.rafiq.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.ColorSpace;
import android.graphics.Path;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * خدمة الوصول: قراءة الشاشة، الضغط، الكتابة، السكرول، وتصوير الشاشة.
 * كل حاجة بتحصل بس وقت ما المستخدم بيطلب من رفيق.
 */
public class RafiqAccessibilityService extends AccessibilityService {

    public static volatile RafiqAccessibilityService INSTANCE;

    public static class NodeRef {
        public int index;
        public AccessibilityNodeInfo node;
        public String text;
        public String desc;
        public String viewId;
        public Rect bounds;
        public boolean clickable;
        public boolean editable;
        public boolean password;
        public String cls;
    }

    private final List<NodeRef> snapshot = new ArrayList<>();
    private volatile String lastPackage = "";

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        INSTANCE = this;
        MovementLog.add(this, "خدمة الوصول اتفعّلت");
    }

    @Override
    public void onDestroy() {
        INSTANCE = null;
        MovementLog.add(this, "خدمة الوصول اتقفلت");
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event != null && event.getPackageName() != null) {
            lastPackage = event.getPackageName().toString();
        }
    }

    public static boolean isEnabled(RafiqAccessibilityService s) {
        return s != null;
    }

    public String currentPackage() {
        return lastPackage;
    }

    private static String safe(CharSequence cs, int max) {
        if (cs == null) return "";
        String s = cs.toString().replace('\n', ' ').trim();
        if (s.length() > max) s = s.substring(0, max) + "…";
        return s;
    }

    private long snapshotAt = 0;

    /** قراءة الشاشة مع كاش قصير (250 مللي) — بيمنع قراءة الشجرة مرتين ورا بعض. */
    public String describeScreenCached() {
        if (!snapshot.isEmpty() && System.currentTimeMillis() - snapshotAt < 250) {
            return "الشاشة الحالية: " + lastPackage + " (من الكاش)";
        }
        return describeScreen();
    }

    /** يقرا الشاشة الحالية ويرجع نص منظم بأرقام العناصر. */
    public String describeScreen() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "مش قادر أقرا الشاشة دلوقتي (مفيش شاشة نشطة). اتأكد إن خدمة الوصول شغالة.";
        snapshot.clear();
        StringBuilder sb = new StringBuilder();
        String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
        sb.append("الشاشة الحالية: ").append(pkg).append("\n");
        sb.append("العناصر (رقم | نوع | نص):\n");
        collect(root, 0, sb, 0);
        snapshotAt = System.currentTimeMillis();
        if (snapshot.isEmpty()) sb.append("(مفيش عناصر مقروءة على الشاشة)\n");
        sb.append("\nللعرض الكامل: استخدم أرقام العناصر في أداة click.");
        return sb.toString();
    }

    private int collect(AccessibilityNodeInfo node, int depth, StringBuilder sb, int count) {
        if (node == null || depth > 30 || count > 220) return count;
        String text = safe(node.getText(), 120);
        String desc = safe(node.getContentDescription(), 90);
        String cls = node.getClassName() == null ? "" : node.getClassName().toString();
        boolean editable = node.isEditable();
        boolean clickable = node.isClickable();
        if (!text.isEmpty() || !desc.isEmpty() || editable || clickable) {
            NodeRef r = new NodeRef();
            r.index = snapshot.size();
            r.node = node;
            r.text = text;
            r.desc = desc;
            r.cls = cls;
            r.viewId = node.getViewIdResourceName() == null ? "" : node.getViewIdResourceName();
            r.bounds = new Rect();
            node.getBoundsInScreen(r.bounds);
            r.clickable = clickable;
            r.editable = editable;
            r.password = node.isPassword();
            snapshot.add(r);
            count++;
            sb.append(r.index).append(" | ");
            String kind;
            if (editable) kind = "خانة كتابة";
            else if (clickable) kind = "زر";
            else if (cls.endsWith("TextView")) kind = "نص";
            else kind = cls.contains(".") ? cls.substring(cls.lastIndexOf('.') + 1) : cls;
            sb.append(kind).append(" | ");
            if (!text.isEmpty()) sb.append(text);
            if (!desc.isEmpty()) sb.append(text.isEmpty() ? "" : " / ").append(desc);
            if (!r.viewId.isEmpty()) sb.append("  [").append(r.viewId).append("]");
            if (r.password) sb.append("  (خانة سرية)");
            sb.append('\n');
        }
        int n = node.getChildCount();
        int c = count;
        for (int i = 0; i < n; i++) {
            AccessibilityNodeInfo ch = node.getChild(i);
            if (ch != null) c = collect(ch, depth + 1, sb, c);
        }
        return c;
    }

    private static String norm(String s) {
        if (s == null) return "";
        String v = s.replaceAll("[\\u064B-\\u0652\\u0670]", "");
        v = v.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه');
        return v.toLowerCase(Locale.ROOT).trim();
    }

    public String clickIndex(int index) {
        if (snapshot.isEmpty()) describeScreen();
        if (index < 0 || index >= snapshot.size()) return "مفيش عنصر بالرقم " + index + ". اقرا الشاشة الأول.";
        NodeRef r = snapshot.get(index);
        AccessibilityNodeInfo n = r.node;
        if (n != null) {
            AccessibilityNodeInfo cur = n;
            for (int i = 0; i < 6 && cur != null; i++) {
                if (cur.isClickable()) {
                    if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return "دوست على: " + (r.text.isEmpty() ? r.desc : r.text);
                    }
                    break;
                }
                cur = cur.getParent();
            }
        }
        if (r.bounds != null) {
            return tap(r.bounds.centerX(), r.bounds.centerY())
                    ? "دوست في مكان العنصر: " + (r.text.isEmpty() ? r.desc : r.text)
                    : "مش قادر أدوس على العنصر ده.";
        }
        return "مش قادر أدوس على العنصر ده.";
    }

    /** نص العنصر برقمه (أو وصفه) — للتحقق من إنه زرار إرسال قبل ما ندوس. */
    public String textOf(int index) {
        if (index < 0 || index >= snapshot.size()) return "";
        NodeRef r = snapshot.get(index);
        if (r == null) return "";
        String t = r.text == null ? "" : r.text;
        if (t.isEmpty() && r.desc != null) t = r.desc;
        return t;
    }

    /** الشاشة فيها النص ده (في أي عنصر)؟ */
    public boolean screenContains(String text) {
        String q = norm(text);
        if (q.isEmpty()) return false;
        for (NodeRef r : snapshot) {
            if (norm(r.text).contains(q) || norm(r.desc).contains(q)) return true;
        }
        return false;
    }

    /** رقم خانة البحث على الشاشة (أو -1). */
    public int findSearchFieldIndex() {
        if (snapshot.isEmpty()) describeScreen();
        int best = -1;
        int bestScore = -1;
        for (NodeRef r : snapshot) {
            if (!r.editable) continue;
            int score = 1;
            String id = r.viewId == null ? "" : r.viewId.toLowerCase(Locale.ROOT);
            String hint = norm(r.text);
            if (id.contains("search") || id.contains("query")) score += 5;
            if (hint.contains("بحث") || hint.contains("ابحث") || hint.contains("search")) score += 5;
            if (r.bounds != null && r.bounds.top < 500) score += 1;
            if (score > bestScore) {
                bestScore = score;
                best = r.index;
            }
        }
        return best;
    }

    /** الشاشة الحالية كعناصر بسيطة (للمنطق النقي: التخطيط والتحقق). */
    public UiScreen toScreen() {
        if (snapshot.isEmpty()) describeScreen();
        UiScreen sc = new UiScreen();
        sc.pkg = currentPackage();
        for (NodeRef r : snapshot) {
            UiNode n = new UiNode(r.index);
            n.text = r.text == null ? "" : r.text;
            n.desc = r.desc == null ? "" : r.desc;
            n.viewId = r.viewId == null ? "" : r.viewId;
            n.cls = r.cls == null ? "" : r.cls;
            n.clickable = r.clickable;
            n.editable = r.editable;
            n.top = r.bounds == null ? 0 : r.bounds.top;
            n.bottom = r.bounds == null ? 0 : r.bounds.bottom;
            n.scrollable = r.cls != null && r.cls.contains("Scroll");
            sc.add(n);
        }
        return sc;
    }

    public int boundsTopOf(int index) {
        if (index < 0 || index >= snapshot.size()) return 0;
        NodeRef r = snapshot.get(index);
        return r.bounds == null ? 0 : r.bounds.top;
    }

    /** العناصر القابلة للضغط اللي ليها نص، وتحت حد معين (نتايج البحث). */
    public List<String[]> clickableTexts(int minY) {
        List<String[]> out = new ArrayList<>();
        for (NodeRef r : snapshot) {
            if (!r.clickable || r.editable) continue;
            String t = r.text == null ? "" : r.text.trim();
            if (t.isEmpty() && r.desc != null) t = r.desc.trim();
            if (t.isEmpty() || t.length() > 90) continue;
            if (r.bounds != null && r.bounds.top < minY) continue;
            out.add(new String[]{String.valueOf(r.index), t});
        }
        return out;
    }

    /** يكتب في عنصر معين بعد ما يديله فوكس. */
    public String setTextOn(int index, String text) {
        if (index < 0 || index >= snapshot.size()) return "مفيش عنصر بالرقم " + index + ".";
        NodeRef r = snapshot.get(index);
        if (r == null || r.node == null) return "العنصر مش متاح.";
        r.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        if (r.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return "اتكتب: " + text;
        return typeText(text);
    }

    public String clickText(String query) {
        if (snapshot.isEmpty()) describeScreen();
        String q = norm(query);
        if (q.isEmpty()) return "اكتب نص العنصر اللي عايز أدوس عليه.";
        int best = -1;
        for (NodeRef r : snapshot) {
            String t = norm(r.text);
            String d = norm(r.desc);
            if (t.equals(q) || d.equals(q)) {
                best = r.index;
                break;
            }
        }
        if (best < 0) {
            for (NodeRef r : snapshot) {
                if (norm(r.text).contains(q) || norm(r.desc).contains(q)) {
                    best = r.index;
                    break;
                }
            }
        }
        if (best < 0) return "مفيش عنصر فيه \"" + query + "\" على الشاشة.";
        return clickIndex(best);
    }

    public String typeText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "مفيش شاشة نشطة أكتب فيها.";
        AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused == null || !focused.isEditable()) {
            focused = findEditable(root, 0);
        }
        if (focused == null) return "مفيش خانة كتابة على الشاشة.";
        focused.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return "كتبت: " + (text.length() > 60 ? text.substring(0, 60) + "…" : text);
        }
        return "مش قادر أكتب في الخانة دي.";
    }

    private AccessibilityNodeInfo findEditable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 25) return null;
        if (n.isEditable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            AccessibilityNodeInfo r = findEditable(c, depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    /** يدوس "إدخال" أو زرار البحث/الإرسال بعد الكتابة. */
    /** رقم خانة الكتابة (اللي عليها المؤشر أو أول خانة قابلة للكتابة). */
    public int findEditableIndex() {
        for (NodeRef r : snapshot) {
            if (r.editable) return r.index;
        }
        return -1;
    }

    /** نص خانة الكتابة اللي عليها المؤشر. */
    public String focusedEditableText() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return "";
            AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (f == null || !f.isEditable()) return "";
            CharSequence t = f.getText();
            return t == null ? "" : t.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** رقم زرار الإرسال على الشاشة (بالوصف أو الـid أو النص) — أو -1. */
    public int findSendButtonIndex() {
        for (NodeRef r : snapshot) {
            if (!r.clickable) continue;
            if (Tools.looksLikeSendButton(r.text, r.desc, r.viewId)) return r.index;
        }
        return -1;
    }

    /** النص ظاهر في الشات (عنصر مش قابل للكتابة)؟ */
    public boolean textInChat(String text) {
        String q = norm(text);
        if (q.length() < 2) return false;
        for (NodeRef r : snapshot) {
            if (r.editable) continue;
            if (norm(r.text).contains(q)) return true;
        }
        return false;
    }

    public String submit() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "مفيش شاشة نشطة.";
        if (Build.VERSION.SDK_INT >= 30) {
            AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (f != null) {
                try {
                    if (Build.VERSION.SDK_INT >= 30) {
                        if (f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()))
                            return "دوست إدخال.";
                    }
                } catch (Exception ignored) {
                }
            }
        }
        if (snapshot.isEmpty()) describeScreen();
        String[] words = {"بحث", "ابحث", "إرسال", "ارسال", "send", "search", "go"};
        for (String w : words) {
            for (NodeRef r : snapshot) {
                String t = norm(r.text);
                String d = norm(r.desc);
                if (t.equals(norm(w)) || d.equals(norm(w))) {
                    return clickIndex(r.index);
                }
            }
        }
        return "مفيش زرار إدخال واضح — المستخدم يدوس بنفسه.";
    }

    public boolean focusedIsPassword() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return false;
            AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            return f != null && f.isPassword();
        } catch (Exception e) {
            return false;
        }
    }

    public String globalAction(int action) {
        boolean ok = performGlobalAction(action);
        String name;
        switch (action) {
            case GLOBAL_ACTION_BACK:
                name = "رجوع";
                break;
            case GLOBAL_ACTION_HOME:
                name = "الرئيسية";
                break;
            case GLOBAL_ACTION_RECENTS:
                name = "التطبيقات المفتوحة";
                break;
            case GLOBAL_ACTION_NOTIFICATIONS:
                name = "الإشعارات";
                break;
            default:
                name = "أمر نظام";
        }
        return ok ? ("نفذت: " + name) : ("مش قادر أنفذ: " + name);
    }

    public String scroll(boolean down) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            AccessibilityNodeInfo sc = findScrollable(root, 0);
            if (sc != null) {
                boolean ok = sc.performAction(down
                        ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                if (ok) return down ? "نزلت لتحت" : "طلعت لفوق";
            }
        }
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cx = dm.widthPixels / 2;
        int startY = down ? (int) (dm.heightPixels * 0.7) : (int) (dm.heightPixels * 0.3);
        int endY = down ? (int) (dm.heightPixels * 0.3) : (int) (dm.heightPixels * 0.7);
        return swipe(cx, startY, cx, endY) ? (down ? "نزلت لتحت" : "طلعت لفوق") : "مش قادر أعمل سكرول.";
    }

    private AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 25) return null;
        if (n.isScrollable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findScrollable(n.getChild(i), depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    public boolean tapIndex(int index) {
        if (index < 0 || index >= snapshot.size()) return false;
        NodeRef r = snapshot.get(index);
        if (r == null || r.bounds == null) return false;
        return tap(r.bounds.centerX(), r.bounds.centerY());
    }

    public boolean tap(int x, int y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.StrokeDescription st = new GestureDescription.StrokeDescription(p, 0, 60);
        GestureDescription g = new GestureDescription.Builder().addStroke(st).build();
        return dispatchGesture(g, null, null);
    }

    public boolean swipe(int x1, int y1, int x2, int y2) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription.StrokeDescription st = new GestureDescription.StrokeDescription(p, 0, 300);
        GestureDescription g = new GestureDescription.Builder().addStroke(st).build();
        return dispatchGesture(g, null, null);
    }

    /** تصوير الشاشة (محتاج أندرويد 11 أو أحدث). */
    public File screenshot(File dir) throws Exception {
        if (Build.VERSION.SDK_INT < 30) {
            throw new UnsupportedOperationException("تصوير الشاشة محتاج أندرويد 11 (API 30) أو أحدث.");
        }
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Bitmap> bmp = new AtomicReference<>();
        final AtomicReference<Integer> err = new AtomicReference<>();
        ExecutorService ex = Executors.newSingleThreadExecutor();
        takeScreenshot(Display.DEFAULT_DISPLAY, ex, new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult result) {
                try {
                    HardwareBuffer hb = result.getHardwareBuffer();
                    ColorSpace cs = result.getColorSpace();
                    Bitmap hw = Bitmap.wrapHardwareBuffer(hb, cs == null ? ColorSpace.get(ColorSpace.Named.SRGB) : cs);
                    if (hw != null) {
                        Bitmap soft = hw.copy(Bitmap.Config.ARGB_8888, false);
                        bmp.set(soft);
                    }
                    if (hb != null) hb.close();
                } catch (Throwable t) {
                    err.set(-1);
                } finally {
                    latch.countDown();
                }
            }

            @Override
            public void onFailure(int errorCode) {
                err.set(errorCode);
                latch.countDown();
            }
        });
        boolean done = latch.await(6, TimeUnit.SECONDS);
        ex.shutdown();
        if (!done) throw new Exception("التصوير خد وقت زيادة ومكملش.");
        Bitmap b = bmp.get();
        if (b == null) throw new Exception("التصوير فشل (كود " + err.get() + ").");
        if (!dir.exists()) dir.mkdirs();
        File out = new File(dir, "shot-" + System.currentTimeMillis() + ".png");
        FileOutputStream fos = new FileOutputStream(out);
        b.compress(Bitmap.CompressFormat.PNG, 90, fos);
        fos.flush();
        fos.close();
        b.recycle();
        return out;
    }
}
