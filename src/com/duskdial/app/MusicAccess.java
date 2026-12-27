package com.duskdial.app;

import android.service.notification.NotificationListenerService;

/**
 * Android shows what is playing only to apps with notification access, which needs a service like
 * this one. It is empty: no notification is read, and the manifest asks not to be sent any.
 */
public class MusicAccess extends NotificationListenerService { }
