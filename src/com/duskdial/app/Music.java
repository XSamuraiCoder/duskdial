package com.duskdial.app;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.List;

/** What another app is playing, and its buttons. */
final class Music {
    static final class Now {
        String title = "", artist = "";
        Bitmap art;
        boolean playing;
        long length;
        private long at, when; // where it was, and when that was
        private float speed;

        /** How far through, from 0 to 1. */
        float done() {
            if (length <= 0) return 0;
            float now = at + (playing ? (SystemClock.elapsedRealtime() - when) * speed : 0);
            return Math.max(0, Math.min(1, now / length));
        }
    }

    private final Context c;
    private final Runnable changed;
    private final ComponentName access;
    private final MediaSessionManager sessions;
    private MediaController player;
    private boolean listening;
    private Now now;
    private final MediaSessionManager.OnActiveSessionsChangedListener others = this::choose;
    private final MediaController.Callback events = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) {
            state(state);
            changed.run();
        }

        @Override public void onMetadataChanged(MediaMetadata data) {
            song(data);
            changed.run();
        }

        @Override public void onSessionDestroyed() {
            leave();
            changed.run();
        }
    };

    Music(Context c, Runnable changed) {
        this.c = c;
        this.changed = changed;
        access = component(c);
        sessions = c.getSystemService(MediaSessionManager.class);
    }

    static ComponentName component(Context c) {
        return new ComponentName(c, MusicAccess.class);
    }

    static boolean allowed(Context c) {
        NotificationManager n = c.getSystemService(NotificationManager.class);
        return n != null && n.isNotificationListenerAccessGranted(component(c));
    }

    /** What is playing or paused now, or null. */
    Now now() {
        try {
            if (!listening) {
                sessions.addOnActiveSessionsChangedListener(others, access, new Handler(Looper.getMainLooper()));
                listening = true;
            }
            // Another app may have started while this one is paused.
            if (now == null || !now.playing) choose(sessions.getActiveSessions(access));
        } catch (SecurityException e) {
            stop(); // access was taken away
        }
        return now;
    }

    void stop() {
        if (listening) sessions.removeOnActiveSessionsChangedListener(others);
        listening = false;
        leave();
    }

    private void leave() {
        if (player != null) player.unregisterCallback(events);
        player = null;
        now = null;
    }

    private static boolean plays(MediaController m) {
        PlaybackState s = m.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    private void choose(List<MediaController> all) {
        MediaController best = null;
        if (all != null) {
            for (MediaController m : all) {
                if (best == null || plays(m) && !plays(best)) best = m;
            }
        }
        if (best == null) {
            leave();
            return;
        }
        if (player != null && player.getSessionToken().equals(best.getSessionToken())) return;
        leave();
        player = best;
        now = new Now();
        player.registerCallback(events, new Handler(Looper.getMainLooper()));
        state(player.getPlaybackState());
        song(player.getMetadata());
        changed.run();
    }

    private void state(PlaybackState s) {
        if (now == null) return;
        now.playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        if (s == null) return;
        now.at = Math.max(0, s.getPosition());
        now.when = s.getLastPositionUpdateTime();
        now.speed = s.getPlaybackSpeed();
    }

    private void song(MediaMetadata data) {
        if (now == null || data == null) return;
        CharSequence title = data.getDescription().getTitle(), artist = data.getText(MediaMetadata.METADATA_KEY_ARTIST);
        now.title = title == null ? "" : title.toString();
        now.artist = artist == null ? "" : artist.toString();
        now.length = data.getLong(MediaMetadata.METADATA_KEY_DURATION);
        Bitmap art = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = data.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art == null) art = data.getDescription().getIconBitmap();
        if (art != null) { // drawn small, so kept small
            float size = 360f / Math.max(art.getWidth(), art.getHeight());
            if (size < 1) {
                art = Bitmap.createScaledBitmap(art, Math.max(1, (int) (art.getWidth() * size)),
                        Math.max(1, (int) (art.getHeight() * size)), true);
            }
        }
        now.art = art;
    }

    /** -1 is the previous one, 0 plays or pauses, 1 is the next. */
    void press(int which) {
        if (player == null) return;
        MediaController.TransportControls keys = player.getTransportControls();
        if (which < 0) keys.skipToPrevious();
        else if (which > 0) keys.skipToNext();
        else if (now.playing) keys.pause();
        else keys.play();
    }
}
