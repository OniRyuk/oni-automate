package com.oniryuk.automate;
import org.json.*;
import java.io.*; import java.net.*; import java.util.*;
public class Community {
    public static final String REPO="OniRyuk/oni-automate-community";
    static final String[] BAD={"rm -rf","rm -fr","curl|sh","curl | sh","wget|sh","| sh","|sh","chmod","pm uninstall","pm disable","settings put","/data/data","su -c","sudo","mkfs","dd if=","reboot","factory reset","keylog","phishing"};
    /** Actions never allowed in community flows: code execution, network
     *  calls to arbitrary URLs (tracking/exfil), flow chaining, and ALL
     *  3.0 UI/accessibility/notification/settings steps (16+) — a shared
     *  flow must never tap, type, read the screen/notifications, or flip
     *  settings on someone else's phone. */
    static boolean blockedAction(int a){
        if(a<0||a>=Flow.ACTIONS.length) return true;
        if(a>=38){ // 4.0: only harmless new actions may be shared
            return !(a==Flow.A_RANDOM||a==Flow.A_MATH||a==Flow.A_TEXT||a==Flow.A_BEEP
                ||a==Flow.A_MEDIA||a==Flow.A_RINGER||a==Flow.A_ALARM||a==Flow.A_TIMER
                ||a==Flow.A_MAPS||a==Flow.A_STOP); }
        return a==Flow.A_SHELL||a==Flow.A_TERMUX||a==Flow.A_HTTP||a==Flow.A_RUNFLOW||a>=16;
    }
    /** Triggers never allowed in community flows: notification-reading and
     *  the 3.0 settings/unlock triggers. */
    static boolean blockedTrigger(int t){ return t<0||t>=11||t>=Flow.TRIGGERS.length; }
    /** Returns plain-English reason if unsafe, else null. Checked per step. */
    public static String unsafeReason(Flow f){
        if(blockedTrigger(f.trigger))
            return "Blocked: \""+Flow.TRIGGERS[Math.max(0,Math.min(f.trigger,Flow.TRIGGERS.length-1))]
                +"\" triggers can't be shared or imported from Community.";
        for(Flow.Step s:f.steps){
            if(blockedAction(s.action))
                return "Blocked: \""+Flow.ACTIONS[Math.max(0,Math.min(s.action,Flow.ACTIONS.length-1))]
                    +"\" steps can't be shared or imported from Community. Only safe actions are allowed there.";
            String all=(f.name+" "+s.a1+" "+s.a2+" "+s.a3+" "+s.condVal).toLowerCase(Locale.US);
            if(all.contains("password")||all.contains("passwd"))
                return "Blocked: this mentions a password. Never put passwords in shared flows.";
            for(String b:BAD) if(all.contains(b))
                return "Blocked: this contains a dangerous pattern (\""+b+"\"). Community is non-harmful only.";
            if(s.action==Flow.A_URL){ String u=s.a1.trim().toLowerCase(Locale.US);
                if(!u.startsWith("https://"))
                    return "Blocked: only https links are allowed in Community flows."; }
        }
        return null;
    }
    /** Flagged tier (maintainer, 2026-12-20): sensitive-but-allowed actions.
     *  Clipboard + open-app can chain into Termux (write command, open
     *  Termux, paste), and DND/volume/TTS/maps/alarm/ringer/media change
     *  device state or speak/announce on someone else's phone. Such flows
     *  are not blocked, but are auto-flagged on submission and held from
     *  the Community list until maintainer reviews them and confirms the
     *  feature is acceptable for what it claims to do (he marks the flow
     *  JSON "reviewed":true when approving). Personal flows unrestricted. */
    static boolean flaggedAction(int a){
        return a==Flow.A_CLIP||a==Flow.A_OPEN_APP||a==Flow.A_DND||a==Flow.A_VOLUME
            ||a==Flow.A_TTS||a==Flow.A_MAPS||a==Flow.A_ALARM||a==Flow.A_TIMER
            ||a==Flow.A_RINGER||a==Flow.A_MEDIA; }
    /** Plain-English flag reason if the flow uses flagged-tier actions, else null. */
    public static String flaggedReason(Flow f){
        java.util.LinkedHashSet<String> names=new java.util.LinkedHashSet<>();
        for(Flow.Step s:f.steps) if(flaggedAction(s.action))
            names.add(Flow.ACTIONS[Math.max(0,Math.min(s.action,Flow.ACTIONS.length-1))]);
        if(names.isEmpty()) return null;
        return "Flagged for review: uses sensitive actions ("+String.join(", ",names)
            +"). Clipboard + open-app can chain into other apps (e.g. Termux), so this "
            +"stays out of Community until the maintainer reviews it and confirms it does "
            +"only what it claims."; }
    public static class Item { public Flow flow; public String description="",author="unknown",category=""; public int downloads=0;
        /** flagged/reviewed as declared in the flow JSON. New submissions set
         *  flagged=true, reviewed=false; maintainer sets reviewed=true on approval.
         *  Legacy flows merged before the flagged tier have neither field:
         *  they were already reviewed to get merged, so they stay visible
         *  with a warning badge instead of vanishing. */
        public boolean flagged=false, reviewed=false;
        public boolean heldForReview(){ return flagged&&!reviewed; } }
    public static String httpGet(String url) throws Exception { return get(url); }
    static String get(String url) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setRequestProperty("User-Agent","Karakuri"); c.setConnectTimeout(10000); c.setReadTimeout(10000);
        BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"));
        StringBuilder sb=new StringBuilder(); String l; while((l=r.readLine())!=null){ sb.append(l); if(sb.length()>2000000) throw new java.io.IOException("response too large"); }
        return sb.toString(); }
    public static List<Item> fetch() throws Exception {
        JSONArray arr=new JSONArray(get("https://api.github.com/repos/"+REPO+"/contents/flows"));
        List<Item> out=new ArrayList<>();
        for(int i=0;i<arr.length();i++){ JSONObject e=arr.getJSONObject(i);
            String name=e.optString("name"); if(!name.endsWith(".json")) continue;
            String dl=e.getString("download_url");
            if(!dl.startsWith("https://raw.githubusercontent.com/")) continue;
            try{ JSONObject o=new JSONObject(get(dl));
                Item it=new Item(); it.flow=Flow.fromJson(o); it.flow.enabled=false;
                it.description=o.optString("description",""); it.author=o.optString("author","unknown"); it.category=o.optString("category","");
                it.downloads=o.optInt("downloads",0);
                it.flagged=o.optBoolean("flagged",false); it.reviewed=o.optBoolean("reviewed",false);
                out.add(it);
            }catch(Exception ex){} }
        Collections.sort(out,(a,b)->a.flow.name.compareToIgnoreCase(b.flow.name));
        return out; }
    /** New multi-step format; legacy action/a1/a2 mirror step 1 so older
     *  app versions can still import the first step. */
    public static String shareJson(Flow f,String description,String author){
        return shareJson(f,description,author,""); }
    public static String shareJson(Flow f,String description,String author,String category){
        try{ f.syncLegacy(); JSONObject o=new JSONObject();
            o.put("name",f.name); o.put("description",description); o.put("author",author); o.put("category",category);
            o.put("trigger",f.trigger); o.put("triggerVal",f.triggerVal);
            o.put("action",f.action); o.put("a1",f.a1); o.put("a2",f.a2);
            JSONArray arr=new JSONArray(); for(Flow.Step s:f.steps) arr.put(s.toJson());
            o.put("actions",arr); o.put("downloads",0);
            String flag=flaggedReason(f);
            if(flag!=null){ o.put("flagged",true); o.put("reviewed",false); o.put("flagReason",flag); }
            return o.toString(2); }catch(Exception e){ return "{}"; } }
    /** GitHub-side pause (maintainer, 2026-12-20): flagged submissions go to
     *  flows-pending/ in the community repo, never flows/. fetch() only
     *  reads flows/, so a flagged flow cannot appear in Community even if
     *  merged as-is. maintainer approves by moving it to flows/ and setting
     *  "reviewed":true in its JSON. See docs/community-review.md. */
    public static String submissionDir(Flow f){ return flaggedReason(f)!=null?"flows-pending":"flows"; }
    public static String submissionTitle(Flow f){
        return (flaggedReason(f)!=null?"FLAGGED - PENDING REVIEW: ":"")+"Karakuri community submission: "+f.name; }
    public static String fileName(String name){
        String s=name.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+","-").replaceAll("^-|-$","");
        return (s.isEmpty()?"flow":s)+".json"; }
}
