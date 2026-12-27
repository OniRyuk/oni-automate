import com.oniryuk.automate.*;
import org.json.*;
public class Test {
    static int pass=0, fail=0;
    static void ck(String name, boolean ok){ if(ok)pass++; else {fail++; System.out.println("FAIL: "+name);} }
    static Flow flow(int action,String a1,String a2){
        Flow f=new Flow(); f.name="t"; f.steps.clear(); Flow.Step s=new Flow.Step(); s.action=action; s.a1=a1; s.a2=a2; f.steps.add(s); return f; }
    public static void main(String[] x) throws Exception {
        // Community safety gate: dangerous actions blocked
        int[] blocked={Flow.A_SHELL,Flow.A_TERMUX,Flow.A_HTTP,Flow.A_TAP_TEXT,Flow.A_TYPE,Flow.A_SMS,
            Flow.A_CALL,Flow.A_LOCATION,Flow.A_FILE_WRITE,Flow.A_FILE_READ,Flow.A_INTENT,
            Flow.A_LOCK,Flow.A_SCREENSHOT,Flow.A_WALLPAPER,Flow.A_EMAIL,Flow.A_SHARE};
        for(int a:blocked) ck("blocked action "+a, Community.unsafeReason(flow(a,"x",""))!=null);
        int[] allowed={Flow.A_NOTIF,Flow.A_TOAST,Flow.A_VIBRATE,Flow.A_FLASH,Flow.A_RANDOM,Flow.A_MATH,
            Flow.A_TEXT,Flow.A_BEEP,Flow.A_MEDIA,Flow.A_RINGER,Flow.A_ALARM,Flow.A_TIMER,Flow.A_MAPS,Flow.A_STOP};
        for(int a:allowed) ck("allowed action "+a, Community.unsafeReason(flow(a,"x",""))==null);
        // URL safety
        ck("https url ok", Community.unsafeReason(flow(Flow.A_URL,"https://example.com",""))==null);
        ck("javascript url blocked", Community.unsafeReason(flow(Flow.A_URL,"javascript:alert(1)",""))!=null);
        ck("file url blocked", Community.unsafeReason(flow(Flow.A_URL,"file:///etc/passwd",""))!=null);
        ck("intent url blocked", Community.unsafeReason(flow(Flow.A_URL,"intent://x",""))!=null);
        ck("data url blocked", Community.unsafeReason(flow(Flow.A_URL,"data:text/html,x",""))!=null);
        // password mention
        ck("password blocked", Community.unsafeReason(flow(Flow.A_NOTIF,"my password is x",""))!=null);
        // JSON roundtrip
        Flow f=flow(Flow.A_NOTIF,"hi %BATT%","there"); f.trigger=Flow.T_BATT_BELOW; f.triggerVal="20";
        Flow g=Flow.fromJson(new JSONObject(f.toJson().toString()));
        ck("roundtrip name", g.name.equals("t"));
        ck("roundtrip step", g.steps.size()==1&&g.steps.get(0).a1.equals("hi %BATT%"));
        ck("roundtrip trigger", g.trigger==Flow.T_BATT_BELOW&&g.triggerVal.equals("20"));
        // Malformed JSON resilience
        try{ Flow.fromJson(new JSONObject("{\"name\":123,\"steps\":\"nope\"}")); ck("malformed no crash",true); }
        catch(Exception e){ ck("malformed no crash: "+e,false); }
        try{ Flow.fromJson(new JSONObject("{}")); ck("empty json no crash",true); }
        catch(Exception e){ ck("empty json no crash: "+e,false); }
        // Huge / hostile step counts
        JSONObject big=new JSONObject(); big.put("name","big"); JSONArray st=new JSONArray();
        for(int i=0;i<5000;i++){ JSONObject s=new JSONObject(); s.put("action",Flow.A_NOTIF); s.put("a1","x"); st.put(s); }
        big.put("steps",st);
        Flow bf=Flow.fromJson(big);
        ck("5000 steps capped or handled ("+bf.steps.size()+")", bf.steps.size()<=200);
        // Unknown action id
        ck("unknown action 999 blocked in community", Community.unsafeReason(flow(999,"x",""))!=null);
        ck("negative action blocked", Community.unsafeReason(flow(-1,"x",""))!=null);
        // Header verification (wrong-recipient protection)
        ck("exact header verifies", Match.headerTier("Jane Marie Doe-Smith","Jane Marie Doe-Smith, Thread details")>=4);
        ck("wrong person rejected", Match.headerTier("Jane Marie Doe-Smith","Jane Smith, Thread details")<4);
        ck("first name only rejected", Match.headerTier("Jane Marie Doe-Smith","Jane, Thread details")<4);
        ck("group rejected", Match.headerTier("Jane Marie Doe-Smith","Jane, Rachel")<4);
        ck("lookalike rejected", Match.headerTier("Jane Marie Doe-Smith","Janet Marie Doe-Smith, Thread details")<4);
        ck("truncated verifies", Match.headerTier("Jane Marie D…, Thread details","Jane Marie Doe-Smith")>=3);
        // shareJson contains no enabled=true
        String sj=Community.shareJson(flow(Flow.A_NOTIF,"hi",""),"d","me","Other");
        ck("share json parses", new JSONObject(sj).optString("name").equals("t"));
        // Flagged tier: sensitive-but-allowed, not blocked
        int[] flagged={Flow.A_CLIP,Flow.A_OPEN_APP,Flow.A_DND,Flow.A_VOLUME,Flow.A_TTS,
            Flow.A_MAPS,Flow.A_ALARM,Flow.A_TIMER,Flow.A_RINGER,Flow.A_MEDIA};
        for(int a:flagged){ ck("flagged action "+a, Community.flaggedReason(flow(a,"x",""))!=null);
            ck("flagged not blocked "+a, Community.unsafeReason(flow(a,"x",""))==null); }
        int[] unflagged={Flow.A_NOTIF,Flow.A_TOAST,Flow.A_VIBRATE,Flow.A_FLASH,Flow.A_RANDOM,
            Flow.A_MATH,Flow.A_TEXT,Flow.A_BEEP,Flow.A_STOP};
        for(int a:unflagged) ck("unflagged action "+a, Community.flaggedReason(flow(a,"x",""))==null);
        // Clipboard+open-app chain flagged with reason naming both
        Flow chain=flow(Flow.A_CLIP,"cmd",""); Flow.Step s2=new Flow.Step(); s2.action=Flow.A_OPEN_APP; s2.a1="Termux"; chain.steps.add(s2);
        String cr=Community.flaggedReason(chain);
        ck("clip+open chain flagged", cr!=null&&cr.contains("Termux"));
        // Submission routing: flagged paused in flows-pending, safe in flows
        ck("flagged dir pending", Community.submissionDir(chain).equals("flows-pending"));
        ck("safe dir flows", Community.submissionDir(flow(Flow.A_NOTIF,"hi","")).equals("flows"));
        ck("flagged title marked", Community.submissionTitle(chain).startsWith("FLAGGED - PENDING REVIEW"));
        ck("safe title unmarked", !Community.submissionTitle(flow(Flow.A_NOTIF,"hi","")).contains("FLAGGED"));
        // shareJson carries flagged/reviewed markers only when flagged
        JSONObject fj=new JSONObject(Community.shareJson(chain,"d","me","Other"));
        ck("flagged json markers", fj.optBoolean("flagged")&&!fj.optBoolean("reviewed",true)&&fj.has("flagReason"));
        ck("safe json no flag markers", !new JSONObject(sj).has("flagged"));
        // Held-for-review logic: explicit flagged+unreviewed held; legacy/reviewed visible
        Community.Item it=new Community.Item();
        ck("legacy item visible", !it.heldForReview());
        it.flagged=true; ck("flagged unreviewed held", it.heldForReview());
        it.reviewed=true; ck("flagged reviewed visible", !it.heldForReview());
        System.out.println("PASS "+pass+" FAIL "+fail);
    }
}
