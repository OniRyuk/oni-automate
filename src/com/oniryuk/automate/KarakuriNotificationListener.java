package com.oniryuk.automate;
import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.*;
/**
 * Watches notifications so flows can "wait for a reply" and so a
 * notification can be a trigger ("when responded to, do this").
 * the user grants Notification access himself in Settings.
 * Karakuri's own notifications are ignored (loop protection) unless a
 * flow explicitly filters for Karakuri's package.
 */
public class KarakuriNotificationListener extends NotificationListenerService {
    public static boolean isEnabled(Context c){
        try{
            String s=Settings.Secure.getString(c.getContentResolver(),
                "enabled_notification_listeners");
            return s!=null&&s.contains(c.getPackageName());
        }catch(Exception e){ return false; }
    }
    public void onNotificationPosted(StatusBarNotification sbn){
        try{
            if(sbn==null||sbn.getNotification()==null) return;
            String pkg=sbn.getPackageName()==null?"":sbn.getPackageName();
            Bundle ex=sbn.getNotification().extras;
            String title=ex==null?"":String.valueOf(ex.getCharSequence(Notification.EXTRA_TITLE,""));
            CharSequence txt=ex==null?null:ex.getCharSequence(Notification.EXTRA_TEXT);
            if(txt==null&&ex!=null) txt=ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
            String text=txt==null?"":txt.toString();
            if(title.equals("null")) title="";
            NotifStore.add(pkg,title,text);
            boolean own=pkg.equals(getPackageName());
            for(Flow f:Store.flows(this)){
                if(!f.enabled||f.trigger!=Flow.T_NOTIFICATION) continue;
                if(own&&!f.triggerVal.contains(getPackageName())) continue;
                if(Match.notifMatches(f.triggerVal,pkg,title,text)){
                    Map<String,String> vars=new HashMap<>();
                    vars.put("NOTIF_APP",pkg); vars.put("NOTIF_TITLE",title); vars.put("NOTIF_TEXT",text);
                    Actions.fire(this,f,"notification from "+pkg,vars);
                }
            }
        }catch(Exception e){}
    }
}
