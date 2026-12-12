package com.rafiq.app;

/** عنصر على الشاشة بشكل بسيط (بيتبني من شجرة الوصول وبيتختبر على JVM). */
public class UiNode {
    public int index;
    public String text = "";
    public String desc = "";
    public String viewId = "";
    public String cls = "";
    public boolean clickable;
    public boolean editable;
    public boolean scrollable;
    public int top;
    public int bottom;

    public UiNode(int index) {
        this.index = index;
    }

    /** كل اللي العنصر بيقوله عن نفسه في نص واحد. */
    public String hay() {
        return (desc == null ? "" : desc) + " " + (text == null ? "" : text) + " "
                + (viewId == null ? "" : viewId) + " " + (cls == null ? "" : cls);
    }
}
