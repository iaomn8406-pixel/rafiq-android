package com.rafiq.app;

import java.util.ArrayList;
import java.util.List;

/** الشاشة الحالية كقايمة عناصر. */
public class UiScreen {
    public String pkg = "";
    public final List<UiNode> nodes = new ArrayList<>();

    public UiScreen add(UiNode n) {
        nodes.add(n);
        return this;
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    /** أعلى عنصر قابل للكتابة (عشان نعرف نتايج البحث تحته). */
    public int firstEditableTop() {
        for (UiNode n : nodes) {
            if (n.editable) return n.top;
        }
        return 0;
    }
}
