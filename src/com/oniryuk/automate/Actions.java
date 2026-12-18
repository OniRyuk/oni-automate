package com.oniryuk.automate;
import android.app.*; import android.content.*; import android.hardware.camera2.CameraManager;
import android.media.AudioManager; import android.net.Uri; import android.os.*;
import android.speech.tts.TextToSpeech; import android.widget.Toast;
import java.io.*; import java.net.*; import java.util.*;
/**
 * Sequential multi-step runner. Steps run on a background thread in order;
 * delay/shell/HTTP block that thread (not the UI). Each step is condition-
 * gated, timed, and logged. Variables live for one run and carry between steps.
 */
public class Actions {
    static boolean torchOn=false;
    static class StopFlow extends Exception{ StopFlow(String m){ super(m); } }
    static final ThreadLocal<Integer> depth=new ThreadLocal<>();
    static TextToSpeech tts; static boolean ttsReady=false;

    public static void ensureChannels(Context c){
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("alerts","Flow alerts",NotificationManager.IMPORTANCE_HIGH));
        NotificationChannel q=new NotificationChannel("engine","Engine",NotificationManager.IMPORTANCE_LOW);
        q.setShowBadge(false); nm.createNotificationChannel(q);
    }
    public static void notify(Context c,String title,String text){
        ensureChannels(c);
        Intent i=new Intent(c,MainActivity.class); i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi=PendingIntent.getActivity(c,(int)System.currentTimeMillis(),i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,"alerts").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi).setAutoCancel(true).build();
        ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).notify((int)(System.currentTimeMillis()%100000),n);
    }

    /** Background activity launches are blocked by Android (BAL) when
     *  Karakuri isn't visible — the flow fires but the app silently doesn't
     *  open. Fix: if we're not foreground, launch via a full-screen-intent
     *  notification (falls back to a heads-up tap-to-open notification). */
    static boolean appVisible(Context c){
        try{ ActivityManager am=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
            for(ActivityManager.RunningAppProcessInfo pi:am.getRunningAppProcesses())
                if(pi.processName.equals(c.getPackageName()))
                    return pi.importance<=ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND;
        }catch(Exception e){}
        return false;
    }
    static String launch(Context c,Intent i,String label){
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(appVisible(c)){ c.startActivity(i); return "Opened "+label; }
        ensureChannels(c);
        PendingIntent pi=PendingIntent.getActivity(c,(int)System.currentTimeMillis(),i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,"alerts")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Karakuri: open "+label)
            .setContentText("Tap to open "+label)
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(pi).setFullScreenIntent(pi,true)
            .setAutoCancel(true).build();
        ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE))
            .notify((int)(System.currentTimeMillis()%100000),n);
        return "Opening "+label+" via full-screen intent (background launch)";
    }
    static void main(Runnable r){ new Handler(Looper.getMainLooper()).post(r); }
    static String ex(Context c,Flow f,Map<String,String> v,String s){ return Vars.expand(c,f,v,s); }

    static boolean conditionMet(Context c,Flow f,Flow.Step s,Map<String,String> vars){
        switch(s.cond){
            case Flow.C_NONE: return true;
            case Flow.C_BATT_ABOVE: return Vars.batteryPct(c)>parse(s.condVal,50);
            case Flow.C_BATT_BELOW: return Vars.batteryPct(c)<parse(s.condVal,50);
            case Flow.C_CHARGING: return Vars.charging(c);
            case Flow.C_NOT_CHARGING: return !Vars.charging(c);
            case Flow.C_TIME_WINDOW: {
                String[] p=s.condVal.split("-"); if(p.length!=2) return false;
                String now=new java.text.SimpleDateFormat("HH:mm",Locale.US).format(new Date());
                String a=p[0].trim(), b=p[1].trim();
                return a.compareTo(b)<=0 ? (now.compareTo(a)>=0&&now.compareTo(b)<=0)
                                          : (now.compareTo(a)>=0||now.compareTo(b)<=0); }
            case Flow.C_VAR_EQUALS: case Flow.C_VAR_CONTAINS: {
                int eq=s.condVal.indexOf('='); if(eq<0) return false;
                String name=s.condVal.substring(0,eq).trim().toUpperCase(Locale.US);
                String want=ex(c,f,vars,s.condVal.substring(eq+1));
                String have=vars.getOrDefault(name,"");
                return s.cond==Flow.C_VAR_EQUALS ? have.equals(want) : have.contains(want); }
            case Flow.C_WEEKDAY: {
                String today=new java.text.SimpleDateFormat("EEE",Locale.US).format(new Date());
                String want=s.condVal.trim();
                if(want.isEmpty()) return !today.equals("Sat")&&!today.equals("Sun");
                for(String d:want.split(",")) if(d.trim().equalsIgnoreCase(today)) return true;
                return false; }
            case Flow.C_VAR_EMPTY: case Flow.C_VAR_NOTEMPTY: {
                String name=s.condVal.trim().toUpperCase(Locale.US).replace("%","");
                boolean empty=vars.getOrDefault(name,"").trim().isEmpty();
                return s.cond==Flow.C_VAR_EMPTY?empty:!empty; }
            case Flow.C_VAR_GT: case Flow.C_VAR_LT: {
                int eq=s.condVal.indexOf('='); if(eq<0) return false;
                String name=s.condVal.substring(0,eq).trim().toUpperCase(Locale.US);
                try{ double have=Double.parseDouble(vars.getOrDefault(name,"0"));
                     double want=Double.parseDouble(ex(c,f,vars,s.condVal.substring(eq+1)));
                     return s.cond==Flow.C_VAR_GT?have>want:have<want;
                }catch(Exception e){ return false; } }
            case Flow.C_SCREEN_ON: {
                PowerManager pm=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
                return pm!=null&&pm.isInteractive(); }
        } return true;
    }
    /** Tiny safe math evaluator: + - * / % ^ parentheses, decimals. */
    static double evalMath(String expr){
        final String s=expr.replaceAll("[^0-9+\\-*/%.()^ ]","");
        final int[] pos={0};
        class P{
            double parseExpr(){ double v=parseTerm();
                while(true){ skip(); if(eat('+')) v+=parseTerm(); else if(eat('-')) v-=parseTerm(); else return v; } }
            double parseTerm(){ double v=parseFactor();
                while(true){ skip(); if(eat('*')) v*=parseFactor(); else if(eat('/')) v/=parseFactor();
                    else if(eat('%')) v%=parseFactor(); else return v; } }
            double parseFactor(){ double v=parseAtom(); skip();
                if(eat('^')) v=Math.pow(v,parseFactor()); return v; }
            double parseAtom(){ skip();
                if(eat('(')){ double v=parseExpr(); eat(')'); return v; }
                if(eat('-')) return -parseAtom();
                int start=pos[0];
                while(pos[0]<s.length()&&(Character.isDigit(s.charAt(pos[0]))||s.charAt(pos[0])=='.')) pos[0]++;
                if(start==pos[0]) throw new IllegalArgumentException("bad number at "+pos[0]);
                return Double.parseDouble(s.substring(start,pos[0])); }
            void skip(){ while(pos[0]<s.length()&&s.charAt(pos[0])==' ') pos[0]++; }
            boolean eat(char ch){ skip();
                if(pos[0]<s.length()&&s.charAt(pos[0])==ch){ pos[0]++; return true; } return false; }
        }
        return new P().parseExpr();
    }
    static int parse(String s,int d){ try{return Integer.parseInt(s.trim());}catch(Exception e){return d;} }

    /** Placeholder validation: templates ship with fill-in text. Running
     *  with it left in fails mysteriously, so refuse up front, plainly. */
    public static java.util.List<String> placeholders(Flow f){
        java.util.List<String> out=new ArrayList<>();
        String[] marks={"CONTACT NAME HERE","your-username-here","com.example.app","Pick your app","Edit this text"};
        for(int i=0;i<f.steps.size();i++){ Flow.Step st=f.steps.get(i);
            String all=(st.a1+" "+st.a2+" "+st.a3);
            for(String m:marks) if(all.contains(m))
                out.add("Step "+(i+1)+": replace \""+m+"\"");
            if(st.action==Flow.A_SETVAR&&st.a2.trim().isEmpty())
                out.add("Step "+(i+1)+": set a value for %"+st.a1);
        }
        return out;
    }
    static boolean isFailure(String r){
        if(r==null) return false; String x=r.toLowerCase(Locale.US);
        return x.contains("couldn't find")||x.contains("timed out")||x.contains("not found")
            ||x.contains("accessibility is")||x.contains("stopped:")||x.contains("wouldn't accept")
            ||x.contains("was cancelled")||x.contains("no text field")||x.contains("refused");
    }
    /** Fire-and-forget run (trigger or Test). Returns immediately. */
    public static String run(final Context c,final Flow f){ return run(c,f,null); }
    public static String run(final Context c,final Flow f,final Map<String,String> initialVars){
        java.util.List<String> ph=placeholders(f);
        if(!ph.isEmpty()){
            String msg="Fill these in first:\n"+String.join("\n",ph);
            Store.log(c,f.name+" not run — "+msg.replace("\n","; "));
            notify(c,f.name+" needs filling in",msg);
            return msg;
        }
        new Thread(()->runSync(c,f,initialVars)).start();
        return "Running "+f.steps.size()+" step(s)… (see Activity log)";
    }
    public static void fire(Context c,Flow f,String why){ fire(c,f,why,null); }
    public static void fire(Context c,Flow f,String why,Map<String,String> initialVars){
        Store.log(c,f.name+" fired ("+why+")");
        run(c,f,initialVars);
    }

    /** Wake + swipe-unlock. OFF by default ("wakeSwipe" pref) — the developer
     *  switches it on himself in More tab. Only dismisses a swipe-only
     *  lock; PIN/pattern/biometric locks are never bypassed. */
    public static boolean wakeSwipeEnabled(Context c){
        return c.getSharedPreferences("oni",Context.MODE_PRIVATE).getBoolean("wakeSwipe",false);
    }
    static void wakeAndSwipe(Context c,Flow f){
        if(!wakeSwipeEnabled(c)) return;
        boolean needsScreen=false;
        for(Flow.Step st:f.steps) if(st.action>=16||st.action==Flow.A_OPEN_APP||st.action==Flow.A_URL) needsScreen=true;
        if(!needsScreen) return;
        try{
            PowerManager pm=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
            KeyguardManager km=(KeyguardManager)c.getSystemService(Context.KEYGUARD_SERVICE);
            boolean locked=km!=null&&km.isKeyguardLocked();
            if(pm!=null&&!pm.isInteractive()){
                PowerManager.WakeLock wl=pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK|PowerManager.ACQUIRE_CAUSES_WAKEUP,"karakuri:wake");
                wl.acquire(60000);
                Store.log(c,f.name+": wake+swipe — screen woken");
                Thread.sleep(900);
            }
            if(locked){
                if(km.isDeviceSecure()){
                    Store.log(c,f.name+": wake+swipe — secure lock (PIN/biometric) present, cannot swipe past it; UI steps will fail safe");
                    return;
                }
                boolean ok=Ui.swipe(c,50,85,50,25);
                Thread.sleep(700);
                Store.log(c,f.name+": wake+swipe — swipe "+(ok?"sent":"failed")
                    +", keyguard now "+(km.isKeyguardLocked()?"still locked":"unlocked"));
            }
        }catch(Exception e){ Store.log(c,f.name+": wake+swipe error — "+e.getMessage()); }
    }
    static void runSync(Context c,Flow f){ runSync(c,f,null); }
    static void runSync(Context c,Flow f,Map<String,String> initialVars){
        int d=depth.get()==null?0:depth.get();
        if(d>3){ Store.log(c,f.name+": stopped — run-flow nesting too deep"); return; }
        depth.set(d+1);
        Map<String,String> vars=new HashMap<>();
        if(initialVars!=null) vars.putAll(initialVars);
        wakeAndSwipe(c,f);
        long t0=System.currentTimeMillis();
        int jumps=0;
        try{
            for(int i=0;i<f.steps.size();i++){
                Flow.Step s=f.steps.get(i); long st=System.currentTimeMillis();
                String label=f.name+" step "+(i+1)+"/"+f.steps.size()+" "+Flow.ACTIONS[Math.min(s.action,Flow.ACTIONS.length-1)];
                try{
                    if(!conditionMet(c,f,s,vars)){ Store.log(c,label+" — skipped (condition not met)"); continue; }
                    if(s.action==Flow.A_GOTO){
                        int target=parse(ex(c,f,vars,s.a1),0);
                        if(target<1||target>f.steps.size()){
                            Store.log(c,label+" — FAILED: jump target "+s.a1+" is not a step number 1–"+f.steps.size()); continue; }
                        if(++jumps>50){ Store.log(c,label+" — stopped: too many jumps (loop protection)"); break; }
                        Store.log(c,label+" — jumping to step "+target);
                        i=target-2; continue;
                    }
                    String r=runStep(c,f,s,vars);
                    Store.log(c,label+" — "+r+" ("+(System.currentTimeMillis()-st)+"ms)");
                    // UI steps failing mid-flow (wrong screen/label) must stop
                    // the flow, not barrel on typing into the wrong place.
                    if(s.action>=16&&isFailure(r)){
                        String msg="Step "+(i+1)+" failed: "+r;
                        Store.log(c,f.name+" STOPPED — "+msg);
                        notify(c,f.name+" stopped",msg);
                        main(()->Toast.makeText(c,msg,Toast.LENGTH_LONG).show());
                        break;
                    }
                }catch(StopFlow sf){ Store.log(c,f.name+" STOPPED — "+sf.getMessage()); break;
                }catch(Exception e){ Store.log(c,label+" — FAILED: "+e.getMessage()); }
            }
            Store.log(c,f.name+" done in "+(System.currentTimeMillis()-t0)+"ms."+Vars.snapshot(vars));
        }finally{ depth.set(d); Ui.resetKeyboard(); }
    }

    static String runStep(Context c,Flow f,Flow.Step s,Map<String,String> vars) throws Exception {
        String a1=ex(c,f,vars,s.a1), a2=ex(c,f,vars,s.a2);
        switch(s.action){
            case Flow.A_NOTIF: notify(c,a1.isEmpty()?f.name:a1,a2); return "Notification shown";
            case Flow.A_TOAST: main(()->Toast.makeText(c,a1,Toast.LENGTH_LONG).show()); return "Toast shown";
            case Flow.A_OPEN_APP: {
                Intent i=c.getPackageManager().getLaunchIntentForPackage(a1.trim());
                if(i==null) return "App not found: "+a1;
                return launch(c,i,s.a2.isEmpty()?a1:s.a2); }
            case Flow.A_URL: {
                String u=a1.trim(); if(!u.startsWith("http")) u="https://"+u;
                Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(u));
                return launch(c,i,u); }
            case Flow.A_VIBRATE: {
                Vibrator v=(Vibrator)c.getSystemService(Context.VIBRATOR_SERVICE);
                if(v!=null) v.vibrate(VibrationEffect.createWaveform(new long[]{0,250,120,250},-1));
                return "Vibrated"; }
            case Flow.A_FLASH: {
                CameraManager cm=(CameraManager)c.getSystemService(Context.CAMERA_SERVICE);
                String id=null; for(String x:cm.getCameraIdList()){
                    Boolean fl=cm.getCameraCharacteristics(x).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if(Boolean.TRUE.equals(fl)){id=x;break;} }
                if(id==null) return "No flashlight found";
                boolean want=a1.equals("on")||(a1.equals("toggle")&&!torchOn);
                cm.setTorchMode(id,want); torchOn=want; return "Flashlight "+(want?"on":"off"); }
            case Flow.A_DELAY: {
                long secs=Math.max(0,Math.min(3600,parse(a1,5)));
                Thread.sleep(secs*1000L); return "Waited "+secs+"s"; }
            case Flow.A_SETVAR: {
                String name=a1.trim().toUpperCase(Locale.US).replace("%","");
                vars.put(name,a2); return "Set %"+name; }
            case Flow.A_CLIP: {
                final String text=a1;
                main(()->{ ClipboardManager cm=(ClipboardManager)c.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("Karakuri",text)); });
                return "Copied to clipboard"; }
            case Flow.A_VOLUME: {
                AudioManager am=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
                int stream=a1.equals("ring")?AudioManager.STREAM_RING
                    :a1.equals("notification")?AudioManager.STREAM_NOTIFICATION
                    :a1.equals("alarm")?AudioManager.STREAM_ALARM:AudioManager.STREAM_MUSIC;
                int max=am.getStreamMaxVolume(stream);
                int vol=Math.round(max*Math.max(0,Math.min(100,parse(a2,50)))/100f);
                am.setStreamVolume(stream,vol,0); return a1+" volume "+a2+"%"; }
            case Flow.A_TTS: {
                main(()->{ if(tts==null) tts=new TextToSpeech(c.getApplicationContext(),st->{ ttsReady=(st==TextToSpeech.SUCCESS);
                        if(ttsReady) tts.speak(a1,TextToSpeech.QUEUE_ADD,null,"karakuri"); });
                    else if(ttsReady) tts.speak(a1,TextToSpeech.QUEUE_ADD,null,"karakuri"); });
                return "Speaking"; }
            case Flow.A_DND: {
                NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
                if(!nm.isNotificationPolicyAccessGranted())
                    return "DND needs policy access — grant Karakuri in Settings > Do Not Disturb access";
                nm.setInterruptionFilter(a1.equals("on")?NotificationManager.INTERRUPTION_FILTER_NONE
                    :NotificationManager.INTERRUPTION_FILTER_ALL);
                return "Do Not Disturb "+a1; }
            case Flow.A_RUNFLOW: {
                for(Flow o:Store.flows(c)) if(o.id.equals(s.a1)||o.name.equalsIgnoreCase(a1.trim())){
                    runSync(c,o); return "Ran flow "+o.name; }
                return "Flow not found: "+a1; }
            case Flow.A_SHELL: {
                java.lang.Process pr=new ProcessBuilder("sh","-c",a1).redirectErrorStream(true).start();
                String out=readAll(pr.getInputStream(),4000);
                if(!pr.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)){
                    pr.destroyForcibly(); return "Shell timed out after 60s — killed"; }
                out=out.trim(); if(out.isEmpty()) out="(no output, exit "+pr.exitValue()+")";
                if(!s.a3.trim().isEmpty()) vars.put(s.a3.trim().toUpperCase(Locale.US).replace("%",""),out);
                else notify(c,f.name,out);
                return "Shell exit "+pr.exitValue()+(s.a3.trim().isEmpty()?"":" → %"+s.a3.trim().toUpperCase(Locale.US)); }
            case Flow.A_TERMUX: {
                try{ Intent i=new Intent("com.termux.RUN_COMMAND");
                    i.setClassName("com.termux","com.termux.app.RunCommandService");
                    i.putExtra("com.termux.RUN_COMMAND_PATH",a1.trim());
                    String args=a2.trim();
                    if(!args.isEmpty()){
                        // "-c <rest>" keeps the rest as ONE argument, so shell
                        // one-liners with spaces/pipes/redirects work.
                        if(args.startsWith("-c ")) i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS",
                            new String[]{"-c",args.substring(3)});
                        else i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS",args.split("\\s+")); }
                    i.putExtra("com.termux.RUN_COMMAND_BACKGROUND",true);
                    i.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION",0);
                    c.startService(i); return "Sent to Termux";
                }catch(Exception e){
                    notify(c,"Termux refused the command","In Termux, add allow-external-apps=true to ~/.termux/termux.properties, then restart Termux.");
                    return "Termux refused — needs allow-external-apps=true"; } }
            case Flow.A_HTTP: {
                boolean post=a2.toUpperCase(Locale.US).startsWith("POST");
                String body=post?a2.substring(4).trim():"";
                HttpURLConnection conn=(HttpURLConnection)new URL(a1.trim()).openConnection();
                conn.setRequestMethod(post?"POST":"GET");
                conn.setConnectTimeout(10000); conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent","Karakuri");
                if(post){ conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type","text/plain; charset=utf-8");
                    try(OutputStream os=conn.getOutputStream()){ os.write(body.getBytes("UTF-8")); } }
                int code=conn.getResponseCode();
                InputStream in=code>=400?conn.getErrorStream():conn.getInputStream();
                String resp=in==null?"":readAll(in,4000).trim();
                String val=code>=400?("ERROR "+code+" "+resp):resp;
                if(!s.a3.trim().isEmpty()) vars.put(s.a3.trim().toUpperCase(Locale.US).replace("%",""),val);
                else notify(c,f.name,"HTTP "+code+" "+a1+"\n"+resp);
                return "HTTP "+code+(s.a3.trim().isEmpty()?"":" → %"+s.a3.trim().toUpperCase(Locale.US)); }

            // ---- 3.0 Accessibility UI automation ----
            case Flow.A_WAIT_APP: {
                if(Ui.svc()==null) return Ui.notBoundMsg(c);
                boolean ok=Ui.waitForApp(a1.trim(),parse(a2,15));
                if(!s.a3.trim().isEmpty()) vars.put(s.a3.trim().toUpperCase(Locale.US).replace("%",""),ok?"yes":"no");
                return ok?"App is in front: "+a1:"Timed out waiting for app "+a1; }
            case Flow.A_WAIT_TEXT: {
                if(Ui.svc()==null) return Ui.notBoundMsg(c);
                String mode=s.a3.trim().isEmpty()?"any":s.a3.trim();
                // a3 doubles as mode here only if it names one; variable is FOUND.
                // Trailing "?" = optional probe (3.3): sets %FOUND, never stops
                // the flow — branch with a conditional Jump step after it.
                boolean optional=mode.endsWith("?");
                if(optional) mode=mode.substring(0,mode.length()-1);
                boolean isMode=mode.equals("text")||mode.equals("desc")||mode.equals("id")||mode.equals("any");
                String found=Ui.waitFor(a1,isMode?mode:"any",parse(a2,15));
                vars.put("FOUND",found==null?"no":"yes");
                if(found!=null) vars.put("FOUND_TEXT",found);
                if(!isMode&&!s.a3.trim().isEmpty())
                    vars.put(s.a3.trim().toUpperCase(Locale.US).replace("%",""),found==null?"no":"yes");
                if(found==null&&optional) return "Not on screen yet (optional check): \""+a1+"\" — %FOUND=no";
                return found==null?"Timed out waiting for \""+a1+"\"."+Ui.candidates():"Found \""+found+"\""+(Ui.lastMatchNote.isEmpty()?"":" ("+Ui.lastMatchNote+")"); }
            case Flow.A_TAP_TEXT: return Ui.tap(c,a1,"text",false);
            case Flow.A_TAP_DESC: return Ui.tap(c,a1,"desc",false);
            case Flow.A_TAP_ID: return Ui.tap(c,a1,"id",false);
            case Flow.A_LONG_TAP: {
                String mode=a2.trim().isEmpty()?"any":a2.trim();
                return Ui.tap(c,a1,mode,true); }
            case Flow.A_TAP_XY: {
                if(Ui.svc()==null) return Ui.notBoundMsg(c);
                int[] xy=Match.parseXY(a1);
                if(xy==null) return "Tap position must look like 50,75 (percent across,down)";
                return Ui.tapXY(c,xy[0],xy[1])?"Tapped at "+xy[0]+"%,"+xy[1]+"%":"Tap gesture was cancelled"; }
            case Flow.A_TYPE: {
                String mode="any", query=a2.trim();
                if(query.startsWith("id:")){ mode="id"; query=query.substring(3); }
                else if(query.startsWith("desc:")){ mode="desc"; query=query.substring(5); }
                else if(query.startsWith("text:")){ mode="text"; query=query.substring(5); }
                // Pass raw (unexpanded) text so a blank-target %MSG step
                // is recognised as a message step, never search-typed.
                return Ui.typeText(c,a1,query,mode,s.a1); }
            case Flow.A_CLEAR: {
                String mode="any", query=a1.trim();
                if(query.startsWith("id:")){ mode="id"; query=query.substring(3); }
                else if(query.startsWith("desc:")){ mode="desc"; query=query.substring(5); }
                else if(query.startsWith("text:")){ mode="text"; query=query.substring(5); }
                return Ui.clearField(c,query,mode); }
            case Flow.A_SCROLL: return Ui.scroll(c,!a1.trim().equalsIgnoreCase("up"));
            case Flow.A_SWIPE: {
                if(Ui.svc()==null) return Ui.notBoundMsg(c);
                String d=a1.trim().toLowerCase(Locale.US);
                boolean ok;
                if(d.equals("up")) ok=Ui.swipe(c,50,75,50,30);
                else if(d.equals("down")) ok=Ui.swipe(c,50,30,50,75);
                else if(d.equals("left")) ok=Ui.swipe(c,80,50,20,50);
                else if(d.equals("right")) ok=Ui.swipe(c,20,50,80,50);
                else { String[] p=d.split(",");
                    if(p.length!=4) return "Swipe must be up/down/left/right or x1,y1,x2,y2 percents";
                    ok=Ui.swipe(c,parse(p[0],50),parse(p[1],50),parse(p[2],50),parse(p[3],50)); }
                return ok?"Swiped "+a1:"Swipe was cancelled"; }
            case Flow.A_GLOBAL: return Ui.global(c,a1);
            case Flow.A_KEY: return Ui.key(c,a1);
            case Flow.A_OPEN_CHAT: {
                String r=Ui.openConversation(c,a1.trim());
                vars.put("CHAT",r.startsWith("Verified")?"verified":"failed");
                return r; }
            case Flow.A_VERIFY_CHAT: {
                // a2 = already-typed text to clear out if this is the
                // wrong chat (template passes %MSG, expanded above).
                String r=Ui.verifyConversation(c,a1.trim(),a2);
                vars.put("CHAT",r.startsWith("Verified")?"verified":"failed");
                return r; }
            case Flow.A_READ_TEXT: {
                if(Ui.svc()==null) return Ui.notBoundMsg(c);
                String mode=a2.trim().isEmpty()?"any":a2.trim();
                String val=Ui.readText(a1,mode);
                String var=s.a3.trim().isEmpty()?"READ":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                vars.put(var,val==null?"":val);
                return val==null?"Couldn't find \""+a1+"\" — %"+var+" set empty":"Read %"+var+" = "+val; }
            case Flow.A_WAIT_NOTIF: {
                if(!KarakuriNotificationListener.isEnabled(c))
                    return "Notification access is OFF — grant Karakuri in Settings > Notifications > Notification access (see Dev tools)";
                long since=System.currentTimeMillis()-5000;
                int timeout=Math.max(1,Math.min(3600,parse(a2,120)));
                long end=System.currentTimeMillis()+timeout*1000L;
                NotifStore.Entry e=null;
                while(System.currentTimeMillis()<end){
                    e=NotifStore.findSince(a1,since);
                    if(e!=null) break;
                    Thread.sleep(500);
                }
                if(e==null){ vars.put("FOUND","no");
                    return "Timed out ("+timeout+"s) waiting for a notification matching \""+a1+"\""; }
                vars.put("FOUND","yes"); vars.put("NOTIF_APP",e.pkg);
                vars.put("NOTIF_TITLE",e.title); vars.put("NOTIF_TEXT",e.text);
                if(!s.a3.trim().isEmpty())
                    vars.put(s.a3.trim().toUpperCase(Locale.US).replace("%",""),e.text);
                return "Notification from "+e.pkg+": "+e.title+" — "+e.text; }
            // ---- 3.0 Settings actions ----
            case Flow.A_SETTINGS_TOGGLE: return settingsToggle(c,a1.trim().toLowerCase(Locale.US),a2.trim().toLowerCase(Locale.US));
            case Flow.A_BRIGHTNESS: {
                if(!android.provider.Settings.System.canWrite(c)){
                    openSettingsPage(c,"write");
                    return "Brightness needs \"Modify system settings\" — grant Karakuri on the screen that opened, then re-run"; }
                try{
                    if(a1.trim().equalsIgnoreCase("auto")){
                        android.provider.Settings.System.putInt(c.getContentResolver(),
                            android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE,
                            android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
                        return "Brightness: auto"; }
                    int pct=Math.max(1,Math.min(100,parse(a1,50)));
                    android.provider.Settings.System.putInt(c.getContentResolver(),
                        android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE,
                        android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    android.provider.Settings.System.putInt(c.getContentResolver(),
                        android.provider.Settings.System.SCREEN_BRIGHTNESS,Math.round(255*pct/100f));
                    return "Brightness "+pct+"%";
                }catch(Exception e){ return "Brightness failed: "+e.getMessage(); } }
            case Flow.A_SCREEN_TIMEOUT: {
                if(!android.provider.Settings.System.canWrite(c)){
                    openSettingsPage(c,"write");
                    return "Screen timeout needs \"Modify system settings\" — grant Karakuri on the screen that opened, then re-run"; }
                int secs=Math.max(15,Math.min(1800,parse(a1,60)));
                android.provider.Settings.System.putInt(c.getContentResolver(),
                    android.provider.Settings.System.SCREEN_OFF_TIMEOUT,secs*1000);
                return "Screen timeout "+secs+"s"; }
            case Flow.A_OPEN_SETTINGS: return openSettingsPage(c,a1.trim().toLowerCase(Locale.US));
            // ---- 4.0 vast abilities pack ----
            case Flow.A_RANDOM: {
                String var=s.a3.trim().isEmpty()?"RAND":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                String spec=a1.trim(); String out;
                if(spec.contains(",")){ String[] opts=spec.split(",");
                    out=opts[new Random().nextInt(opts.length)].trim(); }
                else { String[] p=spec.split("-"); int lo=1,hi=100;
                    try{ if(p.length>=2){ lo=Integer.parseInt(p[0].trim()); hi=Integer.parseInt(p[1].trim()); }
                         else if(!spec.isEmpty()) hi=Integer.parseInt(spec); }catch(Exception e){}
                    if(hi<lo){ int t=lo; lo=hi; hi=t; }
                    out=String.valueOf(lo+new Random().nextInt(hi-lo+1)); }
                vars.put(var,out); return "Random %"+var+" = "+out; }
            case Flow.A_MATH: {
                String var=s.a3.trim().isEmpty()?"RESULT":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                try{ double r=evalMath(a1);
                    String out=(r==Math.floor(r)&&!Double.isInfinite(r))?String.valueOf((long)r)
                        :String.valueOf(Math.round(r*10000)/10000.0);
                    vars.put(var,out); return a1+" = "+out+" → %"+var;
                }catch(Exception e){ vars.put(var,"ERROR"); return "Math failed for \""+a1+"\": "+e.getMessage(); } }
            case Flow.A_TEXT: {
                String var=s.a3.trim().isEmpty()?"TEXT":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                String op=a2.trim().toLowerCase(Locale.US); String out=a1;
                if(op.equals("upper")) out=a1.toUpperCase(Locale.US);
                else if(op.equals("lower")) out=a1.toLowerCase(Locale.US);
                else if(op.equals("reverse")) out=new StringBuilder(a1).reverse().toString();
                else if(op.equals("length")) out=String.valueOf(a1.length());
                else if(op.equals("trim")) out=a1.trim();
                else if(op.startsWith("replace:")){ String[] p=op.substring(8).split(">",2);
                    if(p.length==2) out=a1.replace(p[0],p[1]); }
                else if(op.startsWith("first:")) { int n=parse(op.substring(6),10);
                    out=a1.substring(0,Math.min(n,a1.length())); }
                vars.put(var,out); return "Text "+op+" → %"+var+" = "+out; }
            case Flow.A_DEVICE_INFO: {
                String var=s.a3.trim().isEmpty()?"INFO":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                String what=a1.trim().toLowerCase(Locale.US); String out="";
                if(what.equals("storage")){ android.os.StatFs sf=new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
                    out=String.valueOf(sf.getAvailableBytes()/1073741824L); }
                else if(what.equals("ram")){ android.app.ActivityManager.MemoryInfo mi=new android.app.ActivityManager.MemoryInfo();
                    ((ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mi);
                    out=String.valueOf(mi.availMem/1048576L); }
                else if(what.equals("ip")){ try{ java.util.Enumeration<java.net.NetworkInterface> en=java.net.NetworkInterface.getNetworkInterfaces();
                    while(en.hasMoreElements()){ java.util.Enumeration<java.net.InetAddress> ad=en.nextElement().getInetAddresses();
                        while(ad.hasMoreElements()){ java.net.InetAddress ia=ad.nextElement();
                            if(!ia.isLoopbackAddress()&&ia instanceof java.net.Inet4Address) out=ia.getHostAddress(); } }
                    }catch(Exception e){} }
                else if(what.equals("wifi")){ try{ android.net.wifi.WifiManager wm=(android.net.wifi.WifiManager)
                    c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    out=wm.getConnectionInfo().getSSID().replace("\"",""); }catch(Exception e){ out=""; } }
                else if(what.equals("battery temp")||what.equals("temp")){
                    Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                    out=b==null?"":String.valueOf(b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0)/10); }
                else out=android.os.Build.MODEL+" Android "+android.os.Build.VERSION.RELEASE;
                vars.put(var,out); return "Device info "+what+" → %"+var+" = "+out; }
            case Flow.A_MEDIA: {
                AudioManager am=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
                int code=android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
                String w=a1.trim().toLowerCase(Locale.US);
                if(w.equals("play")) code=android.view.KeyEvent.KEYCODE_MEDIA_PLAY;
                else if(w.equals("pause")) code=android.view.KeyEvent.KEYCODE_MEDIA_PAUSE;
                else if(w.equals("next")) code=android.view.KeyEvent.KEYCODE_MEDIA_NEXT;
                else if(w.equals("previous")||w.equals("prev")) code=android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS;
                else if(w.equals("stop")) code=android.view.KeyEvent.KEYCODE_MEDIA_STOP;
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,code));
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,code));
                return "Media: "+w; }
            case Flow.A_RINGER: {
                AudioManager am=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
                String w=a1.trim().toLowerCase(Locale.US);
                try{ am.setRingerMode(w.equals("silent")?AudioManager.RINGER_MODE_SILENT
                    :w.equals("vibrate")?AudioManager.RINGER_MODE_VIBRATE:AudioManager.RINGER_MODE_NORMAL);
                    return "Ringer mode: "+w;
                }catch(Exception e){ return "Ringer mode refused — Do Not Disturb access may be needed (Dev tools setup)"; } }
            case Flow.A_BEEP: {
                int times=Math.max(1,Math.min(10,parse(a1,1)));
                android.media.ToneGenerator tg=new android.media.ToneGenerator(AudioManager.STREAM_NOTIFICATION,90);
                for(int i=0;i<times;i++){ tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP,250); Thread.sleep(400); }
                tg.release(); return "Beeped "+times+"x"; }
            case Flow.A_ALARM: {
                String[] p=a1.trim().split(":"); int hh=parse(p.length>0?p[0]:"8",8), mm=parse(p.length>1?p[1]:"0",0);
                Intent i=new Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
                    .putExtra(android.provider.AlarmClock.EXTRA_HOUR,hh)
                    .putExtra(android.provider.AlarmClock.EXTRA_MINUTES,mm)
                    .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE,a2)
                    .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI,true);
                return launch(c,i,"alarm "+a1); }
            case Flow.A_TIMER: {
                Intent i=new Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                    .putExtra(android.provider.AlarmClock.EXTRA_LENGTH,Math.max(1,parse(a1,60)))
                    .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE,a2)
                    .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI,true);
                return launch(c,i,"timer "+a1+"s"); }
            case Flow.A_CALENDAR: {
                long begin=System.currentTimeMillis()+3600000L;
                Intent i=new Intent(Intent.ACTION_INSERT)
                    .setData(android.provider.CalendarContract.Events.CONTENT_URI)
                    .putExtra(android.provider.CalendarContract.Events.TITLE,a1)
                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME,begin)
                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME,begin+3600000L)
                    .putExtra(android.provider.CalendarContract.Events.DESCRIPTION,a2);
                return launch(c,i,"calendar event"); }
            case Flow.A_MAPS: {
                String q=a1.trim();
                Uri u=q.startsWith("geo:")||q.startsWith("http")?Uri.parse(q)
                    :Uri.parse("geo:0,0?q="+Uri.encode(q));
                return launch(c,new Intent(Intent.ACTION_VIEW,u),"Maps: "+q); }
            case Flow.A_CAMERA:
                return launch(c,new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),"camera");
            case Flow.A_SHARE: {
                Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT,a1).putExtra(Intent.EXTRA_SUBJECT,a2);
                return launch(c,Intent.createChooser(i,"Share via"),"share sheet"); }
            case Flow.A_EMAIL: {
                Intent i=new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+a1.trim()))
                    .putExtra(Intent.EXTRA_SUBJECT,a2)
                    .putExtra(Intent.EXTRA_TEXT,ex(c,f,vars,s.a3));
                return launch(c,i,"email to "+a1); }
            case Flow.A_SMS: {
                if(c.checkSelfPermission(android.Manifest.permission.SEND_SMS)
                        !=android.content.pm.PackageManager.PERMISSION_GRANTED){
                    Intent i=new Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:"+a1.trim()))
                        .putExtra("sms_body",a2);
                    return launch(c,i,"SMS composer (grant SMS permission in Settings > Apps > Karakuri for silent send)"); }
                android.telephony.SmsManager.getDefault().sendTextMessage(a1.trim(),null,a2,null,null);
                return "SMS sent to "+a1; }
            case Flow.A_CALL: {
                boolean direct=c.checkSelfPermission(android.Manifest.permission.CALL_PHONE)
                    ==android.content.pm.PackageManager.PERMISSION_GRANTED;
                Intent i=new Intent(direct?Intent.ACTION_CALL:Intent.ACTION_DIAL,
                    Uri.parse("tel:"+a1.trim()));
                return launch(c,i,(direct?"calling ":"dialer for ")+a1); }
            case Flow.A_FILE_WRITE: {
                java.io.File dir=new java.io.File(c.getExternalFilesDir(null),"Karakuri");
                dir.mkdirs();
                String name=a1.trim().replaceAll("[^A-Za-z0-9._-]","_");
                if(name.isEmpty()||name.replace(".","").isEmpty()) name="notes.txt";
                java.io.File file=new java.io.File(dir,name);
                boolean append=a2.startsWith("+");
                String text=append?a2.substring(1):a2;
                try(java.io.FileWriter w=new java.io.FileWriter(file,append)){
                    w.write(text+(append?"\n":"")); }
                return (append?"Appended to ":"Wrote ")+file.getAbsolutePath(); }
            case Flow.A_FILE_READ: {
                String var=s.a3.trim().isEmpty()?"FILE":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                String rname=a1.trim().replaceAll("[^A-Za-z0-9._-]","_");
                if(rname.replace(".","").isEmpty()) rname="notes.txt";
                java.io.File file=new java.io.File(new java.io.File(c.getExternalFilesDir(null),"Karakuri"),rname);
                if(!file.exists()){ vars.put(var,""); return "File not found: "+file.getAbsolutePath(); }
                StringBuilder sb=new StringBuilder();
                try(java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader(file))){
                    String l; while((l=r.readLine())!=null&&sb.length()<8000) sb.append(l).append("\n"); }
                vars.put(var,sb.toString().trim());
                return "Read "+file.getName()+" ("+sb.length()+" chars) → %"+var; }
            case Flow.A_LOCATION: {
                String var=s.a3.trim().isEmpty()?"LOC":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                if(c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                        !=android.content.pm.PackageManager.PERMISSION_GRANTED
                    &&c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                        !=android.content.pm.PackageManager.PERMISSION_GRANTED){
                    vars.put(var,""); return "Location permission not granted — Settings > Apps > Karakuri > Permissions > Location"; }
                android.location.LocationManager lm=(android.location.LocationManager)
                    c.getSystemService(Context.LOCATION_SERVICE);
                android.location.Location best=null;
                for(String prov:lm.getProviders(true)){
                    try{ android.location.Location l=lm.getLastKnownLocation(prov);
                        if(l!=null&&(best==null||l.getTime()>best.getTime())) best=l; }catch(Exception e){} }
                if(best==null){ vars.put(var,""); return "No location fix yet — open Maps once, then re-run"; }
                String out=best.getLatitude()+","+best.getLongitude();
                vars.put(var,out); vars.put("LAT",String.valueOf(best.getLatitude()));
                vars.put("LON",String.valueOf(best.getLongitude()));
                return "Location → %"+var+" = "+out; }
            case Flow.A_PING: {
                String var=s.a3.trim().isEmpty()?"PING":s.a3.trim().toUpperCase(Locale.US).replace("%","");
                String host=a1.trim().replaceFirst("^https?://","").split("/")[0].split(":")[0];
                long t=System.currentTimeMillis(); boolean ok=false;
                try{ ok=java.net.InetAddress.getByName(host).isReachable(4000); }catch(Exception e){}
                if(!ok){ try{ java.net.Socket so=new java.net.Socket();
                    so.connect(new java.net.InetSocketAddress(host,443),4000); so.close(); ok=true;
                    }catch(Exception e){} }
                String out=ok?String.valueOf(System.currentTimeMillis()-t):"offline";
                vars.put(var,out);
                return "Ping "+host+": "+(ok?out+"ms":"unreachable")+" → %"+var; }
            case Flow.A_LOCK: {
                KarakuriAccessibilityService svc=KarakuriAccessibilityService.instance;
                if(svc==null) return "Accessibility is OFF — lock screen needs it (Dev tools setup)";
                boolean ok=svc.performGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
                return ok?"Screen locked":"Lock refused by Android"; }
            case Flow.A_SCREENSHOT: {
                KarakuriAccessibilityService svc=KarakuriAccessibilityService.instance;
                if(svc==null) return "Accessibility is OFF — screenshot needs it (Dev tools setup)";
                boolean ok=svc.performGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT);
                return ok?"Screenshot taken":"Screenshot refused by Android"; }
            case Flow.A_STOP:
                throw new StopFlow(a1.isEmpty()?"Stopped by step":a1);
            case Flow.A_INTENT: {
                Intent i=new Intent(a1.trim());
                if(!a2.trim().isEmpty()) i.setData(Uri.parse(a2.trim()));
                if(!s.a3.trim().isEmpty()) for(String kv:s.a3.split(";")){
                    String[] p=kv.split("=",2);
                    if(p.length==2) i.putExtra(p[0].trim(),ex(c,f,vars,p[1].trim())); }
                return launch(c,i,"intent "+a1); }
            case Flow.A_APP_INFO: {
                Intent i=new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:"+a1.trim()));
                return launch(c,i,"app info "+a1); }
            case Flow.A_PANEL: {
                String w=a1.trim().toLowerCase(Locale.US); String act;
                if(w.equals("wifi")) act=android.provider.Settings.Panel.ACTION_WIFI;
                else if(w.equals("nfc")) act=android.provider.Settings.Panel.ACTION_NFC;
                else if(w.equals("volume")) act=android.provider.Settings.Panel.ACTION_VOLUME;
                else if(w.equals("internet")) act=android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY;
                else act=android.provider.Settings.ACTION_SETTINGS;
                return launch(c,new Intent(act),w+" panel"); }
            case Flow.A_WALLPAPER: {
                HttpURLConnection conn=(HttpURLConnection)new URL(a1.trim()).openConnection();
                conn.setConnectTimeout(10000); conn.setReadTimeout(15000);
                try(java.io.InputStream in=conn.getInputStream()){
                    android.app.WallpaperManager.getInstance(c).setStream(in); }
                return "Wallpaper set from "+a1; }
            case Flow.A_CONTACT: {
                String[] p=a1.split(",",2);
                Intent i=new Intent(Intent.ACTION_INSERT)
                    .setType(android.provider.ContactsContract.Contacts.CONTENT_TYPE)
                    .putExtra(android.provider.ContactsContract.Intents.Insert.NAME,p[0].trim());
                if(p.length>1) i.putExtra(android.provider.ContactsContract.Intents.Insert.PHONE,p[1].trim());
                return launch(c,i,"add contact"); }
        }
        return "Done";
    }

    /** Settings toggles — honest about Android restrictions:
     *  Wi-Fi can't be toggled silently since Android 10 (panel instead),
     *  airplane mode needs system/shell (settings page instead),
     *  Bluetooth works with the nearby-devices permission,
     *  rotation needs Modify-system-settings. */
    static String settingsToggle(Context c,String what,String state){
        boolean on=state.equals("on");
        try{
            if(what.equals("wifi")){
                Intent i=new Intent(android.provider.Settings.Panel.ACTION_WIFI);
                return launch(c,i,"Wi-Fi panel")+" — Android doesn't let apps flip Wi-Fi silently; tap it in the panel";
            }
            if(what.equals("bluetooth")){
                android.bluetooth.BluetoothAdapter bt=
                    ((android.bluetooth.BluetoothManager)c.getSystemService(Context.BLUETOOTH_SERVICE)).getAdapter();
                if(bt==null) return "No Bluetooth on this device";
                boolean want=state.equals("toggle")?!bt.isEnabled():on;
                boolean ok=want?bt.enable():bt.disable();
                return ok?("Bluetooth "+(want?"on":"off"))
                    :"Bluetooth change refused — grant Karakuri the Nearby devices permission (Dev tools) and try again";
            }
            if(what.equals("airplane")||what.equals("airplane mode")){
                String r=openSettingsPage(c,"airplane");
                return r+" — Android only lets the system flip Airplane mode; tap it there";
            }
            if(what.equals("rotation")){
                if(!android.provider.Settings.System.canWrite(c)){
                    openSettingsPage(c,"write");
                    return "Rotation lock needs \"Modify system settings\" — grant Karakuri on the screen that opened, then re-run"; }
                int cur=android.provider.Settings.System.getInt(c.getContentResolver(),
                    android.provider.Settings.System.ACCELEROMETER_ROTATION,1);
                int want=state.equals("toggle")?(cur==1?0:1):(on?1:0);
                android.provider.Settings.System.putInt(c.getContentResolver(),
                    android.provider.Settings.System.ACCELEROMETER_ROTATION,want);
                return "Auto-rotate "+(want==1?"on":"off (locked)");
            }
            return "Unknown setting \""+what+"\" (use wifi / bluetooth / airplane / rotation)";
        }catch(SecurityException e){
            return "Permission refused for "+what+" — see Dev tools setup";
        }catch(Exception e){ return "Settings toggle failed: "+e.getMessage(); }
    }
    static String openSettingsPage(Context c,String page){
        String action;
        if(page.equals("wifi")) action=android.provider.Settings.ACTION_WIFI_SETTINGS;
        else if(page.equals("bluetooth")) action=android.provider.Settings.ACTION_BLUETOOTH_SETTINGS;
        else if(page.equals("airplane")) action=android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS;
        else if(page.equals("accessibility")) action=android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS;
        else if(page.equals("notification access")||page.equals("notifications"))
            action="android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS";
        else if(page.equals("battery")) action=android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS;
        else if(page.equals("display")) action=android.provider.Settings.ACTION_DISPLAY_SETTINGS;
        else if(page.equals("sound")) action=android.provider.Settings.ACTION_SOUND_SETTINGS;
        else if(page.equals("apps")) action=android.provider.Settings.ACTION_APPLICATION_SETTINGS;
        else if(page.equals("write")){
            Intent i=new Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:"+c.getPackageName()));
            return launch(c,i,"Modify system settings"); }
        else action=android.provider.Settings.ACTION_SETTINGS;
        return launch(c,new Intent(action),"Settings ("+page+")");
    }
    static String readAll(InputStream in,int cap) throws Exception {
        BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"));
        StringBuilder sb=new StringBuilder(); String line;
        while((line=r.readLine())!=null && sb.length()<cap) sb.append(line).append("\n");
        return sb.toString();
    }
}
