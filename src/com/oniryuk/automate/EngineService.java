package com.oniryuk.automate;
import android.app.*; import android.app.usage.*; import android.content.*; import android.net.*;
import android.net.wifi.WifiManager; import android.os.*;
import java.util.*;
/** Foreground engine: polls time/battery/interval/app-open every 30s;
 *  charger, screen and Wi-Fi arrive via receivers/callbacks. */
public class EngineService extends Service {
    Handler h=new Handler(Looper.getMainLooper());
    BroadcastReceiver power, screen, settingsRx;
    ConnectivityManager.NetworkCallback wifiCb;
    boolean wifiWas=false;
    public static void start(Context c){ try{ c.startForegroundService(new Intent(c,EngineService.class)); }catch(Exception e){} }
    public IBinder onBind(Intent i){ return null; }
    public int onStartCommand(Intent i,int flags,int startId){
        Actions.ensureChannels(this);
        int n=Store.enabledCount(this);
        Intent open=new Intent(this,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notif=new Notification.Builder(this,"engine").setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("Karakuri running").setContentText(n+(n==1?" flow":" flows")+" on")
            .setContentIntent(pi).setOngoing(true).build();
        startForeground(1,notif,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        scheduleTimeAlarms();
        if(power==null){
            power=new BroadcastReceiver(){ public void onReceive(Context c,Intent in){
                boolean plugged=Intent.ACTION_POWER_CONNECTED.equals(in.getAction());
                for(Flow f:Store.flows(c)) if(f.enabled &&
                    ((plugged&&f.trigger==Flow.T_PLUG)||(!plugged&&f.trigger==Flow.T_UNPLUG)))
                    Actions.fire(c,f,plugged?"charger plugged in":"charger unplugged");
            }};
            IntentFilter fl=new IntentFilter(); fl.addAction(Intent.ACTION_POWER_CONNECTED); fl.addAction(Intent.ACTION_POWER_DISCONNECTED);
            registerReceiver(power,fl);
            screen=new BroadcastReceiver(){ public void onReceive(Context c,Intent in){
                boolean on=Intent.ACTION_SCREEN_ON.equals(in.getAction());
                for(Flow f:Store.flows(c)) if(f.enabled &&
                    ((on&&f.trigger==Flow.T_SCREEN_ON)||(!on&&f.trigger==Flow.T_SCREEN_OFF)))
                    Actions.fire(c,f,on?"screen on":"screen off");
            }};
            IntentFilter sf=new IntentFilter(); sf.addAction(Intent.ACTION_SCREEN_ON); sf.addAction(Intent.ACTION_SCREEN_OFF);
            registerReceiver(screen,sf);
            // Settings-triggered flows: Bluetooth / airplane / DND /
            // headphones / unlock.
            settingsRx=new BroadcastReceiver(){ public void onReceive(Context c,Intent in){
                String a=in.getAction(); int trig=-1; String why="";
                if(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)){
                    int st=in.getIntExtra(android.bluetooth.BluetoothAdapter.EXTRA_STATE,-1);
                    if(st==android.bluetooth.BluetoothAdapter.STATE_ON){ trig=Flow.T_BT_ON; why="Bluetooth on"; }
                    else if(st==android.bluetooth.BluetoothAdapter.STATE_OFF){ trig=Flow.T_BT_OFF; why="Bluetooth off"; }
                } else if(Intent.ACTION_AIRPLANE_MODE_CHANGED.equals(a)){
                    boolean on=in.getBooleanExtra("state",false);
                    trig=on?Flow.T_AIRPLANE_ON:Flow.T_AIRPLANE_OFF; why="Airplane mode "+(on?"on":"off");
                } else if(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED.equals(a)){
                    android.app.NotificationManager nm=(android.app.NotificationManager)
                        c.getSystemService(Context.NOTIFICATION_SERVICE);
                    boolean on=nm.getCurrentInterruptionFilter()
                        !=android.app.NotificationManager.INTERRUPTION_FILTER_ALL;
                    trig=on?Flow.T_DND_ON:Flow.T_DND_OFF; why="Do Not Disturb "+(on?"on":"off");
                } else if(Intent.ACTION_HEADSET_PLUG.equals(a)){
                    if(in.getIntExtra("state",0)==1){ trig=Flow.T_HEADPHONES; why="headphones plugged in"; }
                } else if(Intent.ACTION_USER_PRESENT.equals(a)){
                    trig=Flow.T_UNLOCK; why="phone unlocked";
                }
                if(trig<0) return;
                for(Flow f:Store.flows(c)) if(f.enabled&&f.trigger==trig)
                    Actions.fire(c,f,why);
            }};
            IntentFilter xf=new IntentFilter();
            xf.addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED);
            xf.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            xf.addAction(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
            xf.addAction(Intent.ACTION_HEADSET_PLUG);
            xf.addAction(Intent.ACTION_USER_PRESENT);
            registerReceiver(settingsRx,xf);
            // Wi-Fi connect/disconnect via network callback (no location needed
            // for connect state; SSID filter is best-effort).
            try{
                ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
                wifiCb=new ConnectivityManager.NetworkCallback(){
                    public void onAvailable(Network net){ wifiEvent(true); }
                    public void onLost(Network net){ wifiEvent(false); }
                };
                cm.registerNetworkCallback(new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),wifiCb);
            }catch(Exception e){}
            h.postDelayed(this::tick,2000);
        }
        return START_STICKY;
    }
    void wifiEvent(boolean connected){
        if(connected==wifiWas) return; wifiWas=connected;
        String ssid="";
        try{ WifiManager wm=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
            if(wm!=null&&wm.getConnectionInfo()!=null) ssid=wm.getConnectionInfo().getSSID();
            if(ssid!=null) ssid=ssid.replace("\"",""); if("<unknown ssid>".equals(ssid)) ssid="";
        }catch(Exception e){}
        for(Flow f:Store.flows(this)){ if(!f.enabled) continue;
            if(connected&&f.trigger==Flow.T_WIFI_ON){
                // SSID filter: fire if blank, matching, or SSID unreadable
                // (Android hides it without location permission).
                if(f.triggerVal.isEmpty()||ssid.isEmpty()||ssid.toLowerCase(Locale.US)
                        .contains(f.triggerVal.toLowerCase(Locale.US)))
                    Actions.fire(this,f,"Wi-Fi connected"+(ssid.isEmpty()?"":" "+ssid));
            }
            if(!connected&&f.trigger==Flow.T_WIFI_OFF) Actions.fire(this,f,"Wi-Fi disconnected");
        }
    }
    void tick(){
        try{ check(); }catch(Exception e){}
        try{ startForegroundService(new Intent(this,EngineService.class)); }catch(Exception e){}
        h.postDelayed(this::tick,30000);
    }
    void check(){
        List<Flow> flows=Store.flows(this); boolean dirty=false;
        int pct=Vars.batteryPct(this);
        Calendar cal=Calendar.getInstance();
        int day=cal.get(Calendar.DAY_OF_YEAR)*10000+cal.get(Calendar.YEAR);
        String now=String.format(Locale.US,"%02d:%02d",cal.get(Calendar.HOUR_OF_DAY),cal.get(Calendar.MINUTE));
        Set<String> opened=null;
        for(Flow f:flows){ if(!f.enabled) continue;
            switch(f.trigger){
                case Flow.T_TIME: {
                    // Robust: fire when local time >= HH:MM and not yet fired
                    // today, with a 15-minute catch-up window if the poll
                    // slept past the exact minute (Doze / Samsung kill).
                    int target=parseTime(f.triggerVal);
                    int nowMin=cal.get(Calendar.HOUR_OF_DAY)*60+cal.get(Calendar.MINUTE);
                    if(target>=0&&f.lastDay!=day&&nowMin>=target){
                        f.lastDay=day; dirty=true;
                        if(nowMin-target<=15) Actions.fire(this,f,"time "+f.triggerVal);
                        else Store.log(this,f.name+": time "+f.triggerVal
                            +" skipped — catch-up window passed (engine was asleep/killed)");
                    }
                    break; }
                case Flow.T_BATT_BELOW: case Flow.T_BATT_ABOVE: {
                    if(pct<0) break; int v=parse(f.triggerVal,20);
                    boolean state=f.trigger==Flow.T_BATT_BELOW? pct<v : pct>v;
                    if(state&&!f.lastState) Actions.fire(this,f,"battery "+pct+"%");
                    if(state!=f.lastState){ f.lastState=state; dirty=true; } break; }
                case Flow.T_INTERVAL: {
                    long mins=Math.max(1,parse(f.triggerVal,15));
                    if(f.lastInterval==0){ f.lastInterval=System.currentTimeMillis(); dirty=true; }
                    else if(System.currentTimeMillis()-f.lastInterval>=mins*60000L){
                        f.lastInterval=System.currentTimeMillis(); dirty=true; Actions.fire(this,f,"every "+mins+" min"); }
                    break; }
                case Flow.T_APP_OPEN: {
                    // Accessibility service fires this instantly when enabled;
                    // UsageStats poll is only the fallback (avoid double-fire).
                    if(KarakuriAccessibilityService.isEnabled(this)) break;
                    if(opened==null) opened=recentlyOpenedApps();
                    boolean state=opened.contains(f.triggerVal.trim());
                    if(state&&!f.lastState) Actions.fire(this,f,"app opened "+f.triggerVal);
                    if(state!=f.lastState){ f.lastState=state; dirty=true; } break; }
            }
        }
        if(dirty) Store.save(this,flows);
    }
    /** Packages that came to foreground in the last ~70s. Empty without
     *  Usage access grant — app-open flows simply never fire (graceful). */
    Set<String> recentlyOpenedApps(){
        Set<String> out=new HashSet<>();
        try{
            UsageStatsManager usm=(UsageStatsManager)getSystemService(USAGE_STATS_SERVICE);
            long end=System.currentTimeMillis();
            UsageEvents ev=usm.queryEvents(end-70000,end);
            UsageEvents.Event e=new UsageEvents.Event();
            while(ev.hasNextEvent()){ ev.getNextEvent(e);
                if(e.getEventType()==UsageEvents.Event.MOVE_TO_FOREGROUND) out.add(e.getPackageName()); }
        }catch(Exception ex){}
        return out;
    }
    static int parse(String s,int d){ try{return Integer.parseInt(s.trim());}catch(Exception e){return d;} }
    public void onDestroy(){
        if(power!=null) try{unregisterReceiver(power);}catch(Exception e){}
        if(screen!=null) try{unregisterReceiver(screen);}catch(Exception e){}
        if(settingsRx!=null) try{unregisterReceiver(settingsRx);}catch(Exception e){}
        if(wifiCb!=null) try{ ((ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE))
            .unregisterNetworkCallback(wifiCb); }catch(Exception e){}
        super.onDestroy();
    }

