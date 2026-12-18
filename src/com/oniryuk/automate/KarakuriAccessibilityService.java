package com.oniryuk.automate;
import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import java.util.*;
/**
 * Karakuri's eyes/hands inside other apps (AutoInput class of feature).
 * Only does what An flows tell it to: find/tap/type/scroll.
 * It never sends anything anywhere; screen text stays on the phone and
 * only lands in a flow variable / the activity log when a step asks.
 * the user enables it himself in Settings > Accessibility > Karakuri.
 */
public class KarakuriAccessibilityService extends AccessibilityService {
    public static volatile KarakuriAccessibilityService instance;
    public static volatile String foregroundPackage="";
    public static volatile long lastEventAt=0;
    private String lastFiredPkg="";
    private long lastFiredAt=0;

    /** Actually bound/running, vs merely switched on in Settings.
     *  3.8: after app updates Android can leave the service enabled
     *  but crashed/unbound (dumpsys: Enabled + Crashed, Bound empty)
     *  — Settings shows ON, flows see instance==null. The two states
     *  must be reported distinctly; only a toggle off/on rebinds. */
    public static boolean isBound(){ return instance!=null; }
    public static boolean isEnabled(Context c){
        try{
            String s=Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return s!=null&&s.contains(c.getPackageName());
        }catch(Exception e){ return false; }
    }
    protected void onServiceConnected(){ instance=this; }
    public boolean onUnbind(android.content.Intent i){ instance=null; return super.onUnbind(i); }
    public void onDestroy(){ instance=null; super.onDestroy(); }
    public void onInterrupt(){}

    public void onAccessibilityEvent(AccessibilityEvent ev){
        if(ev==null) return;
        CharSequence pkgCs=ev.getPackageName();
        if(pkgCs==null) return;
        String pkg=pkgCs.toString();
        int type=ev.getEventType();
        if(type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
           ||type==AccessibilityEvent.TYPE_WINDOWS_CHANGED){
            if(!pkg.isEmpty()){ foregroundPackage=pkg; lastEventAt=System.currentTimeMillis(); }
            // App-open trigger, accessibility edition (faster + more reliable
            // than UsageStats polling). Edge-triggered per package, debounced.
            if(type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
               &&!pkg.equals(getPackageName())
               &&!(pkg.equals(lastFiredPkg)&&System.currentTimeMillis()-lastFiredAt<5000)){
                boolean any=false;
                for(Flow f:Store.flows(this))
                    if(f.enabled&&f.trigger==Flow.T_APP_OPEN&&Match.matches(pkg,f.triggerVal.trim())) any=true;
                if(any){
                    lastFiredPkg=pkg; lastFiredAt=System.currentTimeMillis();
                    for(Flow f:Store.flows(this))
                        if(f.enabled&&f.trigger==Flow.T_APP_OPEN&&Match.matches(pkg,f.triggerVal.trim()))
                            Actions.fire(this,f,"app opened "+pkg+" (accessibility)");
                }
            }
        }
    }
}
