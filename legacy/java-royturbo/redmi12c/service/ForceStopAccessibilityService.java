package com.royturbo.redmi12c.service;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Queue;

/**
 * Strictly opt-in Accessibility helper for non-root/no-Shizuku Force-Stop automation.
 * Remains completely idle unless the user explicitly triggers startQueue().
 * Supports both English ("Force stop" / "OK") and Bahasa Indonesia ("Paksa berhenti" / "Oke").
 */
public class ForceStopAccessibilityService extends AccessibilityService {

    private static volatile ForceStopAccessibilityService instance;
    private static final Queue<String> QUEUE = new ArrayDeque<>();
    private static volatile boolean queueActive = false;
    private static volatile boolean waitingConfirm = false;
    private static volatile int stoppedCount = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeoutRunnable = this::advanceNextApp;

    public static boolean isServiceConnected() {
        return instance != null;
    }

    public static boolean startQueue(Context ctx, Collection<String> packages) {
        if (instance == null) return false;
        QUEUE.clear();
        for (String pkg : packages) {
            if (pkg != null && !pkg.equals(ctx.getPackageName())) {
                QUEUE.add(pkg);
            }
        }
        if (QUEUE.isEmpty()) return false;
        stoppedCount = 0;
        queueActive = true;
        waitingConfirm = false;
        instance.advanceNextApp();
        return true;
    }

    public static void cancelQueue() {
        QUEUE.clear();
        queueActive = false;
        waitingConfirm = false;
        if (instance != null) {
            instance.handler.removeCallbacks(instance.timeoutRunnable);
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!queueActive) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        if (!waitingConfirm) {
            AccessibilityNodeInfo forceStopBtn = findClickableByLabels(root,
                    "force stop", "paksa berhenti");
            if (forceStopBtn != null && forceStopBtn.isEnabled()) {
                waitingConfirm = true;
                forceStopBtn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                return;
            }
            // If button exists but is disabled (already stopped), advance immediately
            if (forceStopBtn != null && !forceStopBtn.isEnabled()) {
                handler.removeCallbacks(timeoutRunnable);
                handler.postDelayed(this::advanceNextApp, 220);
            }
        } else {
            AccessibilityNodeInfo confirmBtn = findClickableByLabels(root,
                    "ok", "oke", "paksa berhenti", "force stop");
            if (confirmBtn != null && confirmBtn.isEnabled()) {
                confirmBtn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                stoppedCount++;
                waitingConfirm = false;
                handler.removeCallbacks(timeoutRunnable);
                handler.postDelayed(this::advanceNextApp, 450);
            }
        }
    }

    private void advanceNextApp() {
        handler.removeCallbacks(timeoutRunnable);
        waitingConfirm = false;

        String nextPkg = QUEUE.poll();
        if (nextPkg == null) {
            queueActive = false;
            int done = stoppedCount;
            performGlobalAction(GLOBAL_ACTION_BACK);
            Toast.makeText(this, "Force-Stop Queue done (" + done + " stopped)", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + nextPkg));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            // Safety timeout per app so queue never stalls on MIUI skin differences
            handler.postDelayed(timeoutRunnable, 3500);
        } catch (Exception e) {
            handler.postDelayed(this::advanceNextApp, 200);
        }
    }

    private AccessibilityNodeInfo findClickableByLabels(AccessibilityNodeInfo root, String... targets) {
        if (root == null) return null;
        CharSequence textCs = root.getText();
        CharSequence descCs = root.getContentDescription();
        String text = textCs != null ? textCs.toString().trim().toLowerCase(Locale.US) : "";
        String desc = descCs != null ? descCs.toString().trim().toLowerCase(Locale.US) : "";

        for (String target : targets) {
            if (!TextUtils.isEmpty(text) && (text.equals(target) || text.contains(target))) {
                return resolveClickableParent(root);
            }
            if (!TextUtils.isEmpty(desc) && (desc.equals(target) || desc.contains(target))) {
                return resolveClickableParent(root);
            }
        }

        int childCount = root.getChildCount();
        for (int i = 0; i < childCount; i++) {
            AccessibilityNodeInfo child = root.getChild(i);
            AccessibilityNodeInfo found = findClickableByLabels(child, targets);
            if (found != null) return found;
        }
        return null;
    }

    private AccessibilityNodeInfo resolveClickableParent(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo cur = node;
        int depth = 0;
        while (cur != null && depth < 4) {
            if (cur.isClickable()) return cur;
            cur = cur.getParent();
            depth++;
        }
        return node;
    }

    @Override
    public void onInterrupt() {
        cancelQueue();
    }

    @Override
    public void onDestroy() {
        cancelQueue();
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }
}
