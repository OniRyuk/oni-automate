package com.oniryuk.automate;
import android.content.Context; import android.content.SharedPreferences;
import org.json.JSONArray; import java.text.SimpleDateFormat; import java.util.*;
public class Store {
    static SharedPreferences p(Context c){ return c.getSharedPreferences("oni",Context.MODE_PRIVATE); }
    public static synchronized List<Flow> flows(Context c){ List<Flow> l=new ArrayList<>();
        try{ JSONArray a=new JSONArray(p(c).getString("flows","[]"));
            for(int i=0;i<a.length();i++) l.add(Flow.fromJson(a.getJSONObject(i)));
        }catch(Exception e){}
        // 3.5 migration: blank Type targets in a saved message flow get
        // explicit desc:Search (contact name) / desc:Message (%MSG), so
        // Type never has to guess. Values preserved; persisted + logged
        // once (patched steps have non-blank targets, so no re-logging).
        boolean migrated=false;
        for(Flow f:l){
            int n=f.steps.size();
            int[] acts=new int[n]; String[] a1s=new String[n]; String[] a2s=new String[n];
            for(int i=0;i<n;i++){ Flow.Step s=f.steps.get(i);
                acts[i]=s.action; a1s[i]=s.a1; a2s[i]=s.a2; }
            String[] patched=Match.patchMessageTypeTargets(f.name,acts,a1s,a2s);
            if(patched!=null){
                for(int i=0;i<n;i++) f.steps.get(i).a2=patched[i];
                for(int i=0;i<n;i++) a2s[i]=patched[i];
                migrated=true;
                log(c,"Migrated \""+f.name+"\": Type steps now target Search/Message explicitly (contact + message values kept)");
            }
            // 3.6 migration: verified conversation navigation. Template-
            // like message flows are rebuilt around Open-conversation +
            // Verify steps (contact/message/reply suffix preserved);
            // hand-built ones get Verify steps inserted. Runs once —
            // migrated flows contain action 36/37, plan returns null.
            String[] a3s=new String[n]; int[] conds=new int[n]; String[] condVals=new String[n];
            for(int i=0;i<n;i++){ Flow.Step s=f.steps.get(i);
                a3s[i]=s.a3; conds[i]=s.cond; condVals[i]=s.condVal; }
            java.util.List<String> plan=Match.planMessageMigration(
                f.name,acts,a1s,a2s,a3s,conds,condVals);
            if(plan!=null){
                java.util.List<Flow.Step> steps=new ArrayList<>();
                for(String enc:plan){
                    String[] p=enc.split("\u0001",-1);
                    Flow.Step s=new Flow.Step();
                    s.action=Integer.parseInt(p[0]); s.a1=p[1]; s.a2=p[2]; s.a3=p[3];
                    s.cond=Integer.parseInt(p[4]); s.condVal=p[5];
                    steps.add(s);
                }
                f.steps=steps; f.syncLegacy(); migrated=true;
                log(c,"Migrated \""+f.name+"\" to verified conversation steps (3.6): "
                    +"opens only the right person's chat, verifies the header before "
                    +"typing and before sending — contact + message values kept");
            }
        }
        if(migrated) save(c,l);
        return l; }
    public static synchronized void save(Context c,List<Flow> l){ JSONArray a=new JSONArray();
        for(Flow f:l) a.put(f.toJson()); p(c).edit().putString("flows",a.toString()).apply(); }
    public static synchronized void upsert(Context c,Flow f){ List<Flow> l=flows(c); boolean found=false;
        for(int i=0;i<l.size();i++) if(l.get(i).id.equals(f.id)){l.set(i,f);found=true;}
        if(!found) l.add(f); save(c,l); }
    public static synchronized void delete(Context c,String id){ List<Flow> l=flows(c);
        l.removeIf(f->f.id.equals(id)); save(c,l); }
    public static synchronized void log(Context c,String msg){ try{
        JSONArray a=new JSONArray(p(c).getString("log","[]"));
        String t=new SimpleDateFormat("MMM d, h:mm a",Locale.US).format(new Date());
        JSONArray n=new JSONArray(); n.put(t+" — "+msg);
        for(int i=0;i<a.length()&&i<49;i++) n.put(a.getString(i));
        p(c).edit().putString("log",n.toString()).apply(); }catch(Exception e){} }
    public static List<String> logs(Context c){ List<String> l=new ArrayList<>();
        try{ JSONArray a=new JSONArray(p(c).getString("log","[]"));
            for(int i=0;i<a.length();i++) l.add(a.getString(i)); }catch(Exception e){} return l; }
    public static void clearLog(Context c){ p(c).edit().remove("log").apply(); }
    public static int enabledCount(Context c){ int n=0; for(Flow f:flows(c)) if(f.enabled)n++; return n; }
}
