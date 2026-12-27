package com.oniryuk.automate;
import android.content.*; import android.os.BatteryManager;
import java.text.SimpleDateFormat; import java.util.*;
import java.util.regex.*;
/** Variable expansion: %BATT %TIME %DATE %CHARGING %FLOW built-ins, plus
 *  per-run variables set by steps (%NAME, uppercase letters/digits/_). */
public class Vars {
    public static int batteryPct(Context c){
        Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(b==null) return -1;
        int lvl=b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1), sc=b.getIntExtra(BatteryManager.EXTRA_SCALE,100);
        return lvl<0?-1:lvl*100/sc;
    }
    public static boolean charging(Context c){
        Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(b==null) return false;
        int st=b.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
        return st==BatteryManager.BATTERY_STATUS_CHARGING||st==BatteryManager.BATTERY_STATUS_FULL;
    }
    public static String expand(Context c,Flow f,Map<String,String> vars,String text){
        if(text==null||!text.contains("%")) return text==null?"":text;
        Map<String,String> all=new HashMap<>();
        if(vars!=null) all.putAll(vars);
        all.put("BATT",String.valueOf(batteryPct(c)));
        all.put("TIME",new SimpleDateFormat("HH:mm",Locale.US).format(new Date()));
        all.put("DATE",new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date()));
        all.put("CHARGING",charging(c)?"yes":"no");
        all.put("FLOW",f==null?"":f.name);
        Date now=new Date();
        all.put("WEEKDAY",new SimpleDateFormat("EEE",Locale.US).format(now));
        all.put("DAY",new SimpleDateFormat("d",Locale.US).format(now));
        all.put("MONTH",new SimpleDateFormat("M",Locale.US).format(now));
        all.put("YEAR",new SimpleDateFormat("yyyy",Locale.US).format(now));
        all.put("EPOCH",String.valueOf(now.getTime()/1000));
        all.put("MODEL",android.os.Build.MODEL);
        all.put("ANDROID",android.os.Build.VERSION.RELEASE);
        try{ android.os.StatFs sf=new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            all.put("STORAGE_FREE_GB",String.valueOf(sf.getAvailableBytes()/1073741824L)); }catch(Exception e){}
        try{ android.app.ActivityManager.MemoryInfo mi=new android.app.ActivityManager.MemoryInfo();
            ((android.app.ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mi);
            all.put("RAM_FREE_MB",String.valueOf(mi.availMem/1048576L)); }catch(Exception e){}
        try{ Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if(b!=null) all.put("BATT_TEMP",String.valueOf(b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0)/10)); }catch(Exception e){}
        Matcher m=Pattern.compile("%([A-Z][A-Z0-9_]*)").matcher(text);
        StringBuffer sb=new StringBuffer();
        while(m.find()){ String v=all.get(m.group(1));
            m.appendReplacement(sb,Matcher.quoteReplacement(v==null?m.group(0):v)); }
        m.appendTail(sb); return sb.toString();
    }
    public static String snapshot(Map<String,String> vars){
        if(vars==null||vars.isEmpty()) return "";
        StringBuilder sb=new StringBuilder(" vars:");
        for(Map.Entry<String,String> e:new TreeMap<>(vars).entrySet()){
            String k=e.getKey(); String v=e.getValue();
            if(k.startsWith("NOTIF_")||k.equals("LOC")||k.equals("LAT")||k.equals("LON")||k.contains("PASSWORD")||k.equals("READ")||k.equals("FILE")) v="[redacted]";
            else if(v.length()>80) v=v.substring(0,80)+"…";
            sb.append(" %").append(e.getKey()).append("=").append(v.replace("\n"," | ")); }
        return sb.toString();
    }
}
