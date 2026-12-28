package com.royturbo.redmi12c.core;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Memindai aplikasi yang terpasang (compatible Android 11+ melalui <queries>)
 * dan memisahkan game serta aplikasi latar belakang untuk Game Space & Local Firewall.
 */
public final class AppScanner {

    public static final class AppEntry {
        public final String appName;
        public final String packageName;
        public final Drawable icon;
        public final boolean isGame;
        public boolean isBlocked;

        public AppEntry(String appName, String packageName, Drawable icon, boolean isGame, boolean isBlocked) {
            this.appName = appName;
            this.packageName = packageName;
            this.icon = icon;
            this.isGame = isGame;
            this.isBlocked = isBlocked;
        }
    }

    private static final Set<String> KNOWN_GAME_PACKAGES = new HashSet<>(Arrays.asList(
            "com.mobile.legends",
            "com.dts.freefireth",
            "com.dts.freefiremax",
            "com.tencent.ig",
            "com.pubg.imobile",
            "com.vng.pubgmobile",
            "com.activision.callofduty.shooter",
            "com.garena.game.codm",
            "com.miHoYo.GenshinImpact",
            "com.HoYoverse.Nap",
            "com.HoYoverse.hkrpgoversea",
            "com.roblox.client",
            "com.levelinfinite.sgameGlobal",
            "jp.konami.pesam",
            "com.ea.gp.fifamobile",
            "com.supercell.clashofclans",
            "com.supercell.brawlstars",
            "com.supercell.clashroyale",
            "ru.unisamp_mobile.game",
            "com.samp.mobile",
            "com.rockstargames.gtasa"
    ));

    private static final String[] GAME_KEYWORDS = new String[]{
            "game", "legend", "pubg", "freefire", "codm", "genshin", "honkai",
            "roblox", "clash", "efootball", "fifa", "minecraft", "arena", "samp"
    };

    private final Context context;
    private final PackageManager pm;

    public AppScanner(Context context) {
        this.context = context.getApplicationContext();
        this.pm = this.context.getPackageManager();
    }

    public List<AppEntry> scanAllLaunchableApps(Set<String> blockedSet, Set<String> extraGames) {
        List<AppEntry> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String selfPkg = context.getPackageName();

        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> resolveInfos = pm.queryIntentActivities(launcherIntent, 0);
        for (ResolveInfo info : resolveInfos) {
            if (info.activityInfo == null) {
                continue;
            }
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(selfPkg) || seen.contains(pkg)) {
                continue;
            }
            seen.add(pkg);

            ApplicationInfo appInfo = info.activityInfo.applicationInfo;
            String label = String.valueOf(info.loadLabel(pm));
            Drawable icon = info.loadIcon(pm);
            boolean game = isLikelyGame(pkg, appInfo, extraGames);
            boolean blocked = blockedSet != null && blockedSet.contains(pkg);

            results.add(new AppEntry(label, pkg, icon, game, blocked));
        }

        results.sort(Comparator.comparing(a -> a.appName.toLowerCase(Locale.ROOT)));
        return results;
    }

    public List<AppEntry> scanGames(Set<String> extraGames) {
        List<AppEntry> games = new ArrayList<>();
        for (AppEntry entry : scanAllLaunchableApps(null, extraGames)) {
            if (entry.isGame) {
                games.add(entry);
            }
        }
        return games;
    }

    public List<String> getBackgroundCandidatePackages(Set<String> excludedGames) {
        List<String> candidates = new ArrayList<>();
        for (AppEntry entry : scanAllLaunchableApps(null, excludedGames)) {
            if (!entry.isGame && (excludedGames == null || !excludedGames.contains(entry.packageName))) {
                candidates.add(entry.packageName);
            }
        }
        return candidates;
    }

    private boolean isLikelyGame(String pkg, ApplicationInfo appInfo, Set<String> extraGames) {
        if (KNOWN_GAME_PACKAGES.contains(pkg)) {
            return true;
        }
        if (extraGames != null && extraGames.contains(pkg)) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            if (appInfo.category == ApplicationInfo.CATEGORY_GAME) {
                return true;
            }
        }
        String lowerPkg = pkg.toLowerCase(Locale.ROOT);
        for (String kw : GAME_KEYWORDS) {
            if (lowerPkg.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
