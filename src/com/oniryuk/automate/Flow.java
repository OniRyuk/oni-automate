package com.oniryuk.automate;
import org.json.*;
import java.util.*;
/**
 * A flow: one trigger -> ordered list of steps (actions).
 * Legacy single-action fields (action/a1/a2) mirror step 1 so old prefs and
 * old community JSON keep working; new JSON carries an "actions" array.
 */
public class Flow {
    public static final int T_TIME=0,T_BATT_BELOW=1,T_BATT_ABOVE=2,T_PLUG=3,T_UNPLUG=4,T_INTERVAL=5,
        T_WIFI_ON=6,T_WIFI_OFF=7,T_SCREEN_ON=8,T_SCREEN_OFF=9,T_APP_OPEN=10,
        T_BT_ON=11,T_BT_OFF=12,T_AIRPLANE_ON=13,T_AIRPLANE_OFF=14,T_DND_ON=15,T_DND_OFF=16,
        T_HEADPHONES=17,T_UNLOCK=18,T_NOTIFICATION=19;
    public static final int A_NOTIF=0,A_TOAST=1,A_OPEN_APP=2,A_URL=3,A_VIBRATE=4,A_FLASH=5,A_SHELL=6,A_TERMUX=7,
        A_DELAY=8,A_SETVAR=9,A_HTTP=10,A_CLIP=11,A_VOLUME=12,A_TTS=13,A_RUNFLOW=14,A_DND=15,
        // 3.0 Accessibility UI automation + settings (16+; never community-safe)
        A_WAIT_APP=16,A_WAIT_TEXT=17,A_TAP_TEXT=18,A_TAP_DESC=19,A_TAP_ID=20,A_TAP_XY=21,
        A_TYPE=22,A_CLEAR=23,A_SCROLL=24,A_SWIPE=25,A_GLOBAL=26,A_READ_TEXT=27,
        A_WAIT_NOTIF=28,A_GOTO=29,A_SETTINGS_TOGGLE=30,A_BRIGHTNESS=31,A_SCREEN_TIMEOUT=32,
        A_OPEN_SETTINGS=33,A_LONG_TAP=34,A_KEY=35,
        // 3.6 verified conversation navigation (never community-safe)
        A_OPEN_CHAT=36,A_VERIFY_CHAT=37,
        // 4.0 vast abilities pack
        A_RANDOM=38,A_MATH=39,A_TEXT=40,A_DEVICE_INFO=41,A_MEDIA=42,A_RINGER=43,
        A_BEEP=44,A_ALARM=45,A_TIMER=46,A_CALENDAR=47,A_MAPS=48,A_CAMERA=49,
        A_SHARE=50,A_EMAIL=51,A_SMS=52,A_CALL=53,A_FILE_WRITE=54,A_FILE_READ=55,
        A_LOCATION=56,A_PING=57,A_LOCK=58,A_SCREENSHOT=59,A_STOP=60,A_INTENT=61,
        A_APP_INFO=62,A_PANEL=63,A_WALLPAPER=64,A_CONTACT=65;
    // Per-step IF conditions.
    public static final int C_NONE=0,C_BATT_ABOVE=1,C_BATT_BELOW=2,C_CHARGING=3,C_NOT_CHARGING=4,
        C_TIME_WINDOW=5,C_VAR_EQUALS=6,C_VAR_CONTAINS=7,C_WEEKDAY=8,C_VAR_EMPTY=9,C_VAR_NOTEMPTY=10,C_VAR_GT=11,C_VAR_LT=12,C_SCREEN_ON=13;
    public static final String[] TRIGGERS={"At a time of day","When battery drops below…","When battery rises above…",
        "When charger is plugged in","When charger is unplugged","Every few minutes",
        "When Wi-Fi connects","When Wi-Fi disconnects","When screen turns on","When screen turns off",
        "When an app is opened",
        "Settings — Bluetooth turns on","Settings — Bluetooth turns off",
        "Settings — Airplane mode turns on","Settings — Airplane mode turns off",
        "Settings — Do Not Disturb turns on","Settings — Do Not Disturb turns off",
        "When headphones are plugged in","When phone is unlocked",
        "When a notification arrives (reply watcher)"};
    public static final String[] ACTIONS={"Basic — Show a notification","Basic — Show a toast message","Basic — Open an app","Basic — Open a website",
        "Basic — Vibrate","Basic — Flashlight","Dev — Run a shell command","Dev — Run a Termux command",
        "Basic — Wait (delay)","Dev — Set a variable","Dev — HTTP request","Basic — Copy to clipboard","Settings — Set volume","Basic — Speak text (TTS)",
        "Dev — Run another flow","Settings — Do Not Disturb",
        "Apps & UI — Wait for app","Apps & UI — Wait for text on screen",
        "Apps & UI — Tap text","Apps & UI — Tap description","Apps & UI — Tap view ID",
        "Apps & UI — Tap screen position %","Apps & UI — Type text","Apps & UI — Clear field",
        "Apps & UI — Scroll","Apps & UI — Swipe","Apps & UI — Press Back / Home…",
        "Apps & UI — Read text from screen",
        "Messages — Wait for notification (reply)",
        "Dev — Jump to step (if/else)",
        "Settings — Toggle Wi-Fi / Bluetooth / Airplane / Rotation",
        "Settings — Brightness","Settings — Screen timeout","Settings — Open a Settings page",
        "Apps & UI — Long-press text/description/ID",
        "Apps & UI — Press keyboard key (Enter / Tab / arrows…)",
        "Messages — Open conversation with… (verified)",
        "Messages — Verify conversation is… (stop if not)",
        "Dev — Random number / pick from list","Dev — Calculate (math)","Dev — Transform text",
        "Device — Get device info to variable","Media — Play / pause / next / previous",
        "Settings — Ringer mode (silent / vibrate / normal)","Basic — Beep / play tone",
        "Basic — Set an alarm","Basic — Set a timer","Basic — Create calendar event",
        "Basic — Open Maps / directions","Basic — Open camera",
        "Messages — Share text","Messages — Compose email","Messages — Send SMS",
        "Messages — Call a number","Dev — Write / append a file","Dev — Read a file to variable",
        "Device — Get location to variable","Dev — Ping / check host online",
        "Device — Lock screen","Device — Take screenshot","Dev — Stop this flow",
        "Dev — Send custom intent","Settings — Open app info page",
        "Settings — Open system panel (Wi-Fi / NFC / volume…)","Basic — Set wallpaper from URL",
        "Messages — Add a contact"};
    public static final String[] CONDITIONS={"Always run","Only if battery above %…","Only if battery below %…",
        "Only if charging","Only if not charging","Only between times HH:MM-HH:MM",
        "Only if variable equals… (NAME=value)","Only if variable contains… (NAME=text)","Only on weekdays (Mon-Fri, or list e.g. Mon,Wed)",
        "Only if variable is empty (NAME)","Only if variable is not empty (NAME)",
        "Only if variable number greater than… (NAME=5)","Only if variable number less than… (NAME=5)",
        "Only if screen is on"};

