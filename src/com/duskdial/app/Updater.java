package com.duskdial.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.provider.Settings;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;

/**
 * Updates from this project's GitHub releases: find a newer one, download it, make sure it is the
 * published file and signed with our key, then let Android's installer ask the user to confirm.
 * Store builds have neither permission this needs, which switches it all off.
 */
final class Updater {
    private static final String LATEST =
            "https://api.github.com/repos/XSamuraiCoder/duskdial/releases/latest";
    private static Activity screen;   // where to show results, while it is visible
    private static Release waiting;   // chosen, but we first needed permission to install
    private static boolean busy;
    private static boolean wanted;     // the user asked, so say what was found either way
    private static Sheet offered;
    private static File ready;          // downloaded and checked while no screen was showing

    /** Call from onResume: finishes anything left over from before. */
    static void resume(Activity activity) {
        screen = activity;
        if (ready != null) {
            File file = ready;
            ready = null;
            new Thread(() -> {
                try {
                    install(activity, file);
                } catch (IOException | RuntimeException e) {
                    activity.runOnUiThread(() -> report("Android could not start the install."));
                }
            }).start();
        } else if (waiting != null) {
            Release release = waiting;
            waiting = null;
            if (activity.getPackageManager().canRequestPackageInstalls()) download(activity, release);
        }
    }

    static void pause(Activity activity) {
        if (screen == activity) screen = null;
    }

    static void check(final Activity activity, final boolean asked) {
        screen = activity;
        // Asking during the automatic check: that check answers.
        wanted |= asked;
        if (busy) return;
        busy = true;
        new Thread(() -> {
            Release found = null;
            boolean reached = false;
            try {
                HttpURLConnection http = open(LATEST);
                if (http.getResponseCode() == 404) {
                    reached = true; // nothing published
                } else {
                    try (InputStream in = http.getInputStream()) {
                        ByteArrayOutputStream all = new ByteArrayOutputStream();
                        byte[] buffer = new byte[4096];
                        for (int n; (n = in.read(buffer)) > 0; ) all.write(buffer, 0, n);
                        found = Release.parse(all.toString("UTF-8"));
                        reached = true;
                    }
                }
            } catch (Exception e) {
                reached = false; // offline or rate limited: try again next time
            }
            final Release release = found;
            final boolean ok = reached;
            activity.runOnUiThread(() -> {
                busy = false;
                boolean answer = wanted;
                wanted = false;
                if (screen != activity || activity.isFinishing()) return;
                if (release != null && Release.newer(release.version, installed(activity))) {
                    offer(activity, release);
                } else if (answer) {
                    Sheet.tell(activity, "Updates", ok ? "You have the latest version."
                            : "Could not reach GitHub. Check your connection and try again.");
                }
            });
        }).start();
    }

    private static HttpURLConnection open(String address) throws IOException {
        HttpURLConnection http = (HttpURLConnection) new URL(address).openConnection();
        http.setRequestProperty("User-Agent", "OpenStandby");
        http.setConnectTimeout(10_000);
        http.setReadTimeout(20_000);
        return http;
    }

    private static String installed(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // our own package
        }
    }

    private static void offer(Activity activity, Release release) {
        if (offered != null && offered.showingOn(activity)) return;
        String notes = release.notes.replace("**", "");
        if (notes.length() > 600) notes = notes.substring(0, 600) + "\u2026";
        TextView about = Ui.text(activity, "You have " + installed(activity) + "."
                + (notes.isEmpty() ? "" : "\n\n" + notes), 15, Ui.DIM);
        offered = new Sheet(activity, "Version " + release.version + " is ready");
        offered.add(about) // scrolls, so the buttons stay reachable in landscape
                .button("Later", false, null)
                .button("Update", true, () -> {
                    if (activity.getPackageManager().canRequestPackageInstalls()) {
                        download(activity, release);
                    } else {
                        Sheet.ask(activity, "One permission first",
                                "To update itself, OpenStandby needs \u201CInstall unknown apps\u201D. "
                                        + "Turn it on, then come back.", "Open settings", () -> {
                                    waiting = release;
                                    activity.startActivity(new Intent(
                                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:" + activity.getPackageName())));
                                });
                    }
                }).show();
    }

    private static void download(final Activity activity, final Release release) {
        if (busy) return;
        busy = true;
        final boolean[] cancelled = {false};
        final TextView progress = Ui.text(activity, "Starting\u2026", 15, Ui.DIM);
        final Sheet sheet = new Sheet(activity, "Downloading " + release.version).add(progress)
                .button("Cancel", false, () -> cancelled[0] = true);
        sheet.show();
        new Thread(() -> {
            File file = new File(activity.getCacheDir(), "update.apk");
            String problem = null;
            try {
                try (InputStream in = open(release.url).getInputStream();
                     OutputStream out = new FileOutputStream(file)) {
                    byte[] buffer = new byte[16384];
                    long done = 0;
                    int shown = -1;
                    for (int n; !cancelled[0] && (n = in.read(buffer)) > 0; ) {
                        out.write(buffer, 0, n);
                        done += n;
                        if (done > release.size) throw new IOException("longer than published");
                        final int percent = (int) (done * 100 / Math.max(1, release.size));
                        if (percent != shown) {
                            shown = percent;
                            activity.runOnUiThread(() -> progress.setText(percent + "%"));
                        }
                    }
                }
                if (!cancelled[0]) {
                    if (!release.matches(file)) {
                        problem = "The download was incomplete or damaged. Try again.";
                    } else if (!trusted(activity, file)) {
                        problem = "This file is not a newer OpenStandby signed with the same key, "
                                + "so it was not installed.";
                    } else if (screen != null) { // maybe a new screen, after rotating
                        install(activity.getApplicationContext(), file);
                    } else {
                        ready = file; // Android only shows its prompt over a visible app
                    }
                }
            } catch (Exception e) {
                problem = "Could not download the update. Check your connection and try again.";
            }
            final String message = problem;
            activity.runOnUiThread(() -> {
                busy = false;
                if (!activity.isDestroyed()) sheet.close();
                if (message != null) report(message);
            });
        }).start();
    }

    /** Same app, newer, and signed by whoever signed the copy that is running. */
    @SuppressWarnings("deprecation")
    private static boolean trusted(Context c, File file) throws PackageManager.NameNotFoundException {
        PackageManager packages = c.getPackageManager();
        PackageInfo mine = packages.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
        PackageInfo theirs = packages.getPackageArchiveInfo(file.getPath(), PackageManager.GET_SIGNATURES);
        if (theirs == null || !theirs.packageName.equals(mine.packageName)) return false;
        if (theirs.versionCode <= mine.versionCode) return false;
        Signature[] a = mine.signatures, b = theirs.signatures;
        return a != null && b != null && Arrays.equals(a, b);
    }

    private static void install(Context c, File file) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(file);
                 OutputStream out = session.openWrite("duskdial.apk", 0, file.length())) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
                session.fsync(out);
            }
            // The installer adds its answer to this intent, so it must be mutable (flag from API 31).
            int mutable = android.os.Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0;
            PendingIntent answer = PendingIntent.getBroadcast(c, id,
                    new Intent(c, UpdateReceiver.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | mutable);
            session.commit(answer.getIntentSender());
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(id);
            throw e;
        }
    }

    static void report(String message) {
        if (screen != null && !screen.isFinishing()) Sheet.tell(screen, "Update", message);
    }
}
