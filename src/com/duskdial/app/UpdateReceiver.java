package com.duskdial.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Hears back from Android's installer. */
public class UpdateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent answer) {
        int status = answer.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = answer.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS
                && status != PackageInstaller.STATUS_FAILURE_ABORTED) { // the user said no
            String why = answer.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Updater.report("Android could not install it" + (why == null ? "." : ": " + why));
        }
    }
}