    public static class Step {
        public int action=A_NOTIF, cond=C_NONE;
        public String a1="", a2="", a3="", condVal="";
        public Step(){}
        public Step(int action,String a1,String a2){ this.action=action; this.a1=a1; this.a2=a2; }
        public JSONObject toJson(){ try{ JSONObject o=new JSONObject();
            o.put("action",action); o.put("a1",a1); o.put("a2",a2); o.put("a3",a3);
            o.put("cond",cond); o.put("condVal",condVal); return o;
        }catch(Exception e){ return new JSONObject(); } }
        public static Step fromJson(JSONObject o){ Step s=new Step();
            s.action=o.optInt("action",0); s.a1=o.optString("a1",""); s.a2=o.optString("a2","");
            s.a3=o.optString("a3",""); s.cond=o.optInt("cond",0); s.condVal=o.optString("condVal",""); return s; }
        public String summary(){
            String s;
            switch(action){
                case A_NOTIF: s="Show notification: "+a1; break;
                case A_TOAST: s="Toast: "+a1; break;
                case A_OPEN_APP: s="Open "+(a2.isEmpty()?a1:a2); break;
                case A_URL: s="Open "+a1; break;
                case A_VIBRATE: s="Vibrate"; break;
                case A_FLASH: s="Flashlight "+a1; break;
                case A_SHELL: s="Shell: "+a1+(a3.isEmpty()?"":" → %"+a3); break;
                case A_TERMUX: s="Termux: "+a1+" "+a2; break;
                case A_DELAY: s="Wait "+a1+"s"; break;
                case A_SETVAR: s="Set %"+a1+" = "+a2; break;
                case A_HTTP: s="HTTP "+(a2.toUpperCase(Locale.US).startsWith("POST")?"POST ":"GET ")+a1+(a3.isEmpty()?"":" → %"+a3); break;
                case A_CLIP: s="Copy to clipboard: "+a1; break;
                case A_VOLUME: s="Set "+a1+" volume to "+a2+"%"; break;
                case A_TTS: s="Speak: "+a1; break;
                case A_RUNFLOW: s="Run flow: "+(a2.isEmpty()?a1:a2); break;
                case A_DND: s="Do Not Disturb "+a1; break;
                case A_WAIT_APP: s="Wait for app "+a1+" ("+a2+"s)"; break;
                case A_WAIT_TEXT: s="Wait for text \""+a1+"\" ("+a2+"s)"; break;
                case A_TAP_TEXT: s="Tap text \""+a1+"\""; break;
                case A_TAP_DESC: s="Tap description \""+a1+"\""; break;
                case A_TAP_ID: s="Tap view ID "+a1; break;
                case A_TAP_XY: s="Tap at "+a1+"% of screen"; break;
                case A_TYPE: s="Type \""+(a1.length()>40?a1.substring(0,40)+"…":a1)+"\""+(a2.isEmpty()?"":" into "+a2); break;
                case A_CLEAR: s="Clear field"+(a1.isEmpty()?"":" "+a1); break;
                case A_SCROLL: s="Scroll "+a1; break;
                case A_SWIPE: s="Swipe "+a1; break;
                case A_GLOBAL: s="Press "+a1; break;
                case A_READ_TEXT: s="Read "+a2+" \""+a1+"\" → %"+(a3.isEmpty()?"READ":a3); break;
                case A_WAIT_NOTIF: s="Wait for notification "+a1+" ("+a2+"s)"; break;
                case A_GOTO: s="Jump to step "+a1; break;
                case A_SETTINGS_TOGGLE: s="Settings: "+a1+" "+a2; break;
                case A_BRIGHTNESS: s="Brightness "+a1; break;
                case A_SCREEN_TIMEOUT: s="Screen timeout "+a1+"s"; break;
                case A_OPEN_SETTINGS: s="Open Settings: "+a1; break;
                case A_LONG_TAP: s="Long-press "+a2+" \""+a1+"\""; break;
                case A_KEY: s="Press key: "+a1; break;
                case A_OPEN_CHAT: s="Open conversation with "+a1+" (verified header)"; break;
                case A_VERIFY_CHAT: s="Verify conversation is "+a1+" — stop if not, nothing sent"; break;
                case A_RANDOM: s="Random "+a1+" → %"+(a3.isEmpty()?"RAND":a3); break;
                case A_MATH: s="Calculate "+a1+" → %"+(a3.isEmpty()?"RESULT":a3); break;
                case A_TEXT: s="Text "+a2+": "+a1+" → %"+(a3.isEmpty()?"TEXT":a3); break;
                case A_DEVICE_INFO: s="Device info ("+a1+") → %"+(a3.isEmpty()?"INFO":a3); break;
                case A_MEDIA: s="Media: "+a1; break;
                case A_RINGER: s="Ringer mode: "+a1; break;
                case A_BEEP: s="Beep "+a1; break;
                case A_ALARM: s="Set alarm "+a1+" "+a2; break;
                case A_TIMER: s="Set timer "+a1+"s "+a2; break;
                case A_CALENDAR: s="Calendar event: "+a1; break;
                case A_MAPS: s="Maps: "+a1; break;
                case A_CAMERA: s="Open camera"; break;
                case A_SHARE: s="Share: "+a1; break;
                case A_EMAIL: s="Email "+a1+": "+a2; break;
                case A_SMS: s="SMS "+a1+": "+a2; break;
                case A_CALL: s="Call "+a1; break;
                case A_FILE_WRITE: s="Write file "+a1; break;
                case A_FILE_READ: s="Read file "+a1+" → %"+(a3.isEmpty()?"FILE":a3); break;
                case A_LOCATION: s="Location → %"+(a3.isEmpty()?"LOC":a3); break;
                case A_PING: s="Ping "+a1+" → %"+(a3.isEmpty()?"PING":a3); break;
                case A_LOCK: s="Lock screen"; break;
                case A_SCREENSHOT: s="Take screenshot"; break;
                case A_STOP: s="Stop flow"+(a1.isEmpty()?"":": "+a1); break;
                case A_INTENT: s="Intent: "+a1+" "+a2; break;
                case A_APP_INFO: s="App info: "+a1; break;
                case A_PANEL: s="Open panel: "+a1; break;
                case A_WALLPAPER: s="Set wallpaper: "+a1; break;
                case A_CONTACT: s="Add contact: "+a1; break;
                default: s="Action "+action;
            }
            if(cond!=C_NONE) s+="  [if "+CONDITIONS[Math.min(cond,CONDITIONS.length-1)].replace("Only if ","").replace("Only ","")
                +(condVal.isEmpty()?"":" "+condVal)+"]";
            return s;
        }
    }

