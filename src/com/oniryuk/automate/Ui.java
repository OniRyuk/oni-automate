package com.oniryuk.automate;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.*;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.*;
import java.util.concurrent.*;
/**
 * Node engine over the accessibility tree: find by text / description /
 * view ID / class, tap (ACTION_CLICK, gesture fallback), long-press,
 * type (ACTION_SET_TEXT, clipboard-paste fallback), scroll, swipe,
 * global actions, wait-for-text/app, and the Screen inspector dump.
 * All calls block — run from Actions' background thread only.
 */
public class Ui {
    public static KarakuriAccessibilityService svc(){ return KarakuriAccessibilityService.instance; }
    public static String notEnabledMsg(){
        return "Accessibility is OFF — turn on Karakuri in Settings > Accessibility > Installed apps > Karakuri, then try again";
    }
    public static String notBoundMsg(Context c){
        if(c!=null&&KarakuriAccessibilityService.isEnabled(c))
            return "Accessibility is switched ON but not running (Android left it enabled-but-dead, usually after an update) — toggle Karakuri off, then back on, in Settings > Accessibility > Installed apps > Karakuri, then try again";
        return notEnabledMsg();
    }
    static boolean editableLike(AccessibilityNodeInfo n){
        if(n==null) return false;
        if(n.isEditable()) return true;
        String cls=txt(n.getClassName());
        return cls.contains("EditText");
    }
    static boolean searchLike(AccessibilityNodeInfo n){
        if(n==null) return false;
        String v=(txt(n.getHintText())+" "+txt(n.getContentDescription())+" "+txt(n.getViewIdResourceName())).toLowerCase(Locale.US);
        return v.contains("search");
    }
    static boolean hasClickableAncestor(AccessibilityNodeInfo n){
        AccessibilityNodeInfo cur=n;
        for(int d=0;d<6&&cur!=null;d++){ if(cur.isClickable()) return true; cur=cur.getParent(); }
        return false;
    }
    static AccessibilityNodeInfo root(){
        KarakuriAccessibilityService s=svc(); if(s==null) return null;
        try{ return s.getRootInActiveWindow(); }catch(Exception e){ return null; }
    }
    /** All window roots worth searching, app windows first, keyboard last
     *  (excluded). 3.2 fix: with the keyboard open, getRootInActiveWindow()
     *  can return the IME window, and Messenger search results may live in
     *  a separate window / row content descriptions — a real-device screenshot
     *  showed the exact contact name on screen while step 8 found nothing.
     *  So search every window (flagRetrieveInteractiveWindows is set),
     *  never just the active root. */
    static java.util.List<AccessibilityNodeInfo> roots(){
        java.util.List<AccessibilityNodeInfo> out=new ArrayList<>();
        KarakuriAccessibilityService s=svc(); if(s==null) return out;
        try{
            java.util.List<AccessibilityWindowInfo> wins=s.getWindows();
            if(wins!=null){
                // Application windows first (highest layer first), then others; skip IME.
                java.util.Collections.sort(wins,(a,b)->{
                    int ta=a.getType()==AccessibilityWindowInfo.TYPE_APPLICATION?0:1;
                    int tb=b.getType()==AccessibilityWindowInfo.TYPE_APPLICATION?0:1;
                    if(ta!=tb) return ta-tb;
                    return b.getLayer()-a.getLayer(); });
                for(AccessibilityWindowInfo w:wins){
                    if(w.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
                    try{ AccessibilityNodeInfo r=w.getRoot(); if(r!=null) out.add(r); }catch(Exception e){}
                }
            }
        }catch(Exception e){}
        if(out.isEmpty()){ AccessibilityNodeInfo r=root(); if(r!=null) out.add(r); }
        return out;
    }
    /** Hide the soft keyboard without a Back press (Back could exit
     *  Messenger search if the keyboard is already closed). */
    public static boolean dismissKeyboard(){
        KarakuriAccessibilityService s=svc(); if(s==null) return false;
        try{
            if(Build.VERSION.SDK_INT>=24){
                AccessibilityService.SoftKeyboardController c=s.getSoftKeyboardController();
                if(c!=null) return c.setShowMode(
                    AccessibilityService.SHOW_MODE_HIDDEN);
            }
        }catch(Exception e){}
        return false;
    }
    public static void resetKeyboard(){
        KarakuriAccessibilityService s=svc(); if(s==null) return;
        try{ if(Build.VERSION.SDK_INT>=24) s.getSoftKeyboardController().setShowMode(AccessibilityService.SHOW_MODE_AUTO); }
        catch(Exception e){}
    }
    static String txt(CharSequence c){ return c==null?"":c.toString(); }

    /** mode: "text" | "desc" | "id" | "class" | "any" (text or desc).
     *  Ranked matching (3.1 fix): the Messenger message flow typed a contact
     *  name into Search, then tap-text matched that same name inside the
     *  search field and tapped the search bar instead of the person.
     *  So: editable fields are excluded for tap/wait searches, and matches
     *  rank clickable-ancestor first, then exact, then larger/lower. */
    public static AccessibilityNodeInfo find(String query,String mode){ return find(query,mode,true); }
    public static String lastMatchNote="";
    public static int lastMatchTier=0;
    public static AccessibilityNodeInfo find(String query,String mode,boolean excludeEditable){
        return find(query,mode,excludeEditable,0);
    }
    /** minTopPx: ignore nodes whose top is above this (header zone).
     *  3.6: tapping a contact must never tap the conversation header
     *  (that opens their profile) — rows/results live below it. */
    public static AccessibilityNodeInfo find(String query,String mode,boolean excludeEditable,int minTopPx){
        String needle=query.trim().replaceFirst("^=","");
        AccessibilityNodeInfo best=null; long bestScore=Long.MIN_VALUE; int seen=0;
        String bestNote="";
        for(AccessibilityNodeInfo r:roots()){
            Deque<AccessibilityNodeInfo> q=new ArrayDeque<>(); q.push(r);
            while(!q.isEmpty()&&seen<12000){
                AccessibilityNodeInfo n=q.pop(); seen++;
                for(int i=n.getChildCount()-1;i>=0;i--){
                    AccessibilityNodeInfo ch=n.getChild(i); if(ch!=null) q.push(ch);
                }
                if(excludeEditable&&editableLike(n)) continue;
                String text=txt(n.getText()), desc=txt(n.getContentDescription());
                String value; int tier=0; boolean fieldHit=false;
                if("id".equals(mode)){ value=txt(n.getViewIdResourceName());
                    if(Match.matches(value,query)){ tier=4; fieldHit=true; } }
                else if("class".equals(mode)){ value=txt(n.getClassName());
                    if(Match.matches(value,query)){ tier=4; fieldHit=true; } }
                else{
                    // text/desc/any: check BOTH text and content description.
                    // Messenger/Litho rows often expose the label only as the
                    // row container's contentDescription, with no text node.
                    String primary="desc".equals(mode)?desc:text;
                    String secondary="desc".equals(mode)?text:desc;
                    int tp=Math.max(Match.matches(primary,query)?4:0,Match.nameTier(primary,query));
                    int ts=Math.max(Match.matches(secondary,query)?4:0,Match.nameTier(secondary,query));
                    if(tp>0&&tp>=ts){ tier=tp; fieldHit=true; value=primary; }
                    else if(ts>0){ tier=ts; value=secondary; }
                    else continue;
                }
                if(tier==0) continue;
                Rect b=new Rect(); n.getBoundsInScreen(b);
                if(minTopPx>0&&b.top<minTopPx) continue;
                long score=tier*1000000L;
                if(fieldHit) score+=100000;
                if(value.trim().equalsIgnoreCase(needle)) score+=100000;
                if(hasClickableAncestor(n)) score+=50000;
                if(n.isClickable()) score+=10000;
                if(!editableLike(n)) score+=20000; else score-=100000;
                if(b.width()>0&&b.height()>0) score+=Math.min(5000,(long)b.width()*b.height()/2000);
                score+=Math.min(3000,Math.max(0,b.top)/2); // results sit below the search bar
                if(score>bestScore){ bestScore=score; best=n; lastMatchTier=tier;
                    bestNote=tier>=4?"":("matched "+value.trim()+" by name fallback (tier "+tier+")"); }
            }
        }
        if(best==null) lastMatchTier=0;
        lastMatchNote=bestNote;
        return best;
    }
    /** Top visible labels, for failure messages: what the app actually
     *  shows in its tree, so a miss is debuggable from the log alone. */
    public static String candidates(){
        java.util.LinkedHashSet<String> out=new java.util.LinkedHashSet<>();
        int seen=0;
        for(AccessibilityNodeInfo r:roots()){
            Deque<AccessibilityNodeInfo> q=new ArrayDeque<>(); q.push(r);
            while(!q.isEmpty()&&seen<12000&&out.size()<8){
                AccessibilityNodeInfo n=q.pop(); seen++;
                for(int i=n.getChildCount()-1;i>=0;i--){
                    AccessibilityNodeInfo ch=n.getChild(i); if(ch!=null) q.push(ch); }
                if(editableLike(n)) continue;
                for(String v:new String[]{txt(n.getText()),txt(n.getContentDescription())}){
                    String t=v.trim().replace("\n"," ");
                    if(t.length()>=2&&t.length()<=60) out.add(t);
                    if(out.size()>=8) break;
                }
            }
            if(out.size()>=8) break;
        }
        if(out.isEmpty()) return " Screen tree showed no labels at all (window/tree exposure issue).";
        return " On screen I can see: "+String.join(" | ",out);
    }

    /** All editable nodes across app windows (keyboard excluded). */
    static java.util.List<AccessibilityNodeInfo> editables(){
        java.util.List<AccessibilityNodeInfo> out=new ArrayList<>();
        int seen=0;
        for(AccessibilityNodeInfo r:roots()){
            Deque<AccessibilityNodeInfo> q=new ArrayDeque<>(); q.push(r);
            while(!q.isEmpty()&&seen<12000){
                AccessibilityNodeInfo n=q.pop(); seen++;
                for(int i=n.getChildCount()-1;i>=0;i--){
                    AccessibilityNodeInfo ch=n.getChild(i); if(ch!=null) q.push(ch); }
                if(editableLike(n)) out.add(n);
            }
        }
        return out;
    }
    static int screenH(){
        int h=0;
        for(AccessibilityNodeInfo r:roots()){
            Rect b=new Rect(); r.getBoundsInScreen(b);
            if(b.height()>h) h=b.height();
        }
        return h>0?h:2000;
    }
    /** The search query field, if search is already open. Strong signals
     *  only (3.3): a "Clear query" button, or a focused/top editable that
     *  already holds query text, or Back + focused top editable. A plain
     *  home-screen search bar does NOT count, so we still tap it there. */
    public static AccessibilityNodeInfo searchField(){
        AccessibilityNodeInfo best=null; long bestScore=Long.MIN_VALUE;
        boolean clearQuery=find("Clear query","any",true)!=null;
        boolean back=find("=Back","any",true)!=null;
        // 3.5: empty Messenger search screen — "Ask Meta AI or search"
        // field, Back arrow, Recent searches/Suggested, no query yet.
        boolean recentSearches=find("Recent searches","any",true)!=null;
        int h=screenH();
        for(AccessibilityNodeInfo n:editables()){
            Rect b=new Rect(); n.getBoundsInScreen(b);
            boolean top=b.top<h/4;
            boolean hasText=!txt(n.getText()).trim().isEmpty();
            boolean strong=clearQuery||recentSearches||(top&&hasText)
                ||(back&&top&&(n.isFocused()||searchLike(n)));
            if(!strong&&!searchLike(n)) continue;
            if(!strong) continue; // hint-only home search bar: not "open" yet
            long score=(clearQuery?100000:0)+(hasText?50000:0)+(n.isFocused()?20000:0)
                +(searchLike(n)?10000:0)-Math.max(0,b.top);
            if(score>bestScore){ bestScore=score; best=n; }
        }
        return best;
    }
    public static boolean searchOpen(){ return searchField()!=null; }
    /** Message composer: non-search editable ranked by Match.composerScore
     *  (Message/Aa label, focused, bottom-most). 3.4: unlabelled bottom
     *  editables count — Messenger's composer may expose no label at all. */
    public static AccessibilityNodeInfo composerField(){
        AccessibilityNodeInfo best=null; long bestScore=Long.MIN_VALUE;
        int h=screenH();
        for(AccessibilityNodeInfo n:editables()){
            Rect b=new Rect(); n.getBoundsInScreen(b);
            String label=(txt(n.getHintText())+" "+txt(n.getContentDescription())).trim();
            long score=Match.composerScore(label,searchLike(n),n.isFocused(),b.top,b.bottom,h);
            if(score>bestScore){ bestScore=score; best=n; }
        }
        return bestScore==Long.MIN_VALUE?null:best;
    }
    /** Editable candidates for failure messages (hint/desc/bounds). */
    public static String editableCandidates(){
        java.util.List<String> out=new ArrayList<>();
        for(AccessibilityNodeInfo n:editables()){
            Rect b=new Rect(); n.getBoundsInScreen(b);
            String label=(txt(n.getHintText())+" "+txt(n.getContentDescription())).trim();
            out.add((label.isEmpty()?"(no label)":label)
                +" ["+b.left+","+b.top+"-"+b.right+","+b.bottom+"]"
                +(n.isFocused()?" focused":"")+(searchLike(n)?" search-like":""));
            if(out.size()>=6) break;
        }
        return out.isEmpty()?" No editable fields in the tree at all."
            :" Editable fields I can see: "+String.join(" | ",out);
    }
    static AccessibilityNodeInfo topEditable(){
        AccessibilityNodeInfo best=null; int bestTop=Integer.MAX_VALUE;
        for(AccessibilityNodeInfo n:editables()){
            Rect b=new Rect(); n.getBoundsInScreen(b);
            if(b.top<bestTop){ bestTop=b.top; best=n; }
        }
        return best;
    }
    public static boolean exists(String query,String mode){ return find(query,mode)!=null; }

    static boolean gesture(Path path,long durMs){
        KarakuriAccessibilityService s=svc(); if(s==null) return false;
        final CountDownLatch latch=new CountDownLatch(1);
        final boolean[] ok={false};
        GestureDescription g=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,durMs)).build();
        boolean sent=s.dispatchGesture(g,new AccessibilityService.GestureResultCallback(){
            public void onCompleted(GestureDescription gd){ ok[0]=true; latch.countDown(); }
            public void onCancelled(GestureDescription gd){ latch.countDown(); }
        },null);
        if(!sent) return false;
        try{ latch.await(3,TimeUnit.SECONDS); }catch(Exception e){}
        return ok[0];
    }
    static int[] screenSize(Context c){
        android.util.DisplayMetrics dm=c.getResources().getDisplayMetrics();
        return new int[]{dm.widthPixels,dm.heightPixels};
    }
    public static boolean tapXY(Context c,int xPct,int yPct){
        int[] wh=screenSize(c);
        Path p=new Path(); p.moveTo(wh[0]*xPct/100f,wh[1]*yPct/100f);
        return gesture(p,80);
    }
    public static boolean swipe(Context c,int x1,int y1,int x2,int y2){
        int[] wh=screenSize(c);
        Path p=new Path(); p.moveTo(wh[0]*x1/100f,wh[1]*y1/100f);
        p.lineTo(wh[0]*x2/100f,wh[1]*y2/100f);
        return gesture(p,350);
    }
    /** Click a node: ACTION_CLICK on it or nearest clickable ancestor,
     *  else a gesture tap at its centre. */
    public static String clickNode(Context c,AccessibilityNodeInfo n,boolean longPress){
        if(n==null) return "not found";
        AccessibilityNodeInfo cur=n;
        for(int depth=0;depth<6&&cur!=null;depth++){
            int act=longPress?AccessibilityNodeInfo.ACTION_LONG_CLICK:AccessibilityNodeInfo.ACTION_CLICK;
            if((longPress?cur.isLongClickable():cur.isClickable())&&cur.performAction(act))
                return longPress?"Long-pressed":"Tapped";
            cur=cur.getParent();
        }
        Rect b=new Rect(); n.getBoundsInScreen(b);
        if(b.width()<=0||b.height()<=0) return "found but has no on-screen position";
        Path p=new Path(); p.moveTo(b.centerX(),b.centerY());
        boolean ok=gesture(p,longPress?600:80);
        return ok?(longPress?"Long-pressed (gesture)":"Tapped (gesture)"):"tap gesture was cancelled";
    }
    public static String tap(Context c,String query,String mode,boolean longPress){
        if(svc()==null) return notBoundMsg(c);
        // 3.3 state-aware: already on Messenger search results (previous
        // run left it there) — no desc "Search" exists to tap; the query
        // field is already open, so tapping Search is already done.
        if(!longPress&&Match.isSearchLabel(query)&&searchOpen())
            return "Already in search — search field is open, skipped tapping \""+query+"\"";
        if(!longPress&&Match.isMessageLabel(query)){
            AccessibilityNodeInfo comp=composerField();
            if(comp!=null){
                if(comp.isFocused()) return "Message box already focused";
                String r=clickNode(c,comp,false);
                if(r.startsWith("Tapped")) return r+" message box";
            }
        }
        // Poll ~8s: results may still be rendering. Halfway, dismiss the
        // keyboard so result rows are fully exposed (it covers half the
        // screen and can be the "active window" instead of the app).
        // 3.6: inside a conversation (composer visible), a person-name
        // tap must skip the header zone — tapping the header opens the
        // profile instead of the chat. Rows/results are below it.
        int minTop=(!Match.isSearchLabel(query)&&!Match.isMessageLabel(query)
                &&!Match.isSendLabel(query)&&composerField()!=null)
            ?screenH()*15/100:0;
        for(int attempt=0;attempt<16;attempt++){
            AccessibilityNodeInfo n=find(query,mode,true,minTop);
            if(n!=null){
                String note=lastMatchNote.isEmpty()?"":" ("+lastMatchNote+")";
                return clickNode(c,n,longPress)+" \""+query+"\""+note;
            }
            if(attempt==5) dismissKeyboard();
            try{ Thread.sleep(500); }catch(Exception e){}
        }
        return "Couldn't find "+mode+" \""+query+"\" on screen."+candidates()
            +" Check the label with Dev tools > Screen inspector";
    }
    static boolean isComposerOnly(AccessibilityNodeInfo n){
        return n!=null&&!searchLike(n)&&composerField()==n&&!searchOpen();
    }
    static AccessibilityNodeInfo focused(){
        for(AccessibilityNodeInfo r:roots()){
            try{ AccessibilityNodeInfo f=r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if(f!=null) return f; }catch(Exception e){}
        }
        return null;
    }
    static void sleepMs(long ms){ try{ Thread.sleep(ms); }catch(Exception e){} }
    /** Editable related to a label node: itself, a descendant, or an
     *  editable under a near ancestor (label + field in one row). */
    static AccessibilityNodeInfo relatedEditable(AccessibilityNodeInfo n){
        if(n==null) return null;
        if(editableLike(n)) return n;
        AccessibilityNodeInfo cur=n;
        for(int depth=0;depth<4&&cur!=null;depth++){
            AccessibilityNodeInfo found=descendantEditable(cur,0);
            if(found!=null) return found;
            cur=cur.getParent();
        }
        return null;
    }
    static AccessibilityNodeInfo descendantEditable(AccessibilityNodeInfo n,int depth){
        if(n==null||depth>6) return null;
        if(editableLike(n)) return n;
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo f=descendantEditable(n.getChild(i),depth+1);
            if(f!=null) return f;
        }
        return null;
    }
    /** Top-most search-like editable, open or not (home search bar
     *  "Ask Meta AI or search" counts — contains "search"). */
    static AccessibilityNodeInfo searchEditable(){
        AccessibilityNodeInfo best=null; int bestTop=Integer.MAX_VALUE;
        for(AccessibilityNodeInfo n:editables()){
            if(!searchLike(n)) continue;
            Rect b=new Rect(); n.getBoundsInScreen(b);
            if(b.top<bestTop){ bestTop=b.top; best=n; }
        }
        return best;
    }
    /** Resolve the field a Type/Clear step should use, right now.
     *  Intent-aware (3.5): explicit Search target -> search field;
     *  explicit Message / %MSG -> composer only, never search;
     *  blank/generic -> composer if present, else the search field
     *  when it is the sole editable or search UI is open (typing a
     *  contact name into Messenger search — 3.4 refused this), else
     *  focused non-search field. Both composer+search present with a
     *  blank target: composer wins, search is never used. */
    static AccessibilityNodeInfo resolveField(String query,String mode){
        return resolveField(query,mode,Match.typeIntent(query,""));
    }
    static AccessibilityNodeInfo resolveField(String query,String mode,int intent){
        boolean blank=query==null||query.trim().isEmpty();
        if(intent==Match.TYPE_SEARCH){
            AccessibilityNodeInfo sf=searchField();
            if(sf!=null) return sf;
            AccessibilityNodeInfo n=relatedEditable(find(query,mode,false));
            if(n!=null) return n;
            n=searchEditable();
            if(n!=null) return n;
            AccessibilityNodeInfo f=focused();
            if(f!=null&&editableLike(f)&&!isComposerOnly(f)) return f;
            return topEditable();
        }
        if(intent==Match.TYPE_MESSAGE){
            AccessibilityNodeInfo comp=composerField();
            if(comp!=null) return comp;
            AccessibilityNodeInfo n=relatedEditable(find("Message","any",false));
            return (n!=null&&!searchLike(n))?n:null;
        }
        if(blank){
            java.util.List<AccessibilityNodeInfo> eds=editables();
            AccessibilityNodeInfo comp=composerField();
            AccessibilityNodeInfo search=searchEditable();
            AccessibilityNodeInfo f=focused();
            boolean focusedNonSearch=f!=null&&editableLike(f)&&!searchLike(f);
            int decision=Match.typeFieldDecision(intent,comp!=null,search!=null,
                eds.size()==1,searchOpen(),focusedNonSearch);
            if(decision==Match.FIELD_COMPOSER) return comp;
            if(decision==Match.FIELD_SEARCH){
                AccessibilityNodeInfo sf=searchField();
                return sf!=null?sf:search;
            }
            if(decision==Match.FIELD_FOCUSED) return f;
            return null;
        }
        AccessibilityNodeInfo n=relatedEditable(find(query,mode,false));
        if(n!=null) return n;
        AccessibilityNodeInfo f=focused();
        if(f!=null&&editableLike(f)&&!searchLike(f)) return f;
        return null;
    }
    static boolean sameField(AccessibilityNodeInfo a,AccessibilityNodeInfo b){
        if(a==null||b==null) return false;
        Rect ra=new Rect(),rb=new Rect();
        a.getBoundsInScreen(ra); b.getBoundsInScreen(rb);
        return ra.equals(rb);
    }
    /** Focus a field, retrying: ACTION_FOCUS, then hide keyboard (it may
     *  cover the composer, so a tap would hit keys), re-resolve (bounds
     *  move when keyboard hides), tap the field, restore keyboard mode,
     *  poll for input focus. Returns a fresh node for the field. */
    static AccessibilityNodeInfo focusField(Context c,String query,String mode,
                                            AccessibilityNodeInfo n){
        return focusField(c,query,mode,Match.typeIntent(query,""),n);
    }
    static AccessibilityNodeInfo focusField(Context c,String query,String mode,int intent,
                                            AccessibilityNodeInfo n){
        for(int attempt=0;attempt<3&&n!=null;attempt++){
            if(n.isFocused()) return n;
            n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            for(int i=0;i<3;i++){ sleepMs(150);
                AccessibilityNodeInfo f=focused();
                if(f!=null&&editableLike(f)&&sameField(f,n)) return f;
                if(n.isFocused()) return n; }
            // Tap it. Hide keyboard first so the tap lands on the field,
            // not on keys covering it; then re-resolve for new bounds.
            dismissKeyboard(); sleepMs(450);
            AccessibilityNodeInfo fresh=resolveField(query,mode,intent);
            if(fresh!=null) n=fresh;
            clickNode(c,n,false);
            resetKeyboard();
            for(int i=0;i<6;i++){ sleepMs(200);
                AccessibilityNodeInfo f=focused();
                if(f!=null&&editableLike(f)
                        &&(sameField(f,n)||intent==Match.TYPE_SEARCH&&searchLike(f)
                           ||intent!=Match.TYPE_SEARCH&&!searchLike(f))) return f;
                AccessibilityNodeInfo r=resolveField(query,mode,intent);
                if(r!=null&&r.isFocused()) return r; }
            n=resolveField(query,mode,intent);
        }
        return n;
    }
    /** Type into target (mode/query), the composer (blank/Message), or
     *  the focused field. Self-sufficient (3.4): finds the field across
     *  all windows, taps/focuses it with retries, then SET_TEXT/paste.
     *  a 3.3 test run got into the conversation, then Step 11 failed
     *  "No text field is focused" — the composer tap hadn't focused it
     *  and Type gave up instead of focusing it itself. */
    public static String typeText(Context c,String text,String query,String mode){
        return typeText(c,text,query,mode,"");
    }
    /** rawText = unexpanded step text (e.g. "%MSG") so intent can tell a
     *  message step from a contact-name search step when target is blank. */
    public static String typeText(Context c,String text,String query,String mode,String rawText){
        if(svc()==null) return notBoundMsg(c);
        resetKeyboard(); // undo any hide-keyboard from wait/tap polling
        boolean blank=query==null||query.trim().isEmpty();
        int intent=Match.typeIntent(query,rawText);
        boolean searchTarget=intent==Match.TYPE_SEARCH;
        AccessibilityNodeInfo n=null;
        // Poll ~6s: conversation/composer may still be opening. A %MSG /
        // Message step on a search-only screen polls the full time and
        // then refuses — it never types the message into search.
        for(int attempt=0;attempt<20&&n==null;attempt++){
            n=resolveField(query,mode,intent);
            if(n==null&&intent!=Match.TYPE_SEARCH){
                // Composer may be a non-editable "Message"/"Aa" label node
                // until tapped. Tap it, then look again for the editable.
                AccessibilityNodeInfo label=find("Message","any",true);
                if(label==null) label=find("Aa","any",true);
                if(label!=null&&!searchLike(label)){ clickNode(c,label,false); sleepMs(700);
                    n=resolveField(query,mode,intent); }
            }
            if(n==null) sleepMs(300);
        }
        if(n!=null&&searchLike(n)&&!searchTarget
                &&!(blank&&intent==Match.TYPE_GENERIC))
            return "Stopped: the only field I found is a Search box, not the message box \u2014 won't type a message into search."
                +editableCandidates();
        if(n==null)
            return (intent==Match.TYPE_MESSAGE
                        ?"Couldn't find a message box to type into (won't type a message into Search)."
                    :intent==Match.TYPE_SEARCH
                        ?"Couldn't find a search field to type into."
                    :blank?"Couldn't find a field to type into."
                          :"Couldn't find field \""+query+"\" to type into.")
                +editableCandidates()
                +" Check the label with Dev tools > Screen inspector";
        String fieldKind=searchLike(n)?"search field"
            :intent==Match.TYPE_MESSAGE?"message box":"field";
        // Home-screen search bar: setting text may not open search.
        // Tap it first, then type into the real query field.
        if(searchTarget&&!searchOpen()){
            clickNode(c,n,false); sleepMs(900);
            AccessibilityNodeInfo sf=resolveField(query,mode,intent);
            if(sf!=null) n=sf;
        }
        n=focusField(c,query,mode,intent,n);
        if(n==null) return "Lost the text field while focusing it."+editableCandidates();
        if(searchLike(n)&&intent==Match.TYPE_MESSAGE)
            return "Stopped: focus landed in a Search box, not the message box \u2014 won't type a message into search."
                +editableCandidates();
        Bundle b=new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);
        if(n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)){
            sleepMs(250);
            AccessibilityNodeInfo check=resolveField(query,mode,intent);
            if(check==null||txt(check.getText()).contains(text)
                    ||text.isEmpty())
                return "Typed "+text.length()+" chars into "+fieldKind;
            // Text didn't stick (field cleared/replaced): fall through to paste.
            n=check;
        }
        // Fallback: clipboard + paste into the focused field.
        final String t=text;
        new Handler(Looper.getMainLooper()).post(()->{
            ClipboardManager cm=(ClipboardManager)c.getSystemService(Context.CLIPBOARD_SERVICE);
            if(cm!=null) cm.setPrimaryClip(ClipData.newPlainText("Karakuri",t)); });
        sleepMs(250);
        AccessibilityNodeInfo target=focused();
        if(target==null||!editableLike(target)
                ||(intent==Match.TYPE_MESSAGE&&searchLike(target))) target=n;
        if(target.performAction(AccessibilityNodeInfo.ACTION_PASTE))
            return "Typed "+text.length()+" chars into "+fieldKind+" (paste)";
        return "Field wouldn't accept text (not editable?)."+editableCandidates();
    }
    public static String clearField(Context c,String query,String mode){
        if(svc()==null) return notBoundMsg(c);
        AccessibilityNodeInfo n=null;
        for(int attempt=0;attempt<10&&n==null;attempt++){
            n=resolveField(query,mode);
            if(n==null) sleepMs(300);
        }
        if(n==null) return "No field found to clear."+editableCandidates();
        n=focusField(c,query,mode,n);
        if(n==null) return "Lost the field while focusing it."+editableCandidates();
        Bundle b=new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"");
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)
            ?"Field cleared":"Couldn't clear that field."+editableCandidates();
    }
    public static String scroll(Context c,boolean down){
        if(svc()==null) return notBoundMsg(c);
        for(AccessibilityNodeInfo r:roots()){
            Queue<AccessibilityNodeInfo> q=new ArrayDeque<>(); q.add(r); int seen=0;
            while(!q.isEmpty()&&seen<2000){
                AccessibilityNodeInfo n=q.poll(); seen++;
                if(n.isScrollable()&&n.performAction(down
                        ?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        :AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))
                    return "Scrolled "+(down?"down":"up");
                for(int i=0;i<n.getChildCount();i++){
                    AccessibilityNodeInfo ch=n.getChild(i); if(ch!=null) q.add(ch); }
            }
        }
        boolean ok=down?swipe(c,50,75,50,30):swipe(c,50,30,50,75);
        return ok?"Scrolled "+(down?"down":"up")+" (swipe)":"Scroll failed";
    }
    public static String global(Context c,String what){
        KarakuriAccessibilityService s=svc(); if(s==null) return notBoundMsg(c);
        int act; String w=what.trim().toLowerCase(Locale.US);
        if(w.equals("back")) act=AccessibilityService.GLOBAL_ACTION_BACK;
        else if(w.equals("home")) act=AccessibilityService.GLOBAL_ACTION_HOME;
        else if(w.equals("recents")) act=AccessibilityService.GLOBAL_ACTION_RECENTS;
        else if(w.equals("notifications")) act=AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS;
        else if(w.equals("quick settings")||w.equals("quicksettings")) act=AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS;
        else if(w.equals("hide keyboard")||w.equals("dismiss keyboard"))
            return dismissKeyboard()?"Keyboard hidden":"Couldn't hide keyboard (it may already be closed)";
        else return "Unknown global action \""+what+"\" (use back/home/recents/notifications/hide keyboard)";
        return s.performGlobalAction(act)?"Pressed "+w:"Press "+w+" failed";
    }

    /** Raw key injection is NOT available to accessibility services
     *  (onKeyEvent is a callback, not an injector). Last-resort attempt
     *  via `input keyevent` shell (usually permission-denied from an app
     *  sandbox); primary paths are IME action / focus movement / activate
     *  focused item, which is what Down+Enter means on Android. */
    static boolean dispatchKey(int code,int meta){
        try{
            java.lang.Process pr=new ProcessBuilder("input","keyevent",String.valueOf(code))
                .redirectErrorStream(true).start();
            if(!pr.waitFor(2,TimeUnit.SECONDS)){ pr.destroy(); return false; }
            return pr.exitValue()==0;
        }catch(Exception e){ return false; }
    }
    /** Keyboard input (user-suggested, 3.3): Enter/IME action, Tab/next
     *  field, arrows, Delete, Select all. Enter uses ACTION_IME_ENTER on
     *  the focused field first (fires that field's Search/Send/Done
     *  action), falling back to a dispatched KEYCODE_ENTER. Note Enter
     *  submits a field — it does not choose a search result or guarantee
     *  Send in a composer (may insert a newline), so flows verify state
     *  after Enter and fall back to tapping. Non-fatal return strings:
     *  a key that didn't take logs and the flow continues to its fallback. */
    public static String key(Context c,String what){
        if(svc()==null) return notBoundMsg(c);
        String w=what.trim().toLowerCase(Locale.US);
        AccessibilityNodeInfo f=focused();
        if(w.equals("enter")||w.equals("search")||w.equals("send")||w.equals("done")
                ||w.equals("next")||w.equals("go")||w.equals("ime action")){
            if(f!=null&&Build.VERSION.SDK_INT>=30){
                try{ if(f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()))
                    return "Pressed Enter (IME "+w+" action)"; }catch(Exception e){}
            }
            // Down-arrow may have moved accessibility focus onto a result
            // row: Enter should activate that focused item.
            for(AccessibilityNodeInfo r:roots()){
                try{ AccessibilityNodeInfo af=r.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                    if(af!=null&&af.isClickable()&&af.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                        return "Pressed Enter (activated focused item)"; }catch(Exception e){}
            }
            if(dispatchKey(KeyEvent.KEYCODE_ENTER,0)) return "Pressed Enter (key event)";
            return "Enter didn't take (no focused field?) — continuing";
        }
        if(w.equals("tab")||w.equals("next field")){
            if(f!=null){
                try{ AccessibilityNodeInfo nxt=f.focusSearch(android.view.View.FOCUS_FORWARD);
                    if(nxt!=null&&nxt.performAction(AccessibilityNodeInfo.ACTION_FOCUS))
                        return "Moved to next field (Tab)"; }catch(Exception e){}
            }
            if(dispatchKey(KeyEvent.KEYCODE_TAB,0)) return "Pressed Tab";
            return "Tab didn't take — continuing";
        }
        if(w.equals("delete")||w.equals("backspace")){
            if(dispatchKey(KeyEvent.KEYCODE_DEL,0)) return "Pressed Delete";
            if(f!=null){ String t=txt(f.getText());
                if(!t.isEmpty()){ Bundle b=new Bundle();
                    b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        t.substring(0,t.length()-1));
                    if(f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b))
                        return "Deleted last character"; } }
            return "Delete didn't take — continuing";
        }
        if(w.equals("select all")){
            if(f!=null){ try{ Bundle b=new Bundle();
                b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,0);
                b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,txt(f.getText()).length());
                if(f.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,b))
                    return "Selected all text"; }catch(Exception e){} }
            if(dispatchKey(KeyEvent.KEYCODE_A,KeyEvent.META_CTRL_ON)) return "Pressed Ctrl+A (select all)";
            return "Select all didn't take — continuing";
        }
        int code=-1;
        if(w.equals("up")) code=KeyEvent.KEYCODE_DPAD_UP;
        else if(w.equals("down")) code=KeyEvent.KEYCODE_DPAD_DOWN;
        else if(w.equals("left")) code=KeyEvent.KEYCODE_DPAD_LEFT;
        else if(w.equals("right")) code=KeyEvent.KEYCODE_DPAD_RIGHT;
        else if(w.equals("escape")||w.equals("esc")) code=KeyEvent.KEYCODE_ESCAPE;
        if(code>=0){
            if(dispatchKey(code,0)) return "Pressed "+w;
            // Touch-mode apps may ignore DPAD: move focus explicitly.
            int dir=w.equals("down")?android.view.View.FOCUS_DOWN
                :w.equals("up")?android.view.View.FOCUS_UP
                :w.equals("left")?android.view.View.FOCUS_LEFT:android.view.View.FOCUS_RIGHT;
            AccessibilityNodeInfo anchor=f;
            if(anchor==null) for(AccessibilityNodeInfo r:roots()){
                try{ anchor=r.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                    if(anchor!=null) break; }catch(Exception e){} }
            if(anchor!=null){
                try{ AccessibilityNodeInfo nxt=anchor.focusSearch(dir);
                    if(nxt!=null&&(nxt.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                            ||nxt.performAction(AccessibilityNodeInfo.ACTION_FOCUS)))
                        return "Pressed "+w+" (moved focus)"; }catch(Exception e){}
            }
            return "Arrow "+w+" didn't take — continuing";
        }
        return "Unknown key \""+what+"\" (use enter/tab/delete/select all/up/down/left/right)";
    }
    /** Poll until text/desc/id appears or timeout. Returns found node text or null. */
    public static String waitFor(String query,String mode,int timeoutSec){
        long start=System.currentTimeMillis();
        long end=start+Math.max(1,Math.min(300,timeoutSec))*1000L;
        boolean dismissed=false;
        while(System.currentTimeMillis()<end){
            // Keyboard covering results / holding window focus: hide it
            // once we've given results a few seconds to render. This also
            // fixes already-saved flows that lack a hide-keyboard step.
            if(!dismissed&&System.currentTimeMillis()-start>3000){
                dismissKeyboard(); dismissed=true; }
            if(Match.isSearchLabel(query)&&searchOpen()) return "Search (already open)";
            if(Match.isMessageLabel(query)&&composerField()!=null) return "Message box";
            AccessibilityNodeInfo n=find(query,mode);
            if(n!=null){
                String t=txt(n.getText()); if(t.isEmpty()) t=txt(n.getContentDescription());
                return t.isEmpty()?query:t;
            }
            try{ Thread.sleep(300); }catch(Exception e){ return null; }
        }
        return null;
    }
    public static boolean waitForApp(String pkg,int timeoutSec){
        long end=System.currentTimeMillis()+Math.max(1,Math.min(300,timeoutSec))*1000L;
        while(System.currentTimeMillis()<end){
            if(Match.matches(KarakuriAccessibilityService.foregroundPackage,pkg)) return true;
            for(AccessibilityNodeInfo r:roots())
                if(Match.matches(txt(r.getPackageName()),pkg)) return true;
            try{ Thread.sleep(300); }catch(Exception e){ return false; }
        }
        return false;
    }
    public static String readText(String query,String mode){
        if(svc()==null) return null;
        AccessibilityNodeInfo n=find(query,mode);
        if(n==null) return null;
        String t=txt(n.getText()); if(t.isEmpty()) t=txt(n.getContentDescription());
        return t;
    }
    // ---- 3.6 verified conversation navigation ----
    /** Header-zone labels: non-editable text/desc in the top ~15% of
     *  the screen (below the status bar), deduped by bounds keeping the
     *  longest label (a container desc may carry the full name while
     *  the visible text is truncated "Jane Marie D…"). Message bubbles
     *  live below this zone, so a name mentioned in the thread can
     *  never masquerade as the header. */
    static java.util.List<String[]> headerCandidates(){
        int h=screenH();
        java.util.Map<String,String[]> byBounds=new LinkedHashMap<>();
        int seen=0;
        for(AccessibilityNodeInfo r:roots()){
            Deque<AccessibilityNodeInfo> q=new ArrayDeque<>(); q.push(r);
            while(!q.isEmpty()&&seen<12000){
                AccessibilityNodeInfo n=q.pop(); seen++;
                for(int i=n.getChildCount()-1;i>=0;i--){
                    AccessibilityNodeInfo ch=n.getChild(i); if(ch!=null) q.push(ch); }
                if(editableLike(n)) continue;
                Rect b=new Rect(); n.getBoundsInScreen(b);
                if(b.top<h*3/100||b.top>=h*15/100||b.width()<=0||b.height()<=0) continue;
                for(String v:new String[]{txt(n.getText()),txt(n.getContentDescription())}){
                    String t=v.trim().replace("\n"," ");
                    if(t.length()<2||t.length()>80) continue;
                    String key=b.left+","+b.top+","+b.right+","+b.bottom;
                    String[] cur=byBounds.get(key);
                    if(cur==null||t.length()>cur[0].length())
                        byBounds.put(key,new String[]{t,String.valueOf(b.left),
                            String.valueOf(b.top),String.valueOf(b.height())});
                }
            }
        }
        return new ArrayList<>(byBounds.values());
    }
    /** Best header candidate (3.8): evaluate EVERY header-area label,
     *  ignore control/descriptor-only labels (Back, Thread details,
     *  Audio/Video call, Active…), take the highest verification
     *  tier vs the contact; position only breaks ties. Before this,
     *  the standalone "Thread details" button outranked the real
     *  header "Jane Marie Doe-Smith, Thread details" (excluded
     *  for its comma) and verification failed on the correct chat.
     *  Candidates are header-zone only, so a name in a message bubble
     *  still can't masquerade as the header. */
    static String bestHeader(java.util.List<String[]> cands,String contact){
        int h=screenH(); String best=null; long bestScore=Long.MIN_VALUE;
        for(String[] c:cands){
            if(!Match.isPlausibleHeader(c[0])) continue;
            int tier=Match.headerTier(c[0],contact);
            int left=Integer.parseInt(c[1]),top=Integer.parseInt(c[2]),ht=Integer.parseInt(c[3]);
            long pos=ht*10L-top/5;
            if(left>h/20) pos+=200;            // right of back arrow
            if(top<h*12/100) pos+=200;         // header band, not first bubble
            long score=tier*100000L+pos;
            if(score>bestScore){ bestScore=score; best=c[0]; }
        }
        return best;
    }
    static class ChatState{
        int state; String header; int tier; java.util.List<String[]> top;
    }
    static ChatState detectChat(String contact){
        ChatState cs=new ChatState();
        cs.top=headerCandidates();
        cs.header=bestHeader(cs.top,contact);
        cs.tier=cs.header==null?0:Match.headerTier(cs.header,contact);
        boolean composer=composerField()!=null;
        boolean search=searchOpen();
        boolean entry=false;
        if(!composer&&!search)
            entry=searchEditable()!=null||find("Search","desc",true)!=null
                ||find("Chats","any",true)!=null;
        cs.state=Match.chatState(composer,cs.tier,cs.header!=null,
            cs.header!=null&&Match.isGroupHeader(cs.header),search,entry);
        return cs;
    }
    static String topLabels(ChatState cs){
        java.util.LinkedHashSet<String> out=new LinkedHashSet<>();
        for(String[] c:cs.top){ out.add(c[0]); if(out.size()>=8) break; }
        return out.isEmpty()?" (no header labels in tree)"
            :" Header area I can see: "+String.join(" | ",out);
    }
    static AccessibilityNodeInfo contactRow(String contact){
        // Below the header/search-bar zone only.
        return find(contact,"any",true,screenH()*12/100);
    }
    /** Open the conversation with `contact`, from ANY Messenger state,
     *  and return only once the header verifies as that person:
     *  already in their chat -> done, no search, no header tap;
     *  in someone else's chat / unknown / group -> Back out, search,
     *  open, verify; search results / chat list -> tap the row (or
     *  type + Down + Enter, tap fallback); profile -> Message button
     *  if it's theirs, else Back. Wrong/unknown header after opening
     *  a result = stop, nothing typed or sent. Every state logged. */
    public static String openConversation(Context c,String contact){
        if(svc()==null) return notBoundMsg(c);
        resetKeyboard();
        long deadline=System.currentTimeMillis()+60000;
        int backs=0,searchPolls=0;
        boolean keyboardTried=false,openedResult=false,typedSearch=false;
        String trail="";
        for(int iter=0;iter<14&&System.currentTimeMillis()<deadline;iter++){
            ChatState cs=detectChat(contact);
            String line="Chat state "+Match.chatStateName(cs.state)
                +" header="+(cs.header==null?"?":"\""+cs.header+"\"")
                +" tier="+cs.tier+" (want "+contact+")";
            Store.log(c,line); trail+=line+"; ";
            switch(cs.state){
                case Match.CHAT_CORRECT:
                    return "Verified conversation with "+contact
                        +" (header \""+cs.header+"\")"+(trail.isEmpty()?"":" — "+trail);
                case Match.CHAT_WRONG:
                case Match.CHAT_UNKNOWN:
                    if(openedResult)
                        return "Stopped: opened a conversation but its best header candidate "
                            +(cs.header==null?"couldn't be read"
                                :"\""+cs.header+"\" (tier "+cs.tier+", need 3+)")
                            +" isn't clearly "+contact+" — nothing typed or sent."
                            +topLabels(cs);
                    if(backs>=3)
                        return "Stopped: couldn't back out of the open conversation"
                            +(cs.header==null?"":" with \""+cs.header+"\"")
                            +" to find "+contact+" — nothing sent."+topLabels(cs);
                    global(c,"back"); backs++; sleepMs(1300); break;
                case Match.CHAT_SEARCH: {
                    AccessibilityNodeInfo row=contactRow(contact);
                    // Strong match only: a first-name-only row could be a
                    // different person with the same first name.
                    if(row!=null&&lastMatchTier>=3){
                        String note=lastMatchNote.isEmpty()?"":" ("+lastMatchNote+")";
                        Store.log(c,"Tapping search result for "+contact+note);
                        clickNode(c,row,false); openedResult=true; sleepMs(1800); break;
                    }
                    if(!typedSearch){
                        String typed=typeText(c,contact,"Search","desc","");
                        if(isTypeFailure(typed)) return typed;
                        typedSearch=true; sleepMs(1600);
                        if(!keyboardTried){
                            keyboardTried=true;
                            key(c,"down"); sleepMs(400); key(c,"enter"); sleepMs(1600);
                            if(composerField()!=null){ openedResult=true; }
                        }
                        break;
                    }
                    if(++searchPolls>8)
                        return "Stopped: couldn't find an exact result for "+contact
                            +" in search — nothing typed or sent."+candidates();
                    sleepMs(800); break; }
                case Match.CHAT_LIST: {
                    AccessibilityNodeInfo row=contactRow(contact);
                    if(row!=null&&lastMatchTier>=3){
                        Store.log(c,"Tapping chat-list row for "+contact);
                        clickNode(c,row,false); openedResult=true; sleepMs(1800); break;
                    }
                    AccessibilityNodeInfo bar=searchEditable();
                    if(bar!=null){ clickNode(c,bar,false); sleepMs(1200); }
                    else {
                        String r=tap(c,"Search","desc",false);
                        if(r.startsWith("Couldn't find")) return r;
                        sleepMs(1200);
                    }
                    break; }
                default: { // OTHER: profile page, settings, etc.
                    if(cs.tier>=3){
                        AccessibilityNodeInfo msg=find("=Message","any",true);
                        if(msg!=null&&!searchLike(msg)){
                            Store.log(c,"On "+contact+"'s profile — tapping Message");
                            clickNode(c,msg,false); openedResult=true; sleepMs(1800); break;
                        }
                    }
                    if(backs>=3)
                        return "Stopped: Messenger is on a screen I don't recognise"
                            +" and Back didn't reach the chat list — nothing sent."
                            +candidates();
                    global(c,"back"); backs++; sleepMs(1300); break; }
            }
        }
        return "Stopped: timed out opening the conversation with "+contact
            +" — nothing typed or sent."+candidates();
    }
    static boolean isTypeFailure(String r){
        return r!=null&&(r.startsWith("Couldn't find")||r.startsWith("Stopped:")
            ||r.contains("Accessibility is"));
    }
    /** Strict pre-type / pre-send verification: the open conversation's
     *  header must verify as `contact`, otherwise stop the flow with
     *  nothing sent. Unknown header = stop, never send. If clearText
     *  (the already-typed %MSG) is sitting in a wrong chat's composer,
     *  clear it so it can't be sent by a stray tap later. */
    public static String verifyConversation(Context c,String contact,String clearText){
        if(svc()==null) return notBoundMsg(c);
        ChatState cs=null;
        for(int i=0;i<16;i++){
            cs=detectChat(contact);
            if(cs.state==Match.CHAT_CORRECT)
                return "Verified: open conversation is "+contact
                    +" (header \""+cs.header+"\")";
            sleepMs(300);
        }
        String cleared="";
        if(clearText!=null&&!clearText.trim().isEmpty()){
            AccessibilityNodeInfo comp=composerField();
            if(comp!=null&&txt(comp.getText()).contains(clearText.trim())){
                Bundle b=new Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"");
                if(comp.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b))
                    cleared=" Cleared the typed message out of that chat's box.";
            }
        }
        Store.log(c,"Verify FAILED: state="+Match.chatStateName(cs.state)
            +" header="+(cs.header==null?"?":cs.header)+" want="+contact);
        return "Stopped: open conversation isn't "+contact+" — nothing sent."
            +(cs.header==null?" No plausible header could be read."
                :" Best header candidate: \""+cs.header+"\" (tier "+cs.tier+", need 3+).")
            +cleared+topLabels(cs);
    }
    /** Screen inspector: human-readable dump of the current tree so exact
     *  labels/IDs for any app can be found and copied into steps. */
    public static String dumpTree(Context c){
        java.util.List<AccessibilityNodeInfo> rs=roots();
        if(rs.isEmpty()) return svc()==null?notBoundMsg(c):"No active window to inspect.";
        StringBuilder sb=new StringBuilder();
        int[] count={0};
        for(AccessibilityNodeInfo r:rs){
            sb.append("App: ").append(txt(r.getPackageName())).append("\n");
            dump(sb,r,0,count);
        }
        if(count[0]>=500) sb.append("… (truncated at 500 elements)\n");
        return sb.toString();
    }
    static void dump(StringBuilder sb,AccessibilityNodeInfo n,int depth,int[] count){
        if(n==null||count[0]>=500||depth>25) return;
        count[0]++;
        Rect b=new Rect(); n.getBoundsInScreen(b);
        for(int i=0;i<depth;i++) sb.append("  ");
        String cls=txt(n.getClassName());
        int dot=cls.lastIndexOf('.'); if(dot>=0) cls=cls.substring(dot+1);
        sb.append(cls);
        String t=txt(n.getText()), d=txt(n.getContentDescription()), id=txt(n.getViewIdResourceName());
        if(!t.isEmpty()) sb.append(" text=\"").append(t.replace("\n"," ")).append("\"");
        if(!d.isEmpty()) sb.append(" desc=\"").append(d.replace("\n"," ")).append("\"");
        if(!id.isEmpty()) sb.append(" id=").append(id);
        sb.append(" [").append(b.left).append(",").append(b.top).append("–")
          .append(b.right).append(",").append(b.bottom).append("]");
        if(n.isClickable()) sb.append(" clickable");
        if(n.isEditable()) sb.append(" editable");
        if(n.isScrollable()) sb.append(" scrollable");
        sb.append("\n");
        for(int i=0;i<n.getChildCount();i++) dump(sb,n.getChild(i),depth+1,count);
    }
}
