package com.royturbo.redmi12c.services;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.List;

/**
 * Accessibility Service opsional (No-Root) untuk membantu proses Deep Force-Stop
 * pada halaman Info Aplikasi MIUI/HyperOS/Android (mendukung label Indonesia & Inggris).
 */
public class TurboAccessibilityService extends AccessibilityService {
    private static volatile boolean connected = false;
    private static final Deque<String> forceStopQueue = new ArrayDeque<>();
    private static volatile boolean waitingConfirm = false;

    private static final List<String> FORCE_STOP_LABELS = Arrays.asList(
            "Force stop", "Paksa berhenti", "Paksa Berhenti", "Berhenti paksa"
    );
    private static final List<String> CONFIRM_LABELS = Arrays.asList(
            "OK", "Oke", "Ya", "Yes", "Force stop", "Paksa berhenti"
    );

    public static boolean isConnected() {
        return connected;
    }

    public static void enqueueForceStop(Collection<String> packages) {
        synchronized (forceStopQueue) {
            forceStopQueue.clear();
            forceStopQueue.addAll(packages);
            waitingConfirm = false;
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || forceStopQueue.isEmpty()) {
            return;
        }
        CharSequence pkg = event.getPackageName();
        if (pkg == null) {
            return;
        }
        String pkgStr = pkg.toString();
        if (!pkgStr.contains("settings") && !pkgStr.contains("securitycenter")) {
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            return;
        }

        if (waitingConfirm) {
            if (clickFirstMatchingNode(root, CONFIRM_LABELS)) {
                waitingConfirm = false;
                advanceQueue();
            }
        } else {
            if (clickFirstMatchingNode(root, FORCE_STOP_LABELS)) {
                waitingConfirm = true;
            }
        }
    }

    private boolean clickFirstMatchingNode(AccessibilityNodeInfo root, List<String> labels) {
        for (String label : labels) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(label);
            if (nodes == null) {
                continue;
            }
            for (AccessibilityNodeInfo node : nodes) {
                if (node == null) {
                    continue;
                }
                if (node.isEnabled() && node.isClickable()) {
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    return true;
                }
                AccessibilityNodeInfo parent = node.getParent();
                if (parent != null && parent.isEnabled() && parent.isClickable()) {
                    parent.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    return true;
                }
            }
        }
        return false;
    }

    private void advanceQueue() {
        String nextPkg;
        synchronized (forceStopQueue) {
            forceStopQueue.pollFirst();
            nextPkg = forceStopQueue.peekFirst();
        }
        if (nextPkg != null) {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + nextPkg));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(intent);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onInterrupt() {
        synchronized (forceStopQueue) {
            forceStopQueue.clear();
            waitingConfirm = false;
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        connected = false;
        return super.onUnbind(intent);
    }
}