    public String id=String.valueOf(System.nanoTime()), name="My flow", triggerVal="08:00";
    public boolean enabled=true, lastState=false;
    public int trigger=T_TIME, lastDay=-1;
    public long lastInterval=0;
    public List<Step> steps=new ArrayList<>();
    // Legacy mirror of step 1 (kept in sync by syncLegacy()).
    public int action=A_NOTIF; public String a1="", a2="";

    public Flow(){ steps.add(new Step()); }
    public void syncLegacy(){ if(!steps.isEmpty()){ Step s=steps.get(0); action=s.action; a1=s.a1; a2=s.a2; } }
    public Step first(){ if(steps.isEmpty()) steps.add(new Step()); return steps.get(0); }

    public JSONObject toJson(){ syncLegacy(); try{ JSONObject o=new JSONObject();
        o.put("id",id); o.put("name",name); o.put("enabled",enabled); o.put("trigger",trigger);
        o.put("triggerVal",triggerVal); o.put("action",action); o.put("a1",a1); o.put("a2",a2);
        JSONArray arr=new JSONArray(); for(Step s:steps) arr.put(s.toJson()); o.put("actions",arr);
        o.put("lastState",lastState); o.put("lastDay",lastDay); o.put("lastInterval",lastInterval); return o;
    }catch(Exception e){ return new JSONObject(); } }