    static int parseTime(String s){
        if(s==null) return -1; s=s.trim().toLowerCase(Locale.US);
        boolean pm=s.endsWith("pm"), am=s.endsWith("am");
        s=s.replace("am","").replace("pm","").trim();
        String[] p=s.split(":"); if(p.length!=2) return -1;
        try{ int h=Integer.parseInt(p[0].trim()), m=Integer.parseInt(p[1].trim());
            if(pm&&h<12) h+=12; if(am&&h==12) h=0;
            if(h<0||h>23||m<0||m>59) return -1; return h*60+m;
        }catch(Exception e){ return -1; }
    }
    public static String nextFireText(Flow f){
        int t=parseTime(f.triggerVal); if(t<0) return "Next: (set a valid HH:MM time)";
        Calendar cal=Calendar.getInstance();
        int nowMin=cal.get(Calendar.HOUR_OF_DAY)*60+cal.get(Calendar.MINUTE);
        int day=cal.get(Calendar.DAY_OF_YEAR)*10000+cal.get(Calendar.YEAR);
        String hhmm=String.format(Locale.US,"%02d:%02d",t/60,t%60);
        if(f.lastDay==day||nowMin>t+15) return "Next: tomorrow "+hhmm;
        return "Next: today "+hhmm;
    }
    void scheduleTimeAlarms(){
        try{
            AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE);
            boolean exact=am.canScheduleExactAlarms();
            for(Flow f:Store.flows(this)){
                if(!f.enabled||f.trigger!=Flow.T_TIME) continue;
                int t=parseTime(f.triggerVal); if(t<0) continue;
                Calendar cal=Calendar.getInstance();
                cal.set(Calendar.HOUR_OF_DAY,t/60); cal.set(Calendar.MINUTE,t%60);
                cal.set(Calendar.SECOND,0); cal.set(Calendar.MILLISECOND,0);
                int day=cal.get(Calendar.DAY_OF_YEAR)*10000+cal.get(Calendar.YEAR);
                if(cal.getTimeInMillis()<=System.currentTimeMillis()||f.lastDay==day)
                    cal.add(Calendar.DAY_OF_YEAR,1);
                Intent i=new Intent(this,AlarmReceiver.class); i.putExtra("flowId",f.id);
                PendingIntent pi=PendingIntent.getBroadcast(this,f.id.hashCode(),i,
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                if(exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cal.getTimeInMillis(),pi);
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cal.getTimeInMillis(),pi);
            }
        }catch(Exception e){}
    }
}
