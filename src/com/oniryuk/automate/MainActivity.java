package com.oniryuk.automate;
import android.app.*; import android.content.*; import android.content.pm.*;
import android.graphics.Color; import android.graphics.Typeface; import android.graphics.drawable.GradientDrawable;
import android.os.Bundle; import android.text.InputType; import android.view.*;
import android.view.inputmethod.*; import android.widget.*;
import java.util.*;
public class MainActivity extends Activity {
    static final int BG=0xFF0A0000,CARD=0xFF1C0505,CRIM=0xFFDC143C,RED=0xFFFF3333,GOLD=0xFFD4AF37,TEXT=0xFFF5EDED,MUTED=0xFFC9A9A9,FIELD=0xFF260808;
    LinearLayout root; ScrollView scroll;
    int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density); }
    GradientDrawable bg(int color,int radius,int stroke){ GradientDrawable g=new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius)); if(stroke!=0) g.setStroke(dp(1),stroke); return g; }
    TextView tv(String s,int size,int color,boolean bold){ TextView t=new TextView(this); t.setText(s);
        t.setTextSize(size); t.setTextColor(color); if(bold)t.setTypeface(Typeface.DEFAULT_BOLD); return t; }
    Button btn(String s,int bgc,int tc){ Button b=new Button(this); b.setText(s); b.setTextSize(17);
        b.setTextColor(tc); b.setBackground(bg(bgc,14,0)); b.setAllCaps(false);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(58)); lp.setMargins(0,dp(6),0,dp(6)); b.setLayoutParams(lp);
        b.setOnClickListener(null); return b; }
    /** Every text field: Done key closes keyboard + clears focus. */
    EditText field(String hint,String val,int input){ EditText e=new EditText(this); e.setHint(hint);
        e.setHintTextColor(MUTED); e.setText(val); e.setTextColor(TEXT); e.setTextSize(18);
        e.setBackground(bg(FIELD,12,CRIM)); e.setPadding(dp(16),dp(14),dp(16),dp(14)); e.setInputType(input);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setOnEditorActionListener((v,actionId,ev)->{
            if(actionId==EditorInfo.IME_ACTION_DONE||actionId==EditorInfo.IME_ACTION_NEXT
               ||(ev!=null&&ev.getKeyCode()==KeyEvent.KEYCODE_ENTER)){ hideKeyboard(); return true; }
            return false; });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(6),0,dp(10)); e.setLayoutParams(lp); return e; }
    void hideKeyboard(){
        View v=getCurrentFocus(); if(v!=null) v.clearFocus();
        InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        View anchor=v!=null?v:root;
        if(imm!=null&&anchor!=null) imm.hideSoftInputFromWindow(anchor.getWindowToken(),0);
    }
    Spinner spinner(String[] items,int sel){ Spinner s=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,items){
            public View getView(int p,View v,ViewGroup g){ TextView t=(TextView)super.getView(p,v,g);
                t.setTextColor(TEXT); t.setTextSize(18); t.setPadding(dp(16),dp(16),dp(16),dp(16)); return t; }
            public View getDropDownView(int p,View v,ViewGroup g){ TextView t=(TextView)super.getDropDownView(p,v,g);
                t.setTextColor(TEXT); t.setTextSize(18); t.setBackgroundColor(CARD); t.setPadding(dp(16),dp(18),dp(16),dp(18)); return t; } };
        s.setAdapter(a); s.setSelection(Math.max(0,Math.min(sel,items.length-1))); s.setBackground(bg(FIELD,12,CRIM));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(60)); lp.setMargins(0,dp(6),0,dp(10)); s.setLayoutParams(lp); return s; }
    void setRoot(){ scroll=new ScrollView(this); scroll.setBackground(seigaiha());
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(56),dp(20),dp(40)); scroll.addView(root); setContentView(scroll);
        // Tap outside the focused field (or scroll) dismisses the keyboard —
        // fixes the number pad getting stuck over the editor.
        View.OnTouchListener dismiss=(v,ev)->{
            if(ev.getAction()==MotionEvent.ACTION_DOWN){
                View f=getCurrentFocus();
                if(f instanceof EditText){
                    int[] loc=new int[2]; f.getLocationOnScreen(loc);
                    float x=ev.getRawX(), y=ev.getRawY();
                    if(x<loc[0]||x>loc[0]+f.getWidth()||y<loc[1]||y>loc[1]+f.getHeight()) hideKeyboard();
                }
            }
            return false; };
        scroll.setOnTouchListener(dismiss); root.setOnTouchListener(dismiss);
    }
    protected void onCreate(Bundle b){ super.onCreate(b);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            |WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
        EngineService.start(this);
        boolean skipped=getSharedPreferences("oni",MODE_PRIVATE).getBoolean("setupSkipped",false);
        if(!setupComplete()&&!skipped) setupWizard(); else home(); }
    protected void onResume(){ super.onResume();
        EngineService.start(this);
        if(inSetup) setupWizard(); }

    // ---------- Templates ----------
    static Flow tplFlow(String name,int trig,String tv,Flow.Step... steps){
        Flow f=new Flow(); f.name=name; f.trigger=trig; f.triggerVal=tv;
        f.steps.clear(); for(Flow.Step s:steps) f.steps.add(s); f.syncLegacy(); return f; }
    static Flow.Step st(int a,String a1,String a2){ return new Flow.Step(a,a1,a2); }
    static Flow.Step st(int a,String a1){ return new Flow.Step(a,a1,""); }
    static Flow.Step st3(int a,String a1,String a2,String a3){ Flow.Step s=new Flow.Step(a,a1,a2); s.a3=a3; return s; }
    List<Object[]> templates(){
        List<Object[]> t=new ArrayList<>();
        t.add(new Object[]{"Low battery alert","Battery below 20% → notification",
            tplFlow("Low battery alert",Flow.T_BATT_BELOW,"20",st(Flow.A_NOTIF,"Battery low","Plug in soon. Battery is at %BATT%."))});
        t.add(new Object[]{"Morning greeting","8:00 AM → notification",
            tplFlow("Morning greeting",Flow.T_TIME,"08:00",st(Flow.A_NOTIF,"Good morning","New day. Let's get it. Battery %BATT%."))});
        t.add(new Object[]{"Charging notification","Charger plugged in → notification",
            tplFlow("Charging notification",Flow.T_PLUG,"",st(Flow.A_NOTIF,"Charging","Charger plugged in at %BATT%."))});
        t.add(new Object[]{"Full charge alert","Battery above 95% → you can unplug",
            tplFlow("Full charge alert",Flow.T_BATT_ABOVE,"95",st(Flow.A_NOTIF,"Almost full","Battery is at %BATT% — you can unplug."))});
        t.add(new Object[]{"Battery saver nudge","Battery below 30% → pop-up",
            tplFlow("Battery saver nudge",Flow.T_BATT_BELOW,"30",st(Flow.A_TOAST,"Battery under 30% (%BATT%) — ease up or plug in.",""))});
        t.add(new Object[]{"Unplugged warning","Charger unplugged → notification",
            tplFlow("Unplugged warning",Flow.T_UNPLUG,"",st(Flow.A_NOTIF,"Charger unplugged","Running on battery: %BATT%."))});
        t.add(new Object[]{"Nightly wind-down","10:00 PM → wind-down reminder",
            tplFlow("Nightly wind-down",Flow.T_TIME,"22:00",st(Flow.A_NOTIF,"Wind down","Screens down soon. Rest up."))});
        t.add(new Object[]{"Daily reminder","9:00 AM → reminder (edit the text)",
            tplFlow("Daily reminder",Flow.T_TIME,"09:00",st(Flow.A_NOTIF,"Reminder","Edit this text — meds, call, whatever you need."))});
        t.add(new Object[]{"Hydration reminder","Every 60 min → drink water",
            tplFlow("Hydration reminder",Flow.T_INTERVAL,"60",st(Flow.A_TOAST,"Drink some water.",""))});
        t.add(new Object[]{"Stretch break","Every 45 min → buzz + pop-up",
            tplFlow("Stretch break",Flow.T_INTERVAL,"45",st(Flow.A_VIBRATE,"",""),st(Flow.A_TOAST,"Stretch break — move around.",""))});
        t.add(new Object[]{"Low battery → Settings","Battery below 15% → open Settings",
            tplFlow("Low battery → Settings",Flow.T_BATT_BELOW,"15",st(Flow.A_OPEN_APP,"com.android.settings","Settings"))});
        t.add(new Object[]{"Storage check","6:00 PM → storage report (shell)",
            tplFlow("Storage check",Flow.T_TIME,"18:00",st(Flow.A_SHELL,"df -h /data",""))});
        // Dev templates
        Flow.Step http=st3(Flow.A_HTTP,"https://example.com","GET","RESP");
        Flow.Step alert=st(Flow.A_NOTIF,"Site check failed","Response: %RESP"); alert.cond=Flow.C_VAR_CONTAINS; alert.condVal="RESP=ERROR";
        t.add(new Object[]{"DEV: HTTP health check","Every 30 min → GET a site, alert if down",
            tplFlow("HTTP health check",Flow.T_INTERVAL,"30",http,alert)});
        t.add(new Object[]{"DEV: Battery log (Termux)","Every 60 min → append %BATT to a Termux file",
            tplFlow("Battery log",Flow.T_INTERVAL,"60",
                st(Flow.A_TERMUX,"/data/data/com.termux/files/usr/bin/bash","-c echo %DATE %TIME %BATT >> ~/sync/battery.log"))});
        t.add(new Object[]{"DEV: Morning oni report","8:05 AM → Termux oni report + notification",
            tplFlow("Morning oni report",Flow.T_TIME,"08:05",
                st(Flow.A_TERMUX,"/data/data/com.termux/files/usr/bin/bash","-c oni > ~/sync/oni-morning.txt"),
                st(Flow.A_DELAY,"3",""),
                st(Flow.A_NOTIF,"oni report saved","~/sync/oni-morning.txt — battery %BATT%."))});
        t.add(new Object[]{"DEV: Clipboard timestamp","Charger plugged in → copy date/time/battery",
            tplFlow("Clipboard timestamp",Flow.T_PLUG,"",st(Flow.A_CLIP,"%DATE %TIME battery %BATT%",""))});
        // 3.0 UI-automation templates (need Accessibility + Notification access)
        // Verified navigation (3.6): Open-conversation detects the
        // Messenger state — already in their chat (skip search), in
        // someone else's chat (Back out, never type there), search,
        // chat list, profile — and returns only when the header
        // verifies as the contact. Verify steps re-check the header
        // before typing and again before sending; mismatch/unknown
        // stops the flow with nothing sent.
        Flow.Step tapSendIfLeft=st(Flow.A_TAP_DESC,"Send");
        tapSendIfLeft.cond=Flow.C_VAR_EQUALS; tapSendIfLeft.condVal="FOUND=yes";
        t.add(new Object[]{"Message someone + wait for reply","Verified: finds the right chat from any Messenger screen, checks the header before typing + sending",
            tplFlow("Message someone + wait for reply",Flow.T_TIME,"09:00",
                st3(Flow.A_SETVAR,"MSG","YOUR MESSAGE HERE",""),   // 1
                st(Flow.A_OPEN_APP,"com.facebook.orca","Messenger"),                  // 2
                st3(Flow.A_WAIT_APP,"com.facebook.orca","15",""),                     // 3
                st(Flow.A_OPEN_CHAT,"CONTACT NAME HERE",""),                          // 4 state machine
                st(Flow.A_VERIFY_CHAT,"CONTACT NAME HERE",""),                        // 5 before typing
                st(Flow.A_TYPE,"%MSG","desc:Message"),                                // 6
                st(Flow.A_VERIFY_CHAT,"CONTACT NAME HERE","%MSG"),                    // 7 before sending
                st(Flow.A_KEY,"enter",""),                                            // 8 send via keyboard
                st3(Flow.A_WAIT_TEXT,"Send","2","desc?"),                             // 9 still there?
                tapSendIfLeft,                                                        // 10 tap Send only if Enter didn't
                st3(Flow.A_WAIT_NOTIF,"com.facebook.orca","600","REPLY"),             // 11
                st(Flow.A_TTS,"Reply received: %NOTIF_TEXT",""),                      // 12
                st(Flow.A_NOTIF,"They replied","%NOTIF_TITLE: %NOTIF_TEXT"))});      // 13
        t.add(new Object[]{"When they reply, do this","Notification from an app → speak it",
            tplFlow("When they reply, do this",Flow.T_NOTIFICATION,"com.facebook.orca|",
                st(Flow.A_TTS,"Message from %NOTIF_TITLE: %NOTIF_TEXT",""))});
        t.add(new Object[]{"App login (fill in yourself)","Open app → username → password → Log in",
            tplFlow("App login",Flow.T_TIME,"09:00",
                st3(Flow.A_SETVAR,"USERNAME","your-username-here",""),
                st(Flow.A_OPEN_APP,"com.example.app","Pick your app"),
                st3(Flow.A_WAIT_APP,"com.example.app","15",""),
                st(Flow.A_DELAY,"2",""),
                st(Flow.A_TAP_TEXT,"Username"),
                st(Flow.A_TYPE,"%USERNAME",""),
                st(Flow.A_TAP_TEXT,"Password"),
                st(Flow.A_TYPE,"%PASSWORD",""),
                st(Flow.A_TAP_TEXT,"Log in"))});
        t.add(new Object[]{"Night settings","10:30 PM → DND on, dim screen, low volume",
            tplFlow("Night settings",Flow.T_TIME,"22:30",
                st(Flow.A_DND,"on",""),
                st(Flow.A_BRIGHTNESS,"15",""),
                st(Flow.A_VOLUME,"media","20"))});
        t.add(new Object[]{"Headphones → music","Headphones plugged in → open Spotify",
            tplFlow("Headphones → music",Flow.T_HEADPHONES,"",
                st(Flow.A_OPEN_APP,"com.spotify.music","Spotify"))});
        t.add(new Object[]{"Unlock greeting","Phone unlocked → pop-up with battery",
            tplFlow("Unlock greeting",Flow.T_UNLOCK,"",
                st(Flow.A_TOAST,"Unlocked. Battery %BATT%.",""))});
        return t;
    }

    boolean placeholderDialog(Flow f){
        java.util.List<String> ph=Actions.placeholders(f);
        if(ph.isEmpty()) return false;
        new android.app.AlertDialog.Builder(this)
            .setTitle("Fill these in first")
            .setMessage(String.join("\n",ph)+"\n\nEdit those steps, then Test again.")
            .setPositiveButton("OK",null).show();
        return true;
    }
    // ---------- Japanese texture: seigaiha waves over sumi black ----------
    android.graphics.drawable.Drawable seigaiha(){
        return new android.graphics.drawable.Drawable(){
            public void draw(android.graphics.Canvas c){
                android.graphics.Rect b=getBounds();
                android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                p.setColor(BG); c.drawRect(b,p);
                // soft crimson glow top, like a rising sun behind washi
                android.graphics.RadialGradient glow=new android.graphics.RadialGradient(
                    b.width()*0.85f,-b.height()*0.05f,b.width()*0.9f,
                    0x55DC143C,0x00000000,android.graphics.Shader.TileMode.CLAMP);
                p.setShader(glow); c.drawRect(b,p); p.setShader(null);
                // seigaiha: overlapping concentric wave arcs
                int r=dp(46);
                p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(dp(1));
                for(int row=0;row*r/2<b.height()+r;row++){
                    int y=row*r/2; int off=(row%2==0)?0:r;
                    for(int x=-r;x<b.width()+r;x+=2*r){
                        for(int k=4;k>=1;k--){
                            p.setColor(k%2==0?0x14D4AF37:0x10DC143C);
                            c.drawCircle(x+off,y,r*k/4f,p);
                        }
                    }
                }
                // faint asanoha-style gold specks
                p.setStyle(android.graphics.Paint.Style.FILL); p.setColor(0x18D4AF37);
                for(int i=0;i<90;i++){ float x=(i*137)%Math.max(1,b.width());
                    float y=(i*269)%Math.max(1,b.height()); c.drawCircle(x,y,dp(1),p); }
            }
            public void setAlpha(int a){}
            public void setColorFilter(android.graphics.ColorFilter f){}
            public int getOpacity(){ return android.graphics.PixelFormat.OPAQUE; }
        };
    }
    LinearLayout cardBox(){
        LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(bg(0xE61C0505,20,0xFF5A2A1A));
        card.setPadding(dp(18),dp(16),dp(18),dp(16));
        card.setElevation(dp(3));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,dp(5),0,dp(5)); card.setLayoutParams(lp); return card;
    }
    int homeTab=0;
    void home(){ hideKeyboard();
        // Fixed header + tab bar; only the list window below scrolls.
        LinearLayout shell=new LinearLayout(this); shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(seigaiha());
        shell.setPadding(dp(20),dp(48),dp(20),dp(12));
        LinearLayout titleRow=new LinearLayout(this); titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=tv("絡繰  KARAKURI",27,RED,true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        title.setLetterSpacing(0.08f);
        titleRow.addView(title);
        TextView seal=tv("鬼",20,Color.WHITE,true);
        seal.setBackground(bg(CRIM,8,0)); seal.setPadding(dp(10),dp(4),dp(10),dp(6));
        titleRow.addView(seal);
        shell.addView(titleRow);
        shell.addView(tv("Your phone, on strings. Your flows. Your rules.",14,MUTED,false));
        Button add=btn("＋  New flow",CRIM,Color.WHITE);
        add.setTextSize(18);
        add.setOnClickListener(v->editor(new Flow(),true)); shell.addView(add);
        // Tab bar
        String[] tabs={"My flows","Templates","More"};
        LinearLayout tabRow=new LinearLayout(this); tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setBackground(bg(0xCC260808,16,0xFF5A2A1A)); tabRow.setPadding(dp(4),dp(4),dp(4),dp(4));
        LinearLayout.LayoutParams trlp=new LinearLayout.LayoutParams(-1,-2);
        trlp.setMargins(0,dp(4),0,dp(8)); tabRow.setLayoutParams(trlp);
        final Button[] tabBtns=new Button[tabs.length];
        // Scrolling window for the automation list
        ScrollView listScroll=new ScrollView(this);
        listScroll.setVerticalScrollBarEnabled(true);
        listScroll.setScrollbarFadingEnabled(false);
        listScroll.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0,0,0,dp(24));
        listScroll.addView(list);
        Runnable[] render=new Runnable[1];
        render[0]=()->{
            for(int i=0;i<tabs.length;i++){
                boolean sel=i==homeTab;
                tabBtns[i].setBackground(bg(sel?CRIM:0x00000000,12,0));
                tabBtns[i].setTextColor(sel?Color.WHITE:MUTED);
            }
            list.removeAllViews(); listScroll.scrollTo(0,0);
            if(homeTab==0) renderFlows(list);
            else if(homeTab==1) renderTemplates(list);
            else renderMore(list);
        };
        for(int i=0;i<tabs.length;i++){ final int idx=i;
            Button t=new Button(this); t.setText(tabs[i]); t.setTextSize(16); t.setAllCaps(false);
            t.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1));
            t.setOnClickListener(v->{ homeTab=idx; render[0].run(); });
            tabBtns[i]=t; tabRow.addView(t);
        }
        shell.addView(tabRow);
        shell.addView(listScroll);
        root=list; scroll=listScroll;
        setContentView(shell);
        render[0].run();
    }
    void renderFlows(LinearLayout list){
        List<Flow> flows=Store.flows(this);
        if(flows.isEmpty()){
            LinearLayout card=cardBox();
            card.addView(tv("No flows yet",19,GOLD,true));
            card.addView(tv("Tap ＋ New flow, or start from a template — nothing runs until you save it.",15,MUTED,false));
            list.addView(card); tipButton(list); return;
        }
        tipButton(list);
        int on=0; for(Flow f:flows) if(f.enabled) on++;
        list.addView(tv(flows.size()+" flow"+(flows.size()==1?"":"s")+"  ·  "+on+" on",14,MUTED,false));
        for(Flow f:flows){
            LinearLayout card=cardBox();
            LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView dot=tv(f.enabled?"●":"○",16,f.enabled?GOLD:MUTED,true);
            dot.setPadding(0,0,dp(10),0); row.addView(dot);
            TextView name=tv(f.name,19,TEXT,true);
            name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1)); row.addView(name);
            Switch sw=new Switch(this); sw.setChecked(f.enabled);
            sw.setOnCheckedChangeListener((v,onOff)->{ f.enabled=onOff; f.lastState=false; f.lastInterval=0;
                Store.upsert(this,f); EngineService.start(this);
                dot.setText(onOff?"●":"○"); dot.setTextColor(onOff?GOLD:MUTED);
                Toast.makeText(this,f.name+(onOff?" on":" off"),Toast.LENGTH_SHORT).show(); });
            row.addView(sw); card.addView(row);
            TextView sum=tv(f.summary(),15,MUTED,false); sum.setMaxLines(2); sum.setEllipsize(android.text.TextUtils.TruncateAt.END); card.addView(sum);
            if(f.trigger==Flow.T_TIME) card.addView(tv("次  "+EngineService.nextFireText(f),14,GOLD,false));
            LinearLayout btns=new LinearLayout(this); btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setPadding(0,dp(6),0,0);
            Button edit=smallBtn("Edit",GOLD); edit.setOnClickListener(v->editor(f,false));
            Button test=smallBtn("Test",TEXT);
            test.setOnClickListener(v->{ if(!placeholderDialog(f)){ String r=Actions.run(this,f);
                Store.log(this,f.name+" tested — "+r);
                Toast.makeText(this,r,Toast.LENGTH_LONG).show(); } });
            Button more=smallBtn("•••",TEXT);
            more.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(f.name)
                .setItems(new String[]{"Share to community","Duplicate","View / edit JSON","Delete"},
                    (d,w)->{ if(w==0) shareScreen(f);
                        else if(w==1){ Flow n=Flow.fromJson(f.toJson());
                            n.id=String.valueOf(System.nanoTime()); n.name=f.name+" copy";
                            n.lastState=false; n.lastInterval=0;
                            Store.upsert(this,n); EngineService.start(this); home(); }
                        else if(w==2) jsonScreen(f);
                        else confirmDelete(f); }).show());
            btns.addView(edit); btns.addView(test); btns.addView(more); card.addView(btns);
            card.setOnClickListener(v->editor(f,false));
            list.addView(card);
        }
    }
    void renderTemplates(LinearLayout list){
        tipButton(list);
        list.addView(tv("Tap one to tweak it, then Save. Nothing runs until you save it.",14,MUTED,false));
        for(Object[] tpl:templates()){
            LinearLayout card=cardBox();
            card.addView(tv((String)tpl[0],18,TEXT,true));
            card.addView(tv((String)tpl[1],14,MUTED,false));
            card.setOnClickListener(v->editor((Flow)tpl[2],true));
            list.addView(card);
        }
    }

    // ---------- Setup wizard: explanatory, shown until complete ----------
    boolean inSetup=false;
    boolean setupComplete(){
        android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
        boolean batt=pm==null||pm.isIgnoringBatteryOptimizations(getPackageName())
            ||getSharedPreferences("oni",MODE_PRIVATE).getBoolean("battOk",false);
        return KarakuriAccessibilityService.isBound()
            && KarakuriNotificationListener.isEnabled(this) && batt;
    }
    void setupWizard(){ inSetup=true; setRoot();
        boolean a11y=KarakuriAccessibilityService.isEnabled(this);
        boolean bound=KarakuriAccessibilityService.isBound();
        boolean notif=KarakuriNotificationListener.isEnabled(this);
        android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
        boolean batt=pm==null||pm.isIgnoringBatteryOptimizations(getPackageName())
            ||getSharedPreferences("oni",MODE_PRIVATE).getBoolean("battOk",false);
        root.addView(tv("絡繰  KARAKURI",28,RED,true));
        root.addView(tv("Your phone, on strings. Before your flows can pull those strings, "
            +"Karakuri needs three things Android makes you grant yourself. Here's exactly "
            +"what each one does, why it's needed, and what happens without it.",16,TEXT,false));
        root.addView(tv("Nothing is sent anywhere. No account, no tracking. "
            +"Community flows can never use these powers — only flows you make.",15,GOLD,false));

        if(!bound||!notif){
            LinearLayout c0=cardBox();
            c0.addView(tv("Installed from a download? Read this first",19,GOLD,true));
            c0.addView(tv("Android greys out Accessibility and Notification access for apps "
                +"installed from a download link — that's Android's \"restricted settings\" lock, "
                +"not Karakuri refusing. Unlock it once:\n"
                +"Settings → Apps → Karakuri → ⋮ (top right) → Allow restricted settings → "
                +"confirm with PIN/fingerprint. Then come back here and steps 1 and 2 will turn on.\n"
                +"No ⋮ option? Try turning one of them on once first (you'll get the blocked popup), "
                +"then the ⋮ menu item appears.",15,TEXT,false));
            Button appSettings=btn("Open Karakuri app settings",CARD,GOLD);
            appSettings.setOnClickListener(v->{ try{ startActivity(new Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:"+getPackageName()))); }
                catch(Exception e){ Toast.makeText(this,"Settings > Apps > Karakuri > ⋮ > Allow restricted settings",Toast.LENGTH_LONG).show(); } });
            c0.addView(appSettings);
            root.addView(c0);
        }

        LinearLayout c1=cardBox();
        c1.addView(tv((bound?"✓ ":"1. ")+"Accessibility — the hands",19,bound?GOLD:RED,true));
        c1.addView(tv("Lets your flows tap buttons, type text, scroll, and read what's on screen "
            +"inside other apps. This is how \"message someone\" finds the right chat, checks the "
            +"header so it never messages the wrong person, types, and sends.\n"
            +"Without it: flows still run (notifications, battery, time, media…), but any tap/type "
            +"step fails safe and does nothing.\n"
            +"Status: "+(bound?"ON and running ✓":a11y?"ON but not running — toggle Karakuri off, then back on":"off"),15,TEXT,false));
        if(!bound){ Button b=btn("Open Accessibility settings",CRIM,Color.WHITE);
            b.setOnClickListener(v->openA11ySettings()); c1.addView(b);
            c1.addView(tv("Then: Installed apps → Karakuri → turn it on → Allow. Come back here — this screen updates itself.",14,MUTED,false)); }
        root.addView(c1);

        LinearLayout c2=cardBox();
        c2.addView(tv((notif?"✓ ":"2. ")+"Notification access — the ears",19,notif?GOLD:RED,true));
        c2.addView(tv("Lets flows notice notifications and wait for replies — e.g. send a message, "
            +"then do something when they answer. The reply text lands in %NOTIF_TITLE / %NOTIF_TEXT "
            +"for your next steps.\n"
            +"Without it: \"wait for reply\" and notification triggers can't work.\n"
            +"Status: "+(notif?"ON ✓":"off"),15,TEXT,false));
        if(!notif){ Button b=btn("Grant Notification access",CRIM,Color.WHITE);
            b.setOnClickListener(v->openNotifSettings()); c2.addView(b);
            c2.addView(tv("Then: find Karakuri in the list → turn it on → Allow.",14,MUTED,false)); }
        root.addView(c2);

        LinearLayout c3=cardBox();
        c3.addView(tv((batt?"✓ ":"3. ")+"Unrestricted battery — staying awake",19,batt?GOLD:RED,true));
        c3.addView(tv("Phones kill background apps to save battery. If Karakuri's engine gets killed, "
            +"time and battery flows silently miss. Unrestricted battery keeps the engine alive.\n"
            +"Status: "+(batt?"unrestricted ✓":"restricted — flows may miss"),15,TEXT,false));
        if(!batt){ Button b=btn("Allow unrestricted battery",CRIM,Color.WHITE);
            b.setOnClickListener(v->{ try{ startActivity(new Intent(
                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                android.net.Uri.parse("package:"+getPackageName()))); }
                catch(Exception e){ Toast.makeText(this,"Settings > Apps > Karakuri > Battery > Unrestricted",Toast.LENGTH_LONG).show(); } });
            c3.addView(b);
            Button already=btn("I already set Unrestricted in Settings",CARD,GOLD);
            already.setOnClickListener(v->{ getSharedPreferences("oni",MODE_PRIVATE)
                .edit().putBoolean("battOk",true).apply(); setupWizard(); });
            c3.addView(already);
            c3.addView(tv("Some phones (Samsung) set this in their own battery screen where Android "
                +"can't see it — if yours already says Unrestricted, tap above and Karakuri will take your word for it.",14,MUTED,false)); }
        root.addView(c3);

        if(bound&&notif&&batt){
            root.addView(tv("All set — Karakuri has its hands, ears, and heartbeat. ✓",18,GOLD,true));
            Button go=btn("Start making flows",CRIM,Color.WHITE);
            go.setOnClickListener(v->{ inSetup=false; home(); }); root.addView(go);
        } else {
            Button check=btn("Check again",CARD,GOLD);
            check.setOnClickListener(v->setupWizard()); root.addView(check);
            Button skip=btn("Continue without finishing setup",FIELD,MUTED);
            skip.setOnClickListener(v->{ inSetup=false;
                getSharedPreferences("oni",MODE_PRIVATE).edit().putBoolean("setupSkipped",true).apply();
                home(); }); root.addView(skip);
            root.addView(tv("You can finish later in the More tab — but tap/type and wait-for-reply "
                +"flows won't work until steps 1 and 2 are on.",14,MUTED,false));
        }
    }
    void aboutCard(LinearLayout list){
        LinearLayout card=cardBox();
        String ver="?"; try{ ver=getPackageManager().getPackageInfo(getPackageName(),0).versionName; }catch(Exception e){}
        card.addView(tv("About Karakuri "+ver,18,GOLD,true));
        card.addView(tv("絡繰 — the Edo mechanical puppets. Your phone, on strings.\n"
            +"Free and open source (GPL-3.0). No ads, no tracking, no account.\n"
            +"Source: github.com/OniRyuk/oni-automate\n"
            +"Community: github.com/OniRyuk/oni-automate-community",15,TEXT,false));
        Button setup=btn("Setup checklist",CARD,GOLD);
        setup.setOnClickListener(v->setupWizard()); card.addView(setup);
        list.addView(card);
    }
    void tipButton(LinearLayout parent){
        Button tip=btn("Tip the dev  ·  CashApp $RoninRyuk",0xFF00C244,Color.WHITE);
        tip.setOnClickListener(v->{ try{
            startActivity(new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://cash.app/$RoninRyuk")));
        }catch(Exception e){ Toast.makeText(this,"Couldn't open CashApp link",Toast.LENGTH_SHORT).show(); } });
        parent.addView(tip);
        parent.addView(tv("Karakuri is free. Tips keep it that way — thank you.",13,MUTED,false));
    }
    void renderMore(LinearLayout list){
        android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
        if(pm!=null&&!pm.isIgnoringBatteryOptimizations(getPackageName())){
            LinearLayout card=cardBox();
            card.addView(tv("Battery",18,RED,true));
            card.addView(tv("Samsung may kill Karakuri's engine in the background and time flows can miss. Allow unrestricted battery to fix that.",15,TEXT,false));
            Button batt=btn("Allow unrestricted battery",CRIM,Color.WHITE);
            batt.setOnClickListener(v->{ try{ startActivity(new Intent(
                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                android.net.Uri.parse("package:"+getPackageName()))); }
                catch(Exception e){ Toast.makeText(this,"Open Settings > Apps > Karakuri > Battery > Unrestricted",Toast.LENGTH_LONG).show(); } });
            card.addView(batt); list.addView(card);
        }
        boolean a11y=KarakuriAccessibilityService.isEnabled(this);
        boolean a11yBound=KarakuriAccessibilityService.isBound();
        boolean a11yDead=a11y&&!a11yBound;
        boolean notif=KarakuriNotificationListener.isEnabled(this);
        boolean setupDismissed=getSharedPreferences("oni",MODE_PRIVATE).getBoolean("setupDismissed",false);
        if(a11yDead||((!a11y||!notif)&&!setupDismissed)){
            LinearLayout card=cardBox();
            card.addView(tv(a11yDead?"Accessibility is ON but not running":"Unlock app automation",18,a11yDead?RED:GOLD,true));
            card.addView(tv("Flows can open apps, tap buttons, type messages, and wait for replies. "
                +"That needs two permissions you grant in Settings — nothing is sent anywhere.\n"
                +"Accessibility (tap/type in apps): "+(a11yBound?"ON and running ✓":a11yDead?"ON but NOT running — toggle Karakuri off, then back on, in Settings > Accessibility > Installed apps":"off")+"\n"
                +"Notification access (wait for replies): "+(notif?"ON ✓":"off"),15,TEXT,false));
            if(!a11y||a11yDead){ Button b=btn(a11yDead?"Open Accessibility settings to toggle it":"Turn on Accessibility for Karakuri",CRIM,Color.WHITE);
                b.setOnClickListener(v->openA11ySettings()); card.addView(b); }
            if(!notif){ Button b=btn("Grant Notification access",CRIM,Color.WHITE);
                b.setOnClickListener(v->openNotifSettings()); card.addView(b); }
            Button dismiss=btn("Not now — hide this",FIELD,MUTED);
            dismiss.setOnClickListener(v->{ getSharedPreferences("oni",MODE_PRIVATE)
                .edit().putBoolean("setupDismissed",true).apply(); home(); });
            card.addView(dismiss); list.addView(card);
        }

        { LinearLayout card=cardBox();
          LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
          row.setGravity(Gravity.CENTER_VERTICAL);
          TextView t=tv("Wake + swipe unlock",18,TEXT,true);
          t.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1)); row.addView(t);
          Switch sw=new Switch(this);
          sw.setChecked(getSharedPreferences("oni",MODE_PRIVATE).getBoolean("wakeSwipe",false));
          sw.setOnCheckedChangeListener((v,on)->{
              getSharedPreferences("oni",MODE_PRIVATE).edit().putBoolean("wakeSwipe",on).apply();
              Toast.makeText(this,"Wake + swipe "+(on?"ON — flows will wake the phone and swipe past a swipe-only lock":"OFF"),Toast.LENGTH_LONG).show(); });
          row.addView(sw); card.addView(row);
          card.addView(tv("Off by default. When on, a flow with screen steps wakes the phone and swipes up to dismiss a swipe-only lock before running. "
              +"It cannot and will not get past a PIN, pattern, or fingerprint — with a secure lock the flow just fails safe, nothing sent.",14,MUTED,false));
          list.addView(card); }
        tipButton(list);
        Button comm=btn("Community flows",CRIM,Color.WHITE); comm.setOnClickListener(v->communityScreen()); list.addView(comm);
        Button submit=btn("Submit a flow for review",0xE61C0505,GOLD); submit.setOnClickListener(v->submitScreen()); list.addView(submit);
        Button inbox=btn("Inbox — submissions & mail",0xE61C0505,GOLD); inbox.setOnClickListener(v->inboxScreen()); list.addView(inbox);
        aboutCard(list);
        Button log=btn("Activity log",0xE61C0505,GOLD); log.setOnClickListener(v->logScreen()); list.addView(log);
        Button dev=btn("Advanced / Dev tools",0xE61C0505,GOLD); dev.setOnClickListener(v->devScreen()); list.addView(dev);
        list.addView(tv("The engine runs quietly in the background and restarts after reboot.",14,MUTED,false));
    }
    Button smallBtn(String s,int tc){ Button b=btn(s,FIELD,tc);
        b.setLayoutParams(new LinearLayout.LayoutParams(0,dp(52),1)); return b; }
    void confirmDelete(Flow f){ new AlertDialog.Builder(this).setTitle("Delete flow?")
        .setMessage("\""+f.name+"\" will be removed.")
        .setPositiveButton("Delete",(d,w)->{ Store.delete(this,f.id); EngineService.start(this); home(); })
        .setNegativeButton("Keep it",null).show(); }

    void openA11ySettings(){
        Toast.makeText(this,"Find Karakuri in the list, tap it, turn it on",Toast.LENGTH_LONG).show();
        try{ startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        catch(Exception e){ Toast.makeText(this,"Open Settings > Accessibility > Installed apps > Karakuri",Toast.LENGTH_LONG).show(); }
    }
    void openNotifSettings(){
        Toast.makeText(this,"Find Karakuri and allow notification access",Toast.LENGTH_LONG).show();
        try{ startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
        catch(Exception e){ Toast.makeText(this,"Open Settings > Notifications > Notification access",Toast.LENGTH_LONG).show(); }
    }
    void setupScreen(){ setRoot();
        root.addView(tv("App automation setup",26,RED,true));
        boolean a11y=KarakuriAccessibilityService.isEnabled(this);
        boolean a11yBound=KarakuriAccessibilityService.isBound();
        boolean notif=KarakuriNotificationListener.isEnabled(this);
        root.addView(tv("Accessibility — "+(a11yBound?"ON and running ✓":a11y?"ON but NOT running":"OFF"),19,a11yBound?GOLD:RED,true));
        if(a11y&&!a11yBound) root.addView(tv("Android left it switched on but dead (usually after an app update). "
            +"Toggle Karakuri OFF, then back ON, in Settings > Accessibility > Installed apps > Karakuri.",15,RED,false));
        root.addView(tv("Lets flows see what's on screen in other apps and tap/type/scroll for you: "
            +"open Messenger, tap the message box, write, send. It only does what your own flows say. "
            +"Screen text stays on this phone — it only lands in a variable or the activity log when a step asks for it. "
            +"Community flows can never use these steps.",15,TEXT,false));
        Button b1=btn("Open Accessibility settings",CRIM,Color.WHITE);
        b1.setOnClickListener(v->openA11ySettings()); root.addView(b1);
        root.addView(tv("Tap path: Settings > Accessibility > Installed apps > Karakuri > Use Karakuri > Allow. "
            +"Samsung may ask you to confirm it's you.",14,MUTED,false));
        root.addView(tv("Notification access — "+(notif?"ON ✓":"OFF"),19,notif?GOLD:RED,true));
        root.addView(tv("Lets flows wait for a reply and react when a notification arrives "
            +"(\u201cwhen responded to, do this\u201d). Notification text goes into %NOTIF_TITLE / %NOTIF_TEXT "
            +"for your flow to use. Nothing leaves the phone.",15,TEXT,false));
        Button b2=btn("Open Notification access settings",CRIM,Color.WHITE);
        b2.setOnClickListener(v->openNotifSettings()); root.addView(b2);
        root.addView(tv("Modify system settings — "+(android.provider.Settings.System.canWrite(this)?"ON ✓":"OFF"),19,GOLD,true));
        root.addView(tv("Needed for brightness, screen timeout, and rotation-lock steps.",15,TEXT,false));
        Button b3=btn("Grant Modify system settings",CARD,GOLD);
        b3.setOnClickListener(v->{ try{ startActivity(new Intent(
            android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
            android.net.Uri.parse("package:"+getPackageName()))); }
            catch(Exception e){ Toast.makeText(this,"Couldn't open that screen",Toast.LENGTH_SHORT).show(); } });
        root.addView(b3);
        Button b4=btn("Grant Nearby devices (Bluetooth steps)",CARD,GOLD);
        b4.setOnClickListener(v->requestPermissions(
            new String[]{android.Manifest.permission.BLUETOOTH_CONNECT},2));
        root.addView(b4);
        Button refresh=btn("Refresh status",CARD,TEXT);
        refresh.setOnClickListener(v->setupScreen()); root.addView(refresh);
        Button back=btn("Back",FIELD,TEXT); back.setOnClickListener(v->home()); root.addView(back);
    }
    void inspectorScreen(){ setRoot();
        root.addView(tv("Screen inspector",26,RED,true));
        root.addView(tv("See every label, description, and ID on the current screen — that's how you find the exact "
            +"words for Tap/Type steps in any app. Tap capture, switch to the app you want to inspect, "
            +"wait for the buzz, then come back here.",15,TEXT,false));
        if(!KarakuriAccessibilityService.isBound()){
            root.addView(tv(KarakuriAccessibilityService.isEnabled(this)
                ?"Accessibility is ON but not running — toggle Karakuri off, then back on, in Settings > Accessibility > Installed apps."
                :"Accessibility is OFF — turn it on first (setup screen).",16,RED,true));
            Button b=btn("Open setup",CRIM,Color.WHITE); b.setOnClickListener(v->setupScreen()); root.addView(b);
        }
        Button cap=btn("Capture screen in 5 seconds",CRIM,Color.WHITE);
        cap.setOnClickListener(v->{
            Toast.makeText(this,"Switch to the app now — capturing in 5s",Toast.LENGTH_LONG).show();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
                String dump=Ui.dumpTree(this);
                getSharedPreferences("oni",MODE_PRIVATE).edit().putString("inspectorDump",dump).apply();
                Store.log(this,"Screen inspector captured ("+dump.length()+" chars)");
                android.os.Vibrator vib=(android.os.Vibrator)getSystemService(VIBRATOR_SERVICE);
                if(vib!=null) vib.vibrate(android.os.VibrationEffect.createOneShot(200,
                    android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                Actions.notify(this,"Screen captured","Open Karakuri > Dev tools > Screen inspector to see the labels.");
            },5000);
        });
        root.addView(cap);
        String dump=getSharedPreferences("oni",MODE_PRIVATE).getString("inspectorDump","");
        if(!dump.isEmpty()){
            root.addView(tv("Last capture",18,GOLD,true));
            TextView t=tv(dump,13,TEXT,false); t.setTextIsSelectable(true); root.addView(t);
            Button copy=btn("Copy capture",CARD,GOLD);
            copy.setOnClickListener(v->{ ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Karakuri inspector",dump));
                Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show(); });
            root.addView(copy);
        }
        Button back=btn("Back",FIELD,TEXT); back.setOnClickListener(v->devScreen()); root.addView(back);
    }
    void logScreen(){ setRoot();
        root.addView(tv("Activity log",26,RED,true));
        root.addView(tv("Per-step results, timing, and variable values.",14,MUTED,false));
        List<String> logs=Store.logs(this);
        if(logs.isEmpty()) root.addView(tv("Nothing yet. When a flow fires, it shows up here.",16,MUTED,false));
        for(String s:logs){ TextView t=tv(s,15,TEXT,false); t.setPadding(0,dp(8),0,dp(8)); root.addView(t); }
        Button clear=btn("Clear log",CARD,RED);
        clear.setOnClickListener(v->{ Store.clearLog(this); logScreen(); }); root.addView(clear);
        Button back=btn("Back",CRIM,Color.WHITE); back.setOnClickListener(v->home()); root.addView(back);
    }

    // ---------- Editor (multi-step) ----------
    static class Holder { Spinner act,cond,pick; EditText a1,a2,a3,condVal; List<String[]> apps=new ArrayList<>(); }
    void editor(Flow orig,boolean isNew){
        final Flow work=Flow.fromJson(orig.toJson()); work.id=orig.id; work.enabled=orig.enabled;
        setRoot();
        root.addView(tv(isNew?"New flow":"Edit flow",26,RED,true));
        root.addView(tv("Name",16,GOLD,true));
        EditText name=field("e.g. Low battery alert",work.name,InputType.TYPE_CLASS_TEXT); root.addView(name);
        root.addView(tv("When this happens…",16,GOLD,true));
        Spinner trig=spinner(Flow.TRIGGERS,work.trigger); root.addView(trig);
        LinearLayout trigFields=new LinearLayout(this); trigFields.setOrientation(LinearLayout.VERTICAL); root.addView(trigFields);
        final EditText[] trigVal=new EditText[1];
        final boolean[] building={true};
        Runnable buildTrig=()->{ trigFields.removeAllViews(); trigVal[0]=null; int t=trig.getSelectedItemPosition();
            String cur=work.trigger==t?work.triggerVal:"";
            switch(t){
                case Flow.T_TIME: {
                    trigVal[0]=field("Time, 24-hour HH:MM",cur.isEmpty()?"08:00":cur,
                        InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_TIME);
                    trigFields.addView(trigVal[0]);
                    Button pick=btn("Pick time…",CARD,GOLD);
                    pick.setOnClickListener(v->{ hideKeyboard();
                        String cur2=trigVal[0].getText().toString().trim();
                        int hh=8,mm=0; try{ String[] p=cur2.split(":"); hh=Integer.parseInt(p[0]); mm=Integer.parseInt(p[1]); }catch(Exception e){}
                        new TimePickerDialog(this,(tp,h,m)->trigVal[0].setText(
                            String.format(Locale.US,"%02d:%02d",h,m)),hh,mm,true).show(); });
                    trigFields.addView(pick); break; }
                case Flow.T_BATT_BELOW: case Flow.T_BATT_ABOVE:
                    trigVal[0]=field("Battery percent  (e.g. 20)",cur.isEmpty()?"20":cur,InputType.TYPE_CLASS_NUMBER);
                    trigFields.addView(trigVal[0]); break;
                case Flow.T_INTERVAL:
                    trigVal[0]=field("Every how many minutes?  (e.g. 30)",cur.isEmpty()?"30":cur,InputType.TYPE_CLASS_NUMBER);
                    trigFields.addView(trigVal[0]); break;
                case Flow.T_WIFI_ON:
                    trigVal[0]=field("Wi-Fi name contains… (optional)",cur,InputType.TYPE_CLASS_TEXT);
                    trigFields.addView(trigVal[0]);
                    trigFields.addView(tv("Leave blank for any Wi-Fi. Android may hide the name without location permission — then it fires for any network.",14,MUTED,false)); break;
                case Flow.T_APP_OPEN: {
                    trigVal[0]=field("App package  (e.g. com.spotify.music)",cur,InputType.TYPE_CLASS_TEXT);
                    trigFields.addView(trigVal[0]);
                    trigFields.addView(tv("Works best with Accessibility on (instant). Otherwise needs Usage access. Package example: com.spotify.music — the Screen inspector shows the package at the top.",14,MUTED,false));
                    Button grant=btn("Open Usage access settings",CARD,GOLD);
                    grant.setOnClickListener(v->{ hideKeyboard();
                        try{ startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                        catch(Exception e){ Toast.makeText(this,"Couldn't open settings",Toast.LENGTH_SHORT).show(); } });
                    trigFields.addView(grant); break; }
                case Flow.T_NOTIFICATION:
                    trigVal[0]=field("App package and/or words  (e.g. com.facebook.orca|hello)",cur,InputType.TYPE_CLASS_TEXT);
                    trigFields.addView(trigVal[0]);
                    trigFields.addView(tv("Format: package|words — either side can be blank. "
                        +"The reply lands in %NOTIF_APP, %NOTIF_TITLE, %NOTIF_TEXT. "
                        +"Needs Notification access (Dev tools > setup). This is the \u201cwhen responded to, do this\u201d trigger.",14,MUTED,false)); break;
                default: trigFields.addView(tv("No settings needed for this one.",15,MUTED,false));
            } };
        trig.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){ if(!building[0]){ hideKeyboard(); buildTrig.run(); } }
            public void onNothingSelected(AdapterView<?> p){} });
        buildTrig.run();

        root.addView(tv("…do this (steps run in order)",16,GOLD,true));
        LinearLayout stepsBox=new LinearLayout(this); stepsBox.setOrientation(LinearLayout.VERTICAL); root.addView(stepsBox);
        final List<Holder> holders=new ArrayList<>();

        java.util.function.Supplier<Flow> collect=()->{
            work.name=name.getText().toString().trim(); if(work.name.isEmpty()) work.name="My flow";
            work.trigger=trig.getSelectedItemPosition();
            work.triggerVal=trigVal[0]!=null?trigVal[0].getText().toString().trim():"";
            if(work.trigger==Flow.T_TIME){ int mins=EngineService.parseTime(work.triggerVal);
                work.triggerVal=mins<0?"08:00":String.format(Locale.US,"%02d:%02d",mins/60,mins%60); }
            List<Flow.Step> steps=new ArrayList<>();
            for(Holder hd:holders){ Flow.Step s=new Flow.Step();
                s.action=hd.act.getSelectedItemPosition();
                s.cond=hd.cond!=null?hd.cond.getSelectedItemPosition():0;
                s.condVal=hd.condVal!=null?hd.condVal.getText().toString().trim():"";
                if(s.action==Flow.A_OPEN_APP&&hd.pick!=null&&!hd.apps.isEmpty()){
                    String[] sel=hd.apps.get(hd.pick.getSelectedItemPosition()); s.a1=sel[0]; s.a2=sel[1]; }
                else if(s.action==Flow.A_FLASH&&hd.pick!=null) s.a1=(String)hd.pick.getSelectedItem();
                else if(s.action==Flow.A_VOLUME&&hd.pick!=null){ s.a1=(String)hd.pick.getSelectedItem();
                    s.a2=hd.a2!=null?hd.a2.getText().toString().trim():"50"; }
                else if(s.action==Flow.A_DND&&hd.pick!=null) s.a1=(String)hd.pick.getSelectedItem();
                else if((s.action==Flow.A_SCROLL||s.action==Flow.A_SWIPE||s.action==Flow.A_GLOBAL
                        ||s.action==Flow.A_OPEN_SETTINGS||s.action==Flow.A_KEY||s.action==Flow.A_MEDIA
                        ||s.action==Flow.A_RINGER||s.action==Flow.A_PANEL)&&hd.pick!=null)
                    s.a1=(String)hd.pick.getSelectedItem();
                else if((s.action==Flow.A_DEVICE_INFO||s.action==Flow.A_TEXT)&&hd.pick!=null){
                    if(s.action==Flow.A_TEXT) s.a1=hd.a1!=null?hd.a1.getText().toString().trim():"";
                    s.a2=(String)hd.pick.getSelectedItem();
                    if(s.action==Flow.A_DEVICE_INFO) s.a1=s.a2; }
                else if(s.action==Flow.A_SETTINGS_TOGGLE&&hd.pick!=null){
                    s.a1=(String)hd.pick.getSelectedItem();
                    s.a2=hd.a2!=null?hd.a2.getText().toString().trim():"on"; }
                else if(s.action==Flow.A_LONG_TAP&&hd.pick!=null){
                    s.a1=hd.a1!=null?hd.a1.getText().toString().trim():"";
                    s.a2=(String)hd.pick.getSelectedItem(); }
                else if(s.action==Flow.A_READ_TEXT&&hd.pick!=null){
                    s.a1=hd.a1!=null?hd.a1.getText().toString().trim():"";
                    s.a2=(String)hd.pick.getSelectedItem(); }
                else { s.a1=hd.a1!=null?hd.a1.getText().toString().trim():"";
                       s.a2=hd.a2!=null?hd.a2.getText().toString().trim():""; }
                s.a3=hd.a3!=null?hd.a3.getText().toString().trim():"";
                steps.add(s); }
            if(steps.isEmpty()) steps.add(new Flow.Step());
            work.steps=steps; work.syncLegacy(); return work; };

        final Runnable[] buildSteps=new Runnable[1];
        buildSteps[0]=()->{ building[0]=true; stepsBox.removeAllViews(); holders.clear();
            for(int idx=0;idx<work.steps.size();idx++){ final int i=idx; Flow.Step s=work.steps.get(i);
                LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(bg(CARD,16,0xFF4A0D0D)); card.setPadding(dp(16),dp(12),dp(16),dp(12));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(6),0,dp(6)); card.setLayoutParams(lp);
                card.addView(tv("Step "+(i+1)+"  ·  "+s.summary(),16,GOLD,true));
                Holder hd=new Holder(); holders.add(hd);
                hd.act=spinner(Flow.ACTIONS,s.action); card.addView(hd.act);
                LinearLayout fields=new LinearLayout(this); fields.setOrientation(LinearLayout.VERTICAL); card.addView(fields);
                buildStepFields(fields,hd,s);
                hd.act.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                    public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                        if(building[0]) return; hideKeyboard();
                        Flow.Step cur=work.steps.get(i); cur.action=pos;
                        fields.removeAllViews(); buildStepFields(fields,hd,cur); }
                    public void onNothingSelected(AdapterView<?> p){} });
                card.addView(tv("Run this step…",15,GOLD,true));
                hd.cond=spinner(Flow.CONDITIONS,s.cond); card.addView(hd.cond);
                hd.condVal=field("Condition value",s.condVal,InputType.TYPE_CLASS_TEXT); card.addView(hd.condVal);
                Runnable condVis=()->hd.condVal.setVisibility(
                    hd.cond.getSelectedItemPosition()==0?View.GONE:View.VISIBLE);
                hd.cond.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                    public void onItemSelected(AdapterView<?> p,View v,int pos,long id){ condVis.run(); }
                    public void onNothingSelected(AdapterView<?> p){} });
                condVis.run();
                LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
                Button up=smallBtn("↑ Up",TEXT);
                up.setOnClickListener(v->{ if(i==0)return; hideKeyboard(); collect.get();
                    Collections.swap(work.steps,i,i-1); buildSteps[0].run(); });
                Button down=smallBtn("↓ Down",TEXT);
                down.setOnClickListener(v->{ if(i>=work.steps.size()-1)return; hideKeyboard(); collect.get();
                    Collections.swap(work.steps,i,i+1); buildSteps[0].run(); });
                Button rm=smallBtn("Remove step",RED);
                rm.setOnClickListener(v->{ hideKeyboard(); collect.get();
                    if(work.steps.size()>1) work.steps.remove(i); buildSteps[0].run(); });
                row.addView(up); row.addView(down); row.addView(rm); card.addView(row);
                stepsBox.addView(card);
            }
            building[0]=false; };
        buildSteps[0].run(); building[0]=false;

        Button addStep=btn("+ Add step",CARD,GOLD);
        addStep.setOnClickListener(v->{ hideKeyboard(); collect.get(); work.steps.add(new Flow.Step()); buildSteps[0].run(); });
        root.addView(addStep);
        root.addView(tv("Variables for text/commands/URLs: %BATT %TIME %DATE %WEEKDAY %CHARGING %FLOW %MODEL %ANDROID %STORAGE_FREE_GB %RAM_FREE_MB %BATT_TEMP — plus your own from \"Set a variable\" and \"save to variable\" steps (%NAME in later steps).",14,MUTED,false));

        Button test=btn("Test now — run the steps",CARD,GOLD);
        test.setOnClickListener(v->{ hideKeyboard(); Flow n=collect.get();
            if(placeholderDialog(n)) return; String r=Actions.run(this,n);
            Store.log(this,n.name+" tested — "+r); Toast.makeText(this,r,Toast.LENGTH_LONG).show(); });
        root.addView(test);
        Button save=btn("Save flow",CRIM,Color.WHITE);
        save.setOnClickListener(v->{ hideKeyboard(); Flow n=collect.get(); Store.upsert(this,n); EngineService.start(this);
            Toast.makeText(this,"Saved: "+n.name,Toast.LENGTH_SHORT).show(); home(); });
        root.addView(save);
        if(!isNew){ Button del=btn("Delete this flow",CARD,RED);
            del.setOnClickListener(v->confirmDelete(orig)); root.addView(del); }
        Button back=btn("Back without saving",FIELD,TEXT); back.setOnClickListener(v->{ hideKeyboard(); home(); }); root.addView(back);
    }
    void buildStepFields(LinearLayout box,Holder hd,Flow.Step s){
        hd.a1=null; hd.a2=null; hd.a3=null; hd.pick=null;
        switch(s.action){
            case Flow.A_NOTIF:
                hd.a1=field("Notification title",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Notification text",s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2); break;
            case Flow.A_TOAST:
                hd.a1=field("Message to pop up",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); break;
            case Flow.A_OPEN_APP: {
                hd.apps.clear(); List<String> labels=new ArrayList<>();
                Intent q=new Intent(Intent.ACTION_MAIN); q.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> ris=getPackageManager().queryIntentActivities(q,0);
                Collections.sort(ris,(x,y)->x.loadLabel(getPackageManager()).toString().compareToIgnoreCase(y.loadLabel(getPackageManager()).toString()));
                int sel=0;
                for(ResolveInfo ri:ris){ String label=ri.loadLabel(getPackageManager()).toString();
                    String pkg=ri.activityInfo.packageName;
                    if(pkg.equals(getPackageName())) continue;
                    if(pkg.equals(s.a1)) sel=labels.size();
                    labels.add(label); hd.apps.add(new String[]{pkg,label}); }
                hd.pick=spinner(labels.toArray(new String[0]),sel); box.addView(hd.pick); break; }
            case Flow.A_URL:
                hd.a1=field("Website  (e.g. youtube.com)",s.a1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI); box.addView(hd.a1); break;
            case Flow.A_VIBRATE:
                box.addView(tv("Phone buzzes twice. No settings needed.",15,MUTED,false)); break;
            case Flow.A_FLASH:
                hd.pick=spinner(new String[]{"on","off","toggle"},
                    Math.max(0,Arrays.asList("on","off","toggle").indexOf(s.a1))); box.addView(hd.pick); break;
            case Flow.A_SHELL:
                hd.a1=field("Shell command  (e.g. df -h /data)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a3=field("Save output to variable (optional, e.g. OUT)",s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3);
                box.addView(tv("Runs in the app sandbox. Without a variable, output comes back as a notification.",14,MUTED,false)); break;
            case Flow.A_TERMUX:
                hd.a1=field("Termux program path",s.a1.isEmpty()?"/data/data/com.termux/files/usr/bin/bash":s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Arguments  (e.g. -c oni > ~/sync/report.txt)",s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2);
                box.addView(tv("Needs allow-external-apps=true in ~/.termux/termux.properties. \"-c …\" runs the rest as one shell command.",14,MUTED,false)); break;
            case Flow.A_DELAY:
                hd.a1=field("Wait how many seconds?",s.a1.isEmpty()?"5":s.a1,InputType.TYPE_CLASS_NUMBER); box.addView(hd.a1); break;
            case Flow.A_SETVAR:
                hd.a1=field("Variable name  (e.g. MSG)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Value  (can use %BATT etc.)",s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2); break;
            case Flow.A_HTTP:
                hd.a1=field("URL  (https://…)",s.a1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI); box.addView(hd.a1);
                hd.a2=field("GET  — or —  POST body text",s.a2.isEmpty()?"GET":s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2);
                hd.a3=field("Save response to variable (optional, e.g. RESP)",s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3);
                box.addView(tv("10s timeout. Failures save as \"ERROR …\" so a later step can check %RESP contains ERROR.",14,MUTED,false)); break;
            case Flow.A_CLIP:
                hd.a1=field("Text to copy  (can use %DATE %BATT…)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); break;
            case Flow.A_VOLUME:
                hd.pick=spinner(new String[]{"media","ring","notification","alarm"},
                    Math.max(0,Arrays.asList("media","ring","notification","alarm").indexOf(s.a1))); box.addView(hd.pick);
                hd.a2=field("Volume percent 0–100",s.a2.isEmpty()?"50":s.a2,InputType.TYPE_CLASS_NUMBER); box.addView(hd.a2); break;
            case Flow.A_TTS:
                hd.a1=field("Text to speak",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); break;
            case Flow.A_RUNFLOW:
                hd.a1=field("Flow name to run",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); break;
            case Flow.A_DND:
                hd.pick=spinner(new String[]{"on","off"},s.a1.equals("on")?0:1); box.addView(hd.pick);
                box.addView(tv("Needs Do Not Disturb access granted to Karakuri in Settings.",14,MUTED,false)); break;
            case Flow.A_WAIT_APP:
                hd.a1=field("App package  (e.g. com.facebook.orca)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Wait up to how many seconds?",s.a2.isEmpty()?"15":s.a2,InputType.TYPE_CLASS_NUMBER); box.addView(hd.a2);
                hd.a3=field("Save yes/no to variable (optional)",s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3);
                box.addView(tv("Needs Accessibility on. Pauses the flow until that app is in front.",14,MUTED,false)); break;
            case Flow.A_WAIT_TEXT:
                hd.a1=field("Text to wait for  (=exact, or plain = contains)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Wait up to how many seconds?",s.a2.isEmpty()?"15":s.a2,InputType.TYPE_CLASS_NUMBER); box.addView(hd.a2);
                hd.a3=field("Match: any / text / desc / id  (add ? = optional probe)",s.a3.isEmpty()?"any":s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3);
                box.addView(tv("Sets %FOUND to yes/no and %FOUND_TEXT to what matched. \"any?\" probes without stopping the flow — branch with a conditional Jump step.",14,MUTED,false)); break;
            case Flow.A_TAP_TEXT:
                hd.a1=field("Visible text to tap  (e.g. Send, =Send for exact)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                box.addView(tv("Needs Accessibility. Find exact labels with Dev tools > Screen inspector.",14,MUTED,false)); break;
            case Flow.A_TAP_DESC:
                hd.a1=field("Description to tap  (e.g. Send, Message, Search)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                box.addView(tv("Icon buttons usually have a description, not visible text. Screen inspector shows both.",14,MUTED,false)); break;
            case Flow.A_TAP_ID:
                hd.a1=field("View ID  (e.g. com.app:id/send_button)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); break;
            case Flow.A_LONG_TAP:
                hd.a1=field("Text / description / ID to long-press",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.pick=spinner(new String[]{"any","text","desc","id"},
                    Math.max(0,Arrays.asList("any","text","desc","id").indexOf(s.a2))); box.addView(hd.pick); break;
            case Flow.A_TAP_XY:
                hd.a1=field("Position % across,down  (e.g. 50,75)",s.a1.isEmpty()?"50,50":s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                box.addView(tv("Last resort when there's no label. 0,0 is top-left, 100,100 bottom-right.",14,MUTED,false)); break;
            case Flow.A_TYPE:
                hd.a1=field("Text to type  (can use %MSG etc.)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Into field (optional: label, desc:Message, id:…)",s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2);
                box.addView(tv("Blank = whatever field is focused (tap the message box first). "
                    +"NEVER hardcode a password in a flow or share a flow that has one — use %PASSWORD set by you, personal flows only.",14,RED,false)); break;
            case Flow.A_CLEAR:
                hd.a1=field("Field to clear (optional, blank = focused)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); break;
            case Flow.A_SCROLL:
                hd.pick=spinner(new String[]{"down","up"},s.a1.equals("up")?1:0); box.addView(hd.pick); break;
            case Flow.A_SWIPE:
                hd.pick=spinner(new String[]{"up","down","left","right"},
                    Math.max(0,Arrays.asList("up","down","left","right").indexOf(s.a1))); box.addView(hd.pick);
                box.addView(tv("For custom coordinates, edit the flow JSON: \u201cx1,y1,x2,y2\u201d percents.",14,MUTED,false)); break;
            case Flow.A_GLOBAL:
                hd.pick=spinner(new String[]{"back","home","recents","notifications","quick settings","hide keyboard"},
                    Math.max(0,Arrays.asList("back","home","recents","notifications","quick settings","hide keyboard").indexOf(s.a1))); box.addView(hd.pick); break;
            case Flow.A_READ_TEXT:
                hd.a1=field("Find text / description / ID",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.pick=spinner(new String[]{"any","text","desc","id"},
                    Math.max(0,Arrays.asList("any","text","desc","id").indexOf(s.a2))); box.addView(hd.pick);
                hd.a3=field("Save into variable  (e.g. READ)",s.a3.isEmpty()?"READ":s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3); break;
            case Flow.A_WAIT_NOTIF:
                hd.a1=field("From app and/or words  (e.g. com.facebook.orca|)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Wait up to how many seconds?",s.a2.isEmpty()?"600":s.a2,InputType.TYPE_CLASS_NUMBER); box.addView(hd.a2);
                hd.a3=field("Save reply text to variable (optional)",s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3);
                box.addView(tv("The \u201cwait for a response\u201d step. Reply lands in %NOTIF_TITLE / %NOTIF_TEXT. "
                    +"Needs Notification access. Sets %FOUND yes/no.",14,MUTED,false)); break;
            case Flow.A_GOTO:
                hd.a1=field("Jump to step number  (e.g. 5)",s.a1,InputType.TYPE_CLASS_NUMBER); box.addView(hd.a1);
                box.addView(tv("Put a condition on this step for if/else: e.g. only jump if %FOUND equals no (retry), "
                    +"otherwise the flow continues to the next step. Loop protection stops after 50 jumps.",14,MUTED,false)); break;
            case Flow.A_SETTINGS_TOGGLE:
                hd.pick=spinner(new String[]{"wifi","bluetooth","airplane","rotation"},
                    Math.max(0,Arrays.asList("wifi","bluetooth","airplane","rotation").indexOf(s.a1))); box.addView(hd.pick);
                hd.a2=field("on / off / toggle",s.a2.isEmpty()?"on":s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2);
                box.addView(tv("Android rules: Wi-Fi opens the panel to tap; Airplane opens its settings page; "
                    +"Bluetooth flips directly with permission; rotation needs Modify system settings.",14,MUTED,false)); break;
            case Flow.A_BRIGHTNESS:
                hd.a1=field("Brightness % 1–100, or auto",s.a1.isEmpty()?"50":s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                box.addView(tv("Needs Modify system settings (Dev tools > setup).",14,MUTED,false)); break;
            case Flow.A_SCREEN_TIMEOUT:
                hd.a1=field("Screen timeout seconds  (15–1800)",s.a1.isEmpty()?"60":s.a1,InputType.TYPE_CLASS_NUMBER); box.addView(hd.a1); break;
            case Flow.A_KEY: {
                String[] keys={"enter","search","send","done","tab","next field","delete","select all","up","down","left","right"};
                hd.pick=spinner(keys,Math.max(0,Arrays.asList(keys).indexOf(s.a1))); box.addView(hd.pick);
                box.addView(tv("Keyboard input into the focused field/item. Enter fires the field's Search/Send/Done action. "
                    +"Down + Enter can highlight and open a search result — if the app ignores arrows, follow with a Tap step as fallback.",14,MUTED,false)); break; }
            case Flow.A_OPEN_CHAT:
                hd.a1=field("Contact name exactly as Messenger shows it",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                box.addView(tv("Works from any Messenger screen: already in their chat = stays; "
                    +"in someone else's chat = backs out first (never types there); search/list/profile = finds them. "
                    +"Only finishes once the chat header verifies as this person — otherwise the flow stops, nothing sent.",14,MUTED,false)); break;
            case Flow.A_VERIFY_CHAT:
                hd.a1=field("Contact name the open chat must belong to",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1);
                hd.a2=field("Clear this text if wrong chat (optional, e.g. %MSG)",s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2);
                box.addView(tv("Put before typing a message and again before sending. "
                    +"Header must clearly match (truncated names like \u201cJane Marie D\u2026\u201d count; "
                    +"first-name-only doesn't). Mismatch or unreadable header stops the flow — nothing sent.",14,MUTED,false)); break;
            case Flow.A_OPEN_SETTINGS:
                hd.pick=spinner(new String[]{"general","wifi","bluetooth","airplane","accessibility",
                        "notification access","battery","display","sound","apps"},
                    Math.max(0,Arrays.asList("general","wifi","bluetooth","airplane","accessibility",
                        "notification access","battery","display","sound","apps").indexOf(s.a1))); box.addView(hd.pick); break;
            default: {
                // 4.0 abilities: labeled fields per action
                String[][] L={
                 {"Range 1-100, or choices: red,green,blue","","Save to variable (default RAND)"},
                 {"Math, e.g. (%BATT+10)*2","","Save to variable (default RESULT)"},
                 {"Text (can use %VARS)","upper / lower / reverse / length / trim / replace:old>new / first:10","Save to variable (default TEXT)"},
                 {"storage / ram / ip / wifi / temp / model","","Save to variable (default INFO)"},
                 {"play / pause / next / previous / stop","",""},
                 {"silent / vibrate / normal","",""},
                 {"How many beeps?","",""},
                 {"Alarm time HH:MM","Alarm label",""},
                 {"Timer seconds","Timer label",""},
                 {"Event title (starts in 1 hour)","Description",""},
                 {"Place, address, or geo:lat,lon","",""},
                 {"","",""},
                 {"Text to share","Subject (optional)",""},
                 {"Email address","Subject","Body"},
                 {"Phone number","Message text",""},
                 {"Phone number","",""},
                 {"File name (in Karakuri folder)","Text — start with + to append",""},
                 {"File name","","Save to variable (default FILE)"},
                 {"","","Save to variable (default LOC, also %LAT %LON)"},
                 {"Host, e.g. example.com","","Save to variable (default PING, ms or offline)"},
                 {"","",""},
                 {"","",""},
                 {"Stop reason (optional)","",""},
                 {"Intent action, e.g. android.intent.action.VIEW","Data URI (optional)","Extras key=value;key2=value2"},
                 {"App package, e.g. com.spotify.music","",""},
                 {"wifi / nfc / volume / internet","",""},
                 {"Image URL","",""},
                 {"Name, phone","",""}};
                int idx=s.action-38;
                if(s.action==Flow.A_MEDIA||s.action==Flow.A_RINGER||s.action==Flow.A_PANEL
                        ||s.action==Flow.A_DEVICE_INFO||s.action==Flow.A_TEXT){
                    String[] opts=s.action==Flow.A_MEDIA?new String[]{"play","pause","next","previous","stop"}
                        :s.action==Flow.A_RINGER?new String[]{"silent","vibrate","normal"}
                        :s.action==Flow.A_PANEL?new String[]{"wifi","nfc","volume","internet"}
                        :s.action==Flow.A_DEVICE_INFO?new String[]{"storage","ram","ip","wifi","temp","model"}
                        :new String[]{"upper","lower","reverse","length","trim"};
                    String cur=s.action==Flow.A_TEXT?s.a2:s.a1;
                    if(s.action==Flow.A_TEXT){ hd.a1=field("Text (can use %VARS)",s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); }
                    hd.pick=spinner(opts,Math.max(0,Arrays.asList(opts).indexOf(cur))); box.addView(hd.pick);
                    if(s.action==Flow.A_TEXT) box.addView(tv("For replace/first, edit the flow JSON: replace:old>new or first:10.",14,MUTED,false));
                    if(idx>=0&&idx<L.length&&!L[idx][2].isEmpty()){
                        hd.a3=field(L[idx][2],s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3); }
                }
                else if(idx>=0&&idx<L.length){
                    if(!L[idx][0].isEmpty()){ hd.a1=field(L[idx][0],s.a1,InputType.TYPE_CLASS_TEXT); box.addView(hd.a1); }
                    if(!L[idx][1].isEmpty()){ hd.a2=field(L[idx][1],s.a2,InputType.TYPE_CLASS_TEXT); box.addView(hd.a2); }
                    if(!L[idx][2].isEmpty()){ hd.a3=field(L[idx][2],s.a3,InputType.TYPE_CLASS_TEXT); box.addView(hd.a3); }
                    if(L[idx][0].isEmpty()&&L[idx][1].isEmpty())
                        box.addView(tv("No settings needed.",15,MUTED,false));
                }
                break; }
        }
    }

    // ---------- Dev tools ----------
    String backupJson(){
        try{ org.json.JSONObject o=new org.json.JSONObject();
            o.put("app","Karakuri"); o.put("version",2);
            org.json.JSONArray a=new org.json.JSONArray();
            for(Flow f:Store.flows(this)) a.put(f.toJson());
            o.put("flows",a); return o.toString(2);
        }catch(Exception e){ return "{}"; }
    }
    int importJson(String text,boolean replaceAll) throws Exception {
        text=text.trim(); List<Flow> in=new ArrayList<>();
        if(text.startsWith("[")){ org.json.JSONArray a=new org.json.JSONArray(text);
            for(int i=0;i<a.length();i++) in.add(Flow.fromJson(a.getJSONObject(i))); }
        else { org.json.JSONObject o=new org.json.JSONObject(text);
            if(o.has("flows")){ org.json.JSONArray a=o.getJSONArray("flows");
                for(int i=0;i<a.length();i++) in.add(Flow.fromJson(a.getJSONObject(i))); }
            else in.add(Flow.fromJson(o)); }
        if(replaceAll) Store.save(this,in);
        else for(Flow f:in){ f.id=String.valueOf(System.nanoTime())+in.indexOf(f); f.enabled=false; Store.upsert(this,f); }
        EngineService.start(this); return in.size();
    }
    void pasteDialog(String title,boolean replaceAll){
        EditText e=field("Paste JSON here…","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setMinLines(6);
        new AlertDialog.Builder(this).setTitle(title).setView(e)
            .setPositiveButton("Import",(d,w)->{ hideKeyboard();
                try{ int n=importJson(e.getText().toString(),replaceAll);
                    Toast.makeText(this,"Imported "+n+" flow(s)",Toast.LENGTH_LONG).show(); home(); }
                catch(Exception ex){ Toast.makeText(this,"Import failed: "+ex.getMessage(),Toast.LENGTH_LONG).show(); } })
            .setNegativeButton("Cancel",(d,w)->hideKeyboard()).show();
    }
    void devScreen(){ setRoot();
        root.addView(tv("Advanced / Dev tools",26,RED,true));
        root.addView(tv("Variables: %BATT %TIME %DATE %CHARGING %FLOW, plus %NAME from Set-variable / shell / HTTP steps. Conditions gate individual steps. Full schema is in the project README.",15,MUTED,false));
        Button setup=btn("App automation setup (Accessibility / notifications)",CRIM,Color.WHITE);
        setup.setOnClickListener(v->setupScreen()); root.addView(setup);
        Button insp=btn("Screen inspector — find tap labels",CARD,GOLD);
        insp.setOnClickListener(v->inspectorScreen()); root.addView(insp);
        Button backup=btn("Backup all flows to Download",CARD,GOLD);
        backup.setOnClickListener(v->{ try{
            android.content.ContentValues cv=new android.content.ContentValues();
            cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME,"Karakuri-backup.json");
            cv.put(android.provider.MediaStore.Downloads.MIME_TYPE,"application/json");
            android.net.Uri uri=getContentResolver().insert(
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
            try(java.io.OutputStream os=getContentResolver().openOutputStream(uri)){
                os.write(backupJson().getBytes("UTF-8")); }
            Toast.makeText(this,"Saved Download/Karakuri-backup.json",Toast.LENGTH_LONG).show();
        }catch(Exception e){ Toast.makeText(this,"Backup failed: "+e.getMessage(),Toast.LENGTH_LONG).show(); } });
        root.addView(backup);
        Button shareBackup=btn("Share backup JSON",CARD,TEXT);
        shareBackup.setOnClickListener(v->{ Intent i=new Intent(Intent.ACTION_SEND); i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT,backupJson());
            startActivity(Intent.createChooser(i,"Share Karakuri backup")); });
        root.addView(shareBackup);
        Button restore=btn("Restore backup (paste JSON, replaces all)",CARD,RED);
        restore.setOnClickListener(v->pasteDialog("Restore — replaces ALL flows",true)); root.addView(restore);
        Button imp=btn("Import flow(s) (paste JSON, adds)",CARD,TEXT);
        imp.setOnClickListener(v->pasteDialog("Import flow JSON",false)); root.addView(imp);
        Button enAll=btn("Enable all flows",CARD,TEXT);
        enAll.setOnClickListener(v->{ List<Flow> l=Store.flows(this);
            for(Flow f:l){ f.enabled=true; f.lastState=false; f.lastInterval=0; } Store.save(this,l);
            EngineService.start(this); Toast.makeText(this,"All flows on",Toast.LENGTH_SHORT).show(); });
        root.addView(enAll);
        Button disAll=btn("Disable all flows",CARD,TEXT);
        disAll.setOnClickListener(v->{ List<Flow> l=Store.flows(this);
            for(Flow f:l) f.enabled=false; Store.save(this,l);
            EngineService.start(this); Toast.makeText(this,"All flows off",Toast.LENGTH_SHORT).show(); });
        root.addView(disAll);
        Button back=btn("Back",CRIM,Color.WHITE); back.setOnClickListener(v->home()); root.addView(back);
    }
    void jsonScreen(Flow f){ setRoot();
        root.addView(tv(f.name+" — JSON",24,RED,true));
        String tmp; try{ tmp=f.toJson().toString(2); }catch(Exception e){ tmp=f.toJson().toString(); } final String json=tmp;
        TextView t=tv(json,13,TEXT,false); t.setTextIsSelectable(true); root.addView(t);
        Button copy=btn("Copy JSON",CARD,GOLD);
        copy.setOnClickListener(v->{ ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Karakuri flow",json));
            Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show(); });
        root.addView(copy);
        Button share=btn("Share JSON",CARD,TEXT);
        share.setOnClickListener(v->{ Intent i=new Intent(Intent.ACTION_SEND); i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT,json); startActivity(Intent.createChooser(i,"Share flow JSON")); });
        root.addView(share);
        Button back=btn("Back",CRIM,Color.WHITE); back.setOnClickListener(v->home()); root.addView(back);
    }

    // ---------- Community (4.0 navigation: search + categories + sort) ----------
    java.util.List<Community.Item> commItems=new ArrayList<>();
    boolean commLoaded=false;
    String commQuery="", commCat="★ Recommended", commSort="Name";
    static final String[] COMM_CATS={"★ Recommended","All","Battery","Time & reminders","Charging","Sound & media","Apps & web","Fun & random","Other"};
    String commCategory(Community.Item it){
        if(it.category!=null&&!it.category.isEmpty()) return it.category;
        Flow f=it.flow;
        if(f.trigger==Flow.T_BATT_BELOW||f.trigger==Flow.T_BATT_ABOVE) return "Battery";
        if(f.trigger==Flow.T_PLUG||f.trigger==Flow.T_UNPLUG) return "Charging";
        for(Flow.Step s:f.steps){
            if(s.action==Flow.A_RANDOM||s.action==Flow.A_BEEP) return "Fun & random";
            if(s.action==Flow.A_MEDIA||s.action==Flow.A_RINGER||s.action==Flow.A_VOLUME||s.action==Flow.A_TTS) return "Sound & media";
            if(s.action==Flow.A_OPEN_APP||s.action==Flow.A_URL||s.action==Flow.A_MAPS) return "Apps & web";
        }
        if(f.trigger==Flow.T_TIME||f.trigger==Flow.T_INTERVAL) return "Time & reminders";
        return "Other";
    }
    static final String[] RECOMMENDED={"Low battery alert","Full charge alert","Morning greeting",
        "Hydration reminder","Nightly wind-down","Charging toast","Battery saver nudge"};
    boolean isRecommended(Community.Item it){
        for(String n:RECOMMENDED) if(it.flow.name.equalsIgnoreCase(n)) return true;
        return false; } // downloads are author-claimed in JSON — never trusted for Recommended
    java.util.List<Community.Item> commFiltered(){
        java.util.List<Community.Item> out=new ArrayList<>();
        String q=commQuery.toLowerCase(Locale.US);
        for(Community.Item it:commItems){
            if(it.heldForReview()) continue; // flagged tier: held until maintainer reviews
            if(commCat.equals("★ Recommended")&&!isRecommended(it)) continue;
            if(!commCat.equals("All")&&!commCat.equals("★ Recommended")&&!commCategory(it).equals(commCat)) continue;
            if(!q.isEmpty()&&!(it.flow.name+" "+it.description+" "+it.author+" "+commCategory(it))
                    .toLowerCase(Locale.US).contains(q)) continue;
            out.add(it);
        }
        if(commCat.equals("★ Recommended"))
            Collections.sort(out,(a,b)->b.downloads-a.downloads);
        else if(commSort.equals("Most downloads"))
            Collections.sort(out,(a,b)->b.downloads-a.downloads);
        else if(commSort.equals("Author"))
            Collections.sort(out,(a,b)->a.author.compareToIgnoreCase(b.author));
        else Collections.sort(out,(a,b)->a.flow.name.compareToIgnoreCase(b.flow.name));
        return out;
    }
    void communityScreen(){ hideKeyboard();
        LinearLayout shell=new LinearLayout(this); shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(seigaiha()); shell.setPadding(dp(20),dp(48),dp(20),dp(12));
        shell.addView(tv("Community flows",26,RED,true));
        shell.addView(tv("Shared by other people. Safe actions only — anything you add starts turned OFF so you can review it first.",14,MUTED,false));
        Button submitBtn=btn("＋  Submit your flow for review",CRIM,Color.WHITE);
        submitBtn.setOnClickListener(v->submitScreen()); shell.addView(submitBtn);
        EditText search=field("Search flows, authors, categories…",commQuery,InputType.TYPE_CLASS_TEXT);
        shell.addView(search);
        // Category chips (horizontal scroll)
        HorizontalScrollView chipScroll=new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(chips); shell.addView(chipScroll);
        LinearLayout sortRow=new LinearLayout(this); sortRow.setOrientation(LinearLayout.HORIZONTAL);
        sortRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView count=tv("",14,MUTED,false);
        count.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1)); sortRow.addView(count);
        Button sortBtn=smallBtn("Sort: "+commSort,GOLD);
        sortBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(190),dp(48)));
        sortRow.addView(sortBtn); shell.addView(sortRow);
        ScrollView listScroll=new ScrollView(this);
        listScroll.setVerticalScrollBarEnabled(true); listScroll.setScrollbarFadingEnabled(false);
        listScroll.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0,0,0,dp(16)); listScroll.addView(list); shell.addView(listScroll);
        LinearLayout foot=new LinearLayout(this); foot.setOrientation(LinearLayout.HORIZONTAL);
        Button back=smallBtn("Back",TEXT);
        back.setLayoutParams(new LinearLayout.LayoutParams(0,dp(52),1));
        back.setOnClickListener(v->{ hideKeyboard(); home(); }); foot.addView(back);
        Button tip=smallBtn("Tip $RoninRyuk",Color.WHITE);
        tip.setBackground(bg(0xFF00C244,18,0));
        LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(0,dp(52),2); tlp.leftMargin=dp(10);
        tip.setLayoutParams(tlp);
        tip.setOnClickListener(v->{ try{ startActivity(new Intent(Intent.ACTION_VIEW,
            android.net.Uri.parse("https://cash.app/$RoninRyuk"))); }catch(Exception e){} });
        foot.addView(tip); shell.addView(foot);
        root=list; scroll=listScroll; setContentView(shell);

        Runnable[] render=new Runnable[1];
        render[0]=()->{
            chips.removeAllViews();
            for(String cat:COMM_CATS){
                boolean sel=cat.equals(commCat);
                Button chip=new Button(this); chip.setText(cat); chip.setTextSize(15); chip.setAllCaps(false);
                chip.setTextColor(sel?Color.WHITE:MUTED);
                chip.setBackground(bg(sel?CRIM:0xCC260808,20,0xFF5A2A1A));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(44));
                lp.setMargins(0,dp(2),dp(8),dp(6)); chip.setLayoutParams(lp);
                chip.setPadding(dp(16),0,dp(16),0);
                chip.setOnClickListener(v->{ commCat=cat; render[0].run(); });
                chips.addView(chip);
            }
            sortBtn.setText("Sort: "+commSort);
            list.removeAllViews();
            if(!commLoaded){ count.setText("Loading…");
                list.addView(tv("Loading community flows…",16,GOLD,false)); return; }
            java.util.List<Community.Item> shown=commFiltered();
            count.setText(shown.size()+" of "+commItems.size()+" flows");
            if(shown.isEmpty()){
                list.addView(tv(commItems.isEmpty()?"No community flows found yet."
                    :"Nothing matches — try another search or category.",16,MUTED,false));
                return;
            }
            for(Community.Item it:shown){
                LinearLayout card=cardBox();
                LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView name=tv(it.flow.name,19,TEXT,true);
                name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1)); row.addView(name);
                TextView cat=tv((isRecommended(it)?"★ ":"")+commCategory(it),12,GOLD,true);
                cat.setBackground(bg(0xCC260808,10,0xFF5A2A1A)); cat.setPadding(dp(8),dp(3),dp(8),dp(3));
                row.addView(cat); card.addView(row);
                if(!it.description.isEmpty()) card.addView(tv(it.description,15,MUTED,false));
                if(Community.flaggedReason(it.flow)!=null)
                    card.addView(tv("⚠ Flagged — sensitive actions, review before enabling",13,RED,true));
                TextView sum=tv(it.flow.summary(),15,TEXT,false);
                sum.setMaxLines(2); sum.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(sum);
                card.addView(tv("by "+it.author+(it.downloads>0?"  ·  "+it.downloads+" downloads":"")
                    +"  ·  "+it.flow.steps.size()+" step"+(it.flow.steps.size()==1?"":"s"),13,GOLD,false));
                card.setOnClickListener(v->communityPreview(it));
                list.addView(card);
            }
        };
        sortBtn.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Sort community flows")
            .setItems(new String[]{"Name","Most downloads","Author"},(d,w)->{
                commSort=new String[]{"Name","Most downloads","Author"}[w]; render[0].run(); }).show());
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void afterTextChanged(android.text.Editable e){ commQuery=e.toString(); render[0].run(); }
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){} });
        render[0].run();
        if(!commLoaded) new Thread(()->{ try{ commItems=Community.fetch(); commLoaded=true;
                runOnUiThread(render[0]);
            }catch(Exception e){ runOnUiThread(()->{ list.removeAllViews(); count.setText("");
                list.addView(tv("Couldn't reach the community list. Check your connection and tap Community again — your own flows still work fine.",16,MUTED,false));
                Button retry=btn("Retry",CRIM,Color.WHITE);
                retry.setOnClickListener(v->communityScreen()); list.addView(retry); }); }
        }).start();
    }
    void communityPreview(Community.Item it){ setRoot(); Flow f=it.flow;
        root.addView(tv(f.name,26,RED,true));
        root.addView(tv(commCategory(it)+"  ·  by "+it.author
            +(it.downloads>0?"  ·  "+it.downloads+" downloads":""),15,GOLD,false));
        if(!it.description.isEmpty()) root.addView(tv(it.description,16,TEXT,false));
        LinearLayout card=cardBox();
        card.addView(tv("When:  "+f.triggerSummary(),17,TEXT,true));
        for(int i=0;i<f.steps.size();i++){
            Flow.Step s=f.steps.get(i);
            card.addView(tv("Step "+(i+1)+":  "+s.summary(),16,TEXT,false));
            if(s.action==Flow.A_URL) card.addView(tv("Full link: "+s.a1,15,GOLD,false));
        }
        root.addView(card);
        String flag=Community.flaggedReason(f);
        if(flag!=null) root.addView(tv("⚠ "+flag,15,RED,true));
        String bad=Community.unsafeReason(f);
        if(bad!=null){ root.addView(tv(bad,16,RED,true)); }
        else { Button add=btn("Add to my flows (starts OFF)",CRIM,Color.WHITE);
            add.setOnClickListener(v->{ Flow n=Flow.fromJson(f.toJson());
                n.id=String.valueOf(System.nanoTime()); n.enabled=false; n.lastState=false; n.lastInterval=0;
                Store.upsert(this,n); EngineService.start(this);
                Toast.makeText(this,"Added \""+n.name+"\" — turn it on when you're ready.",Toast.LENGTH_LONG).show(); home(); });
            root.addView(add); }
        // Prev / next within the current filtered list
        java.util.List<Community.Item> shown=commFiltered();
        int idx=shown.indexOf(it);
        LinearLayout nav=new LinearLayout(this); nav.setOrientation(LinearLayout.HORIZONTAL);
        Button prev=smallBtn("← Prev",idx>0?TEXT:MUTED);
        prev.setEnabled(idx>0);
        prev.setOnClickListener(v->{ if(idx>0) communityPreview(shown.get(idx-1)); });
        Button next=smallBtn("Next →",idx>=0&&idx<shown.size()-1?TEXT:MUTED);
        next.setEnabled(idx>=0&&idx<shown.size()-1);
        next.setOnClickListener(v->{ if(idx<shown.size()-1) communityPreview(shown.get(idx+1)); });
        nav.addView(prev); nav.addView(next); root.addView(nav);
        if(idx>=0) root.addView(tv((idx+1)+" of "+shown.size()+" in "+commCat,13,MUTED,false));
        Button back=btn("Back to community",FIELD,TEXT); back.setOnClickListener(v->communityScreen()); root.addView(back);
    }
    // ---------- Submit a flow for community review ----------
    // ---------- Inbox: submissions + mail from the community repo ----------
    void inboxScreen(){ setRoot();
        root.addView(tv("Inbox",26,RED,true));
        root.addView(tv("Flow submissions waiting for your review, and mail from the community. "
            +"Submissions arrive as GitHub pull requests; mail arrives as issues. Tap one to open it "
            +"and approve, reply, or close it. No account or password inside this app.",15,MUTED,false));
        LinearLayout box=new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        root.addView(box);
        box.addView(tv("Checking…",16,MUTED,false));
        new Thread(()->{
            StringBuilder sb=new StringBuilder();
            java.util.List<String[]> rows=new java.util.ArrayList<>();
            try{
                org.json.JSONArray prs=new org.json.JSONArray(Community.httpGet(
                    "https://api.github.com/repos/"+Community.REPO+"/pulls?state=open&per_page=50"));
                for(int i=0;i<prs.length();i++){ org.json.JSONObject o=prs.getJSONObject(i);
                    rows.add(new String[]{"📥 Submission for review","#"+o.optInt("number")+"  "+o.optString("title")
                        +"  ·  by "+o.optJSONObject("user").optString("login"),o.optString("html_url")}); }
                org.json.JSONArray iss=new org.json.JSONArray(Community.httpGet(
                    "https://api.github.com/repos/"+Community.REPO+"/issues?state=open&per_page=50"));
                for(int i=0;i<iss.length();i++){ org.json.JSONObject o=iss.getJSONObject(i);
                    if(o.has("pull_request")) continue;
                    rows.add(new String[]{"✉ Mail","#"+o.optInt("number")+"  "+o.optString("title")
                        +"  ·  by "+o.optJSONObject("user").optString("login"),o.optString("html_url")}); }
            }catch(Exception e){ sb.append("Couldn't check right now: ").append(e.getMessage()); }
            runOnUiThread(()->{ box.removeAllViews();
                if(sb.length()>0) box.addView(tv(sb.toString(),16,RED,false));
                else if(rows.isEmpty()) box.addView(tv("All clear — no submissions waiting, no mail. ✓",17,GOLD,true));
                for(String[] r:rows){
                    LinearLayout card=cardBox();
                    card.addView(tv(r[0],14,GOLD,true));
                    card.addView(tv(r[1],16,TEXT,false));
                    Button open=smallBtn("Open",GOLD);
                    open.setOnClickListener(v->{ try{ startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse(r[2]))); }catch(Exception e){} });
                    card.addView(open); box.addView(card);
                } });
        }).start();
        Button chat=btn("Community chat (GitHub Discussions)",CRIM,Color.WHITE);
        chat.setOnClickListener(v->{ try{ startActivity(new Intent(Intent.ACTION_VIEW,
            android.net.Uri.parse("https://github.com/"+Community.REPO+"/discussions"))); }catch(Exception e){} });
        root.addView(chat);
        root.addView(tv("Chat lives in GitHub Discussions — free account, works in the browser, "
            +"nothing to host and no server to run. People can ask for help, suggest flows, and talk "
            +"without touching the reviewed flow list.",14,MUTED,false));
        Button back=btn("Back",FIELD,TEXT); back.setOnClickListener(v->home()); root.addView(back);
    }
    void submitScreen(){ setRoot();
        root.addView(tv("Submit a flow for review",26,RED,true));
        root.addView(tv("Pick one of your flows, add your name and a description, and send it in. "
            +"It gets reviewed before it appears in Community — that's the moderation gate that keeps "
            +"Community non-harmful. Safe actions only: no shell, Termux, HTTP, tap/type, screen or "
            +"notification reading, SMS/call, files, or settings steps.",15,MUTED,false));
        java.util.List<Flow> mine=Store.flows(this);
        if(mine.isEmpty()){
            root.addView(tv("You don't have any flows yet. Create one first, then come back to submit it.",16,TEXT,false));
            Button back=btn("Back",FIELD,TEXT); back.setOnClickListener(v->communityScreen()); root.addView(back);
            return;
        }
        root.addView(tv("Which flow?",16,GOLD,true));
        String[] names=new String[mine.size()];
        for(int i=0;i<mine.size();i++) names[i]=mine.get(i).name;
        Spinner pick=spinner(names,0); root.addView(pick);
        root.addView(tv("Your display name",16,GOLD,true));
        EditText author=field("Display name","OniRyuk",InputType.TYPE_CLASS_TEXT); root.addView(author);
        root.addView(tv("Description — what does it do, who is it for?",16,GOLD,true));
        EditText desc=field("e.g. Reminds you to plug in before bed when battery is low","",InputType.TYPE_CLASS_TEXT);
        root.addView(desc);
        root.addView(tv("Category",16,GOLD,true));
        String[] cats={"Battery","Time & reminders","Charging","Sound & media","Apps & web","Fun & random","Other"};
        Spinner cat=spinner(cats,6); root.addView(cat);
        LinearLayout status=new LinearLayout(this); status.setOrientation(LinearLayout.VERTICAL);
        root.addView(status);
        TextView preview=tv("",13,MUTED,false); preview.setTextIsSelectable(true); root.addView(preview);
        Runnable[] upd=new Runnable[1];
        upd[0]=()->{
            Flow f=mine.get(pick.getSelectedItemPosition());
            status.removeAllViews();
            String bad=Community.unsafeReason(f);
            String flag=Community.flaggedReason(f);
            if(bad!=null) status.addView(tv("✗ "+bad,16,RED,true));
            else if(flag!=null) status.addView(tv("⚠ FLAGGED - PENDING REVIEW. "+flag
                +" It will be submitted to flows-pending/ on GitHub and held there until reviewed.",16,RED,true));
            else status.addView(tv("✓ Passes the safety check — ready to submit.",16,GOLD,true));
            if(desc.getText().toString().trim().isEmpty())
                status.addView(tv("Add a description so reviewers and users know what it does.",14,MUTED,false));
            preview.setText("Exactly what will be sent for review:\n"
                +Community.shareJson(f,desc.getText().toString(),author.getText().toString(),
                    cats[cat.getSelectedItemPosition()]));
        };
        pick.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){ upd[0].run(); }
            public void onNothingSelected(AdapterView<?> p){} });
        cat.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){ upd[0].run(); }
            public void onNothingSelected(AdapterView<?> p){} });
        android.text.TextWatcher tw=new android.text.TextWatcher(){
            public void afterTextChanged(android.text.Editable e){ upd[0].run(); }
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){} };
        author.addTextChangedListener(tw); desc.addTextChangedListener(tw); upd[0].run();

        Button send=btn("Submit for review on GitHub",CRIM,Color.WHITE);
        send.setOnClickListener(v->{ hideKeyboard();
            Flow f=mine.get(pick.getSelectedItemPosition());
            String bad=Community.unsafeReason(f);
            if(bad!=null){ Toast.makeText(this,bad,Toast.LENGTH_LONG).show(); return; }
            if(desc.getText().toString().trim().isEmpty()){
                Toast.makeText(this,"Add a description first",Toast.LENGTH_LONG).show(); return; }
            try{
                String json=Community.shareJson(f,desc.getText().toString(),author.getText().toString(),
                    cats[cat.getSelectedItemPosition()]);
                String url="https://github.com/"+Community.REPO+"/new/main/"+Community.submissionDir(f)+"?filename="
                    +java.net.URLEncoder.encode(Community.fileName(f.name),"UTF-8")
                    +"&value="+java.net.URLEncoder.encode(json,"UTF-8");
                startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));
                Toast.makeText(this,"GitHub opened with your flow prefilled — tap \"Commit changes\" there to send it for review.",Toast.LENGTH_LONG).show();
            }catch(Exception e){ Toast.makeText(this,"Couldn't open browser: "+e.getMessage(),Toast.LENGTH_LONG).show(); } });
        root.addView(send);
        Button shareJson=btn("Send another way (share JSON)",CARD,GOLD);
        shareJson.setOnClickListener(v->{ Flow f=mine.get(pick.getSelectedItemPosition());
            String bad=Community.unsafeReason(f);
            if(bad!=null){ Toast.makeText(this,bad,Toast.LENGTH_LONG).show(); return; }
            Intent i=new Intent(Intent.ACTION_SEND); i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT,Community.submissionTitle(f));
            i.putExtra(Intent.EXTRA_TEXT,Community.shareJson(f,desc.getText().toString(),
                author.getText().toString(),cats[cat.getSelectedItemPosition()]));
            startActivity(Intent.createChooser(i,"Send flow for review")); });
        root.addView(shareJson);
        root.addView(tv("No account or password inside this app. GitHub submission needs a free GitHub account "
            +"in your browser; the share option works with any app. Reviewed flows appear in Community "
            +"with your display name on them.",14,MUTED,false));
        Button back=btn("Back to community",FIELD,TEXT);
        back.setOnClickListener(v->{ hideKeyboard(); communityScreen(); }); root.addView(back);
    }
    void shareScreen(Flow f){ setRoot();
        root.addView(tv("Share to community",26,RED,true));
        root.addView(tv(f.summary(),16,TEXT,false));
        String bad=Community.unsafeReason(f);
        if(bad!=null){ root.addView(tv(bad,17,RED,true));
            root.addView(tv("You can still use this flow yourself — it just can't go to Community.",15,MUTED,false));
            Button back=btn("Back",FIELD,TEXT); back.setOnClickListener(v->home()); root.addView(back); return; }
        String flag=Community.flaggedReason(f);
        if(flag!=null) root.addView(tv("⚠ FLAGGED - PENDING REVIEW. "+flag
            +" It will be submitted to flows-pending/ on GitHub and held there until reviewed.",16,RED,true));
        root.addView(tv("Your display name",16,GOLD,true));
        EditText author=field("Display name","OniRyuk",InputType.TYPE_CLASS_TEXT); root.addView(author);
        root.addView(tv("Description",16,GOLD,true));
        EditText desc=field("What does this flow do?","",InputType.TYPE_CLASS_TEXT); root.addView(desc);
        TextView preview=tv("",13,MUTED,false); root.addView(preview);
        Runnable upd=()->preview.setText("Exactly what will be sent:\n"+Community.shareJson(f,desc.getText().toString(),author.getText().toString()));
        android.text.TextWatcher tw=new android.text.TextWatcher(){
            public void afterTextChanged(android.text.Editable e){ upd.run(); }
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){} };
        author.addTextChangedListener(tw); desc.addTextChangedListener(tw); upd.run();
        root.addView(tv("Submitting opens GitHub in your browser with the flow prefilled. It's reviewed before it appears in Community — that's the moderation gate. No account or password inside this app.",14,MUTED,false));
        Button send=btn("Submit on GitHub",CRIM,Color.WHITE);
        send.setOnClickListener(v->{ hideKeyboard(); try{
            String json=Community.shareJson(f,desc.getText().toString(),author.getText().toString());
            String url="https://github.com/"+Community.REPO+"/new/main/"+Community.submissionDir(f)+"?filename="
                +java.net.URLEncoder.encode(Community.fileName(f.name),"UTF-8")
                +"&value="+java.net.URLEncoder.encode(json,"UTF-8");
            startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));
        }catch(Exception e){ Toast.makeText(this,"Couldn't open browser: "+e.getMessage(),Toast.LENGTH_LONG).show(); } });
        root.addView(send);
        Button shareJson=btn("Share JSON another way",CARD,GOLD);
        shareJson.setOnClickListener(v->{ Intent i=new Intent(Intent.ACTION_SEND); i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT,Community.submissionTitle(f));
            i.putExtra(Intent.EXTRA_TEXT,Community.shareJson(f,desc.getText().toString(),author.getText().toString()));
            startActivity(Intent.createChooser(i,"Share flow JSON")); });
        root.addView(shareJson);
        Button back=btn("Back without sharing",FIELD,TEXT); back.setOnClickListener(v->{ hideKeyboard(); home(); }); root.addView(back);
    }
    public void onBackPressed(){ hideKeyboard(); home(); }
}