    public static Flow fromJson(JSONObject o){ Flow f=new Flow(); f.steps.clear();
        f.id=o.optString("id",f.id); f.name=o.optString("name","My flow"); f.enabled=o.optBoolean("enabled",true);
        f.trigger=o.optInt("trigger",0); f.triggerVal=o.optString("triggerVal","08:00");
        JSONArray arr=o.optJSONArray("actions");
        if(arr!=null && arr.length()>0){ for(int i=0;i<arr.length()&&i<200;i++){
            JSONObject so=arr.optJSONObject(i); if(so!=null) f.steps.add(Step.fromJson(so)); } }
        else f.steps.add(new Step(o.optInt("action",0), o.optString("a1",""), o.optString("a2","")));
        f.lastState=o.optBoolean("lastState",false); f.lastDay=o.optInt("lastDay",-1);
        f.lastInterval=o.optLong("lastInterval",0); f.syncLegacy(); return f; }

    public String triggerSummary(){
        switch(trigger){
            case T_TIME: return "Every day at "+triggerVal;
            case T_BATT_BELOW: return "When battery drops below "+triggerVal+"%";
            case T_BATT_ABOVE: return "When battery rises above "+triggerVal+"%";
            case T_PLUG: return "When charger is plugged in";
            case T_UNPLUG: return "When charger is unplugged";
            case T_INTERVAL: return "Every "+triggerVal+" minutes";
            case T_WIFI_ON: return "When Wi-Fi connects"+(triggerVal.isEmpty()?"":" ("+triggerVal+")");
            case T_WIFI_OFF: return "When Wi-Fi disconnects";
            case T_SCREEN_ON: return "When screen turns on";
            case T_SCREEN_OFF: return "When screen turns off";
            case T_APP_OPEN: return "When app opens: "+triggerVal;
            case T_BT_ON: return "When Bluetooth turns on";
            case T_BT_OFF: return "When Bluetooth turns off";
            case T_AIRPLANE_ON: return "When Airplane mode turns on";
            case T_AIRPLANE_OFF: return "When Airplane mode turns off";
            case T_DND_ON: return "When Do Not Disturb turns on";
            case T_DND_OFF: return "When Do Not Disturb turns off";
            case T_HEADPHONES: return "When headphones are plugged in";
            case T_UNLOCK: return "When phone is unlocked";
            case T_NOTIFICATION: return "When a notification arrives"+(triggerVal.isEmpty()?"":" ("+triggerVal+")");
        } return ""; }
    public String actionSummary(){
        if(steps.size()==1) return steps.get(0).summary();
        StringBuilder sb=new StringBuilder();
        for(int i=0;i<steps.size();i++){ if(i>0) sb.append(" → "); sb.append(steps.get(i).summary()); }
        return sb.toString(); }
    public String summary(){ return triggerSummary()+"  →  "+actionSummary(); }
}
