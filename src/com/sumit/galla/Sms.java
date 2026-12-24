package com.sumit.galla;

import android.content.*;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** Reads the bank SMS itself, so a muted or folded message alert is still heard. */
public class Sms extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(i.getAction())) return;
        try {
            SmsMessage[] m = Telephony.Sms.Intents.getMessagesFromIntent(i);
            if (m == null || m.length == 0) return;
            StringBuilder b = new StringBuilder();
            for (SmsMessage s : m) if (s != null && s.getMessageBody() != null) b.append(s.getMessageBody());
            Web.load(c); Keep.start(c); Inbox.sms(c, m[0].getDisplayOriginatingAddress(), b.toString());
        } catch (RuntimeException e) { android.util.Log.e("Galla", "sms", e); }
    }
}
