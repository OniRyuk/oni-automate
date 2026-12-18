package com.oniryuk.automate;
import java.util.Locale;
/** Pure text-matching logic (no Android deps, JVM-testable).
 *  Query rules: plain text = case-insensitive "contains";
 *  leading "=" = exact match (case-insensitive, trimmed). */
public class Match {
    public static boolean matches(String value,String query){
        if(value==null||query==null) return false;
        String q=query.trim(); if(q.isEmpty()) return false;
        if(q.startsWith("=")) return value.trim().equalsIgnoreCase(q.substring(1).trim());
        return value.toLowerCase(Locale.US).contains(q.toLowerCase(Locale.US));
    }
    /** Notification filter format: "package|contains" — either side may be
     *  blank. A bare value with a dot and no spaces is treated as a package;
     *  anything else as text-contains. */
    public static boolean notifMatches(String filter,String pkg,String title,String text){
        if(filter==null||filter.trim().isEmpty()) return true;
        String f=filter.trim(), wantPkg="", wantText="";
        int bar=f.indexOf('|');
        if(bar>=0){ wantPkg=f.substring(0,bar).trim(); wantText=f.substring(bar+1).trim(); }
        else if(f.contains(".")&&!f.contains(" ")) wantPkg=f;
        else wantText=f;
        if(!wantPkg.isEmpty()&&!matches(pkg,wantPkg)) return false;
        if(!wantText.isEmpty()&&!matches((title==null?"":title)+" "+(text==null?"":text),wantText)) return false;
        return true;
    }
    /** Normalize for name matching: lowercase, punctuation -> space. */
    public static String norm(String v){
        if(v==null) return "";
        return v.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+"," ").trim().replaceAll(" +"," ");
    }
    public static java.util.List<String> tokens(String v){
        String n=norm(v); java.util.List<String> out=new java.util.ArrayList<>();
        if(!n.isEmpty()) for(String t:n.split(" ")) out.add(t);
        return out;
    }
    /** Smart name-match tier, 0 = no match. For multi-token queries
     *  (contact names) Messenger may label a result "Jane Doe-Smith"
     *  or just "Jane" when the flow asks for the full name, or put the
     *  name in the row content description. Tiers: 5 exact, 4 contains
     *  full query, 3 first+last tokens, 2 all tokens any order,
     *  1 first token only. Fallback tiers (<4) only for 3+ token queries
     *  so ordinary multi-word labels ("Log in") never degrade. */
    public static int nameTier(String value,String query){
        if(value==null||query==null) return 0;
        String q=query.trim(); if(q.startsWith("=")) q=q.substring(1).trim();
        String nv=norm(value), nq=norm(q);
        if(nv.isEmpty()||nq.isEmpty()) return 0;
        if(nv.equals(nq)) return 5;
        if(nv.contains(nq)) return 4;
        java.util.List<String> qt=tokens(q), vt=tokens(value);
        if(qt.size()<3) return 0;
        String first=qt.get(0), last=qt.get(qt.size()-1);
        boolean hasFirst=vt.contains(first), hasLast=vt.contains(last);
        if(hasFirst&&hasLast) return 3;
        boolean all=true; for(String t:qt) if(!vt.contains(t)) all=false;
        if(all) return 2;
        if(hasFirst) return 1;
        return 0;
    }
    /** State-aware message flow (3.3): Messenger may already be on the
     *  search-results screen from a previous run — then there is no
     *  "Search" entry to tap (the query field has Back / Clear query /
     *  Ask Meta AI instead). Decide from what is actually on screen. */
    public static final int MSG_TAP_CONTACT=1,MSG_TYPE_SEARCH=2,MSG_TAP_SEARCH=3,MSG_FAIL=4;
    public static int messageSearchDecision(boolean contactVisible,boolean searchOpen,boolean searchEntryVisible){
        if(contactVisible) return MSG_TAP_CONTACT;
        if(searchOpen) return MSG_TYPE_SEARCH;
        if(searchEntryVisible) return MSG_TAP_SEARCH;
        return MSG_FAIL;
    }
    public static boolean isSearchLabel(String q){
        if(q==null) return false; String v=q.trim().toLowerCase(Locale.US);
        // Messenger's field is "Ask Meta AI or search" (3.5) — contains
        // "search", not just starts with it. Same bar is the home entry.
        return v.contains("search");
    }
    /** Type-step intent (3.5). 3.4 blank-target Type = composer-first
     *  regressed search typing: a saved flow types the contact
     *  name with a blank target, Messenger search was open with the
     *  search field as the ONLY editable, and Type refused it as
     *  "not a message box" (step 6). Blank target must use context:
     *  composer if one exists; else the search field if it is the sole
     *  editable / search UI is open (that is plainly a search step).
     *  The danger case — message text into search — is distinguished
     *  by explicit target (desc:Message) or the raw step text naming
     *  %MSG: those NEVER type into search, they wait/refuse. */
    public static final int TYPE_GENERIC=0,TYPE_SEARCH=1,TYPE_MESSAGE=2;
    public static int typeIntent(String target,String rawText){
        String t=target==null?"":target.trim();
        if(t.startsWith("desc:")||t.startsWith("text:")||t.startsWith("id:"))
            t=t.substring(t.indexOf(':')+1);
        if(isSearchLabel(t)) return TYPE_SEARCH;
        if(isMessageLabel(t)) return TYPE_MESSAGE;
        if(!t.isEmpty()) return TYPE_GENERIC;
        String r=rawText==null?"":rawText.toUpperCase(Locale.US);
        if(r.contains("%MSG")||r.contains("%MESSAGE")) return TYPE_MESSAGE;
        return TYPE_GENERIC;
    }
    public static final int FIELD_COMPOSER=1,FIELD_SEARCH=2,FIELD_FOCUSED=3,FIELD_NONE=4;
    /** Decide which field a Type step may use. hasComposer/hasSearch/
     *  soleEditable/searchOpen/focusedNonSearch describe the screen. */
    public static int typeFieldDecision(int intent,boolean hasComposer,boolean hasSearch,
                                        boolean soleEditable,boolean searchOpen,
                                        boolean focusedNonSearch){
        if(intent==TYPE_SEARCH) return hasSearch?FIELD_SEARCH:FIELD_NONE;
        if(intent==TYPE_MESSAGE) return hasComposer?FIELD_COMPOSER:FIELD_NONE;
        // Blank/generic: composer wins when both exist (never search then);
        // search only when it is the sole editable or search UI is open
        // and no composer exists (contact-name-into-search case).
        if(hasComposer) return FIELD_COMPOSER;
        if(hasSearch&&(soleEditable||searchOpen)) return FIELD_SEARCH;
        if(focusedNonSearch) return FIELD_FOCUSED;
        return FIELD_NONE;
    }
    /** Saved-flow migration (3.5): patch blank Type targets in an
     *  identifiable message flow — the contact-name Type (before the
     *  Down/tap-contact steps, or matching the tapped/waited contact)
     *  gets desc:Search, the %MSG Type gets desc:Message. Values are
     *  never touched. Returns new a2 array, or null if nothing to patch.
     *  Pure/JVM-testable; action IDs mirror Flow.A_*. */
    public static String[] patchMessageTypeTargets(String flowName,int[] actions,
                                                   String[] a1s,String[] a2s){
        if(actions==null||a1s==null||a2s==null) return null;
        boolean hasMsgType=false,hasWaitNotif=false;
        for(int i=0;i<actions.length;i++){
            if(actions[i]==22&&a1s[i]!=null&&a1s[i].toUpperCase(Locale.US).contains("%MSG")) hasMsgType=true;
            if(actions[i]==28) hasWaitNotif=true;
        }
        boolean named=flowName!=null&&flowName.toLowerCase(Locale.US).contains("message someone");
        if(!hasMsgType&&!named) return null;
        if(!hasMsgType&&!hasWaitNotif) return null;
        // Contact name = text of a tap/wait step that is not a UI label.
        java.util.Set<String> contactTexts=new java.util.HashSet<>();
        for(int i=0;i<actions.length;i++){
            if((actions[i]==18||actions[i]==17)&&a1s[i]!=null){
                String v=a1s[i].trim();
                if(!v.isEmpty()&&!isSearchLabel(v)&&!isMessageLabel(v)&&!isSendLabel(v)
                        &&!v.startsWith("%")) contactTexts.add(v);
            }
        }
        String[] out=a2s.clone(); boolean changed=false;
        int msgTypeIdx=-1;
        for(int i=0;i<actions.length;i++)
            if(actions[i]==22&&a1s[i]!=null&&a1s[i].toUpperCase(Locale.US).contains("%MSG")) msgTypeIdx=i;
        for(int i=0;i<actions.length;i++){
            if(actions[i]!=22) continue;
            if(a2s[i]!=null&&!a2s[i].trim().isEmpty()) continue; // explicit already
            String raw=a1s[i]==null?"":a1s[i];
            if(raw.toUpperCase(Locale.US).contains("%MSG")){
                out[i]="desc:Message"; changed=true;
            }else if(contactTexts.contains(raw.trim())
                    ||(msgTypeIdx>=0&&i<msgTypeIdx)){
                // Contact-name type: matches tapped contact, or simply
                // the blank Type before the %MSG type in a message flow.
                out[i]="desc:Search"; changed=true;
            }
        }
        return changed?out:null;
    }
    public static boolean isMessageLabel(String q){
        if(q==null) return false; String v=q.trim().toLowerCase(Locale.US);
        return v.equals("message")||v.equals("aa")||v.startsWith("message ")
            ||v.contains("type a message")||v.contains("write a message");
    }
    public static boolean isSendLabel(String q){
        if(q==null) return false; String v=q.trim().toLowerCase(Locale.US);
        return v.equals("send")||v.startsWith("send ");
    }
    /** Composer ranking (3.4, pure/JVM-testable). Messenger's Litho
     *  composer may be an unlabelled EditText, hint "Aa", or desc
     *  "Message", sitting just above the keyboard. Score editables so
     *  the bottom-most plausible composer wins and a top search field
     *  never does. Long.MIN_VALUE = not a composer candidate. */
    public static long composerScore(String label,boolean searchLike,boolean focused,
                                     int top,int bottom,int screenH){
        if(searchLike||screenH<=0||bottom<=top) return Long.MIN_VALUE;
        String v=label==null?"":label.trim().toLowerCase(Locale.US);
        boolean msgLabel=isMessageLabel(v)||v.contains("message");
        if(!msgLabel&&top<screenH/3) return Long.MIN_VALUE; // top field = search
        if(top<screenH/6) return Long.MIN_VALUE;            // even labelled, too high
        long score=bottom;                                  // lowest wins
        if(msgLabel) score+=1000000;
        if(focused) score+=500000;
        if(top>screenH/2) score+=200000;                    // lower half
        if(top>screenH*2/3) score+=100000;                  // lower third-ish
        return score;
    }
    /** Conversation-header verification (3.6). the user asked what happens
     *  if Messenger is already in the right person's messages, or in
     *  ANOTHER person's. Before 3.6 there was no header check at all:
     *  the probe could match the truncated header ("Jane Marie D…")
     *  and the tap step could tap the header itself (opens profile),
     *  and in a wrong conversation where the contact's name appeared
     *  in a bubble, the flow could jump straight to typing/sending to
     *  the wrong person. Header tier vs the contact name:
     *  5 exact, 4 truncated-prefix ("Jane Marie D…" / "Rachel W…") or
     *  header contains the full contact name, 3 first name + surname
     *  tokens with at most one name part missing ("Jane Doe-Smith"
     *  for "Jane Marie Doe-Smith"), 2 first+last but 2+ parts
     *  missing ("Jane Smith" — a DIFFERENT Jane Smith exists in
     *  the developer's search results, so this must never count as verified),
     *  1 first name only (ambiguous if two contacts share it), 0 other.
     *  Strong/verified = tier >= 3. Group headers never verify. */
    /** Known descriptor suffixes Messenger appends after a comma in
     *  header/row descriptions (3.7): "Jane Marie Doe-Smith,
     *  Thread details" is her header (found in testing — 3.6 read it as
     *  a group "Jane…, Thread details" and fail-safed), "…, Connected"
     *  a search row, "…, Active 43 minutes ago", "…, Works at …".
     *  Only these known descriptors are stripped — a comma followed
     *  by another person's name ("Jane, Rachel") stays a group. */
    public static boolean isDescriptorSuffix(String suffix){
        if(suffix==null) return false;
        String s=suffix.trim().toLowerCase(Locale.US);
        if(s.isEmpty()) return false;
        String[] known={"thread details","connected","active","online",
            "works at","profile","typing","seen","delivered","sent",
            "away","busy","do not disturb","last active","in a call",
            "on a call","available","unavailable","offline","muted",
            "pinned","archived","blocked","restricted","verified",
            "business account","instagram","messenger","facebook",
            "new message","unread","mentioned you","reacted"};
        for(String k:known) if(s.equals(k)||s.startsWith(k+" ")||s.startsWith(k+",")||s.startsWith(k+"…")) return true;
        if(s.contains(" ago")) return true;      // "Active 43 minutes ago"
        if(s.matches(".*\\b\\d+\\s*(m|min|mins|minute|minutes|h|hr|hrs|hour|hours|d|day|days)\\b.*")
                &&s.startsWith("active")) return true;
        return false;
    }
    /** Header with a known descriptor suffix removed: compare the name
     *  part before the first descriptor comma. No descriptor = unchanged
     *  (so group headers keep every name and never verify). */
    public static String stripDescriptorSuffix(String header){
        if(header==null) return null;
        int from=0;
        while(true){
            int comma=header.indexOf(',',from);
            if(comma<0) return header;
            if(isDescriptorSuffix(header.substring(comma+1)))
                return header.substring(0,comma).trim();
            from=comma+1;
        }
    }
    public static boolean isGroupHeader(String header){
        if(header==null) return false;
        String v=header.trim().toLowerCase(Locale.US);
        if(v.contains(" participants")) return true;
        if(!v.contains(",")) return false;
        // "Jane, Rachel" = group; "Name, Thread details / Connected /
        // Active … / Works at …" (description suffix) is not.
        String stripped=stripDescriptorSuffix(header);
        if(!stripped.equals(header.trim())) return false;
        String[] parts=header.split(",");
        if(parts.length<2) return false;
        return isNameLikeHeader(parts[0].trim())&&isNameLikeHeader(parts[1].trim());
    }
    public static int headerTier(String header,String contact){
        if(header==null||contact==null) return 0;
        if(isGroupHeader(header)) return 0;
        String h=stripDescriptorSuffix(header).replace("…"," ").replace("..."," ");
        String nh=norm(h), nc=norm(contact);
        if(nh.isEmpty()||nc.isEmpty()) return 0;
        if(nh.equals(nc)) return 5;
        java.util.List<String> ht=tokens(h), ct=tokens(contact);
        if(ht.isEmpty()||ct.isEmpty()) return 0;
        // Truncated prefix: header tokens are a prefix of the contact
        // tokens, last header token may be a partial token ("S" of
        // "Doe"), first token must be whole. Needs 2+ header tokens
        // (or a 1-token contact) so "Jane…" alone stays ambiguous.
        if(ht.size()>=2&&ht.size()<=ct.size()&&ht.get(0).equals(ct.get(0))){
            boolean prefix=true;
            for(int i=0;i<ht.size();i++){
                String a=ht.get(i), b=ct.get(i);
                if(i<ht.size()-1){ if(!a.equals(b)) prefix=false; }
                else if(!b.startsWith(a)) prefix=false;
            }
            if(prefix) return 4;
        }
        if(nh.contains(nc)) return 4; // e.g. desc "Name, Connected" minus comma cases handled above
        if(!ht.contains(ct.get(0))) return 0;
        if(ct.size()==1) return 5;
        // Count contact name parts present in header.
        int present=0; for(String t:ct) if(ht.contains(t)) present++;
        boolean hasLast=ht.contains(ct.get(ct.size()-1));
        int missing=ct.size()-present;
        if(hasLast&&missing<=1&&present>=2) return 3;
        if(hasLast&&present>=2) return 2;
        if(present>=2) return 2; // first+middle, no surname
        return 1; // first name only
    }
    public static boolean headerVerified(String header,String contact){
        return headerTier(header,contact)>=3;
    }
    /** Plausible conversation-header label (a person's name), as opposed
     *  to "Active 38 minutes ago", call/video buttons, timestamps… */
    public static boolean isNameLikeHeader(String v){
        if(v==null) return false;
        String t=v.trim();
        if(t.length()<2||t.length()>60) return false;
        String low=t.toLowerCase(Locale.US);
        String[] bad={"active","online","typing","back","voice call","video call",
            "audio call","call","profile","more options","options","search",
            "chats","recent searches","suggested","more people","connected",
            "message","send","clear query","ask meta ai","edit","new message",
            "participants","you:","seen","delivered","sent","thread details",
            "details","info","mute","pin","archive","block","report"};
        for(String b:bad) if(low.equals(b)||low.startsWith(b+" ")||low.startsWith(b+"…")) return false;
        if(low.matches(".*\\d{1,2}:\\d{2}.*")) return false; // timestamps
        if(low.matches("[0-9:apm ]+")) return false;
        // Letters/spaces/hyphen/apostrophe/ellipsis/dot only, 1-6 tokens.
        if(!t.matches("[\\p{L}][\\p{L} '\\-\\.\\u2026]*")) return false;
        return tokens(t).size()>=1&&tokens(t).size()<=6;
    }
    /** Header candidate selection (3.8). found in testing, her chat open:
     *  header area was Back | "Jane Marie Doe-Smith, Thread
     *  details" | Active 55 minutes ago | Audio call | Video call |
     *  "Thread details" — and the standalone "Thread details" info
     *  button was picked as THE header (name-like, tall, right side),
     *  while her real header was excluded for containing a comma.
     *  Fix: evaluate EVERY header-area candidate, ignore control /
     *  descriptor-only labels, take the best verification tier. Only
     *  fail if no candidate verifies. A wrong-person verdict needs a
     *  plausible person-name header that doesn't match — descriptor
     *  labels alone never trigger it. */
    public static boolean isControlHeaderLabel(String v){
        if(v==null) return true;
        String low=v.trim().toLowerCase(Locale.US);
        if(low.isEmpty()) return true;
        String[] ctrl={"back","thread details","details","audio call",
            "video call","voice call","call","active","online","typing",
            "search","chats","message","send","clear query","ask meta ai",
            "edit","more options","options","profile","participants",
            "seen","delivered","sent","connected","suggested",
            "recent searches","more people","new message","info","mute",
            "pin","archive","block","report","you:"};
        for(String b:ctrl) if(low.equals(b)||low.startsWith(b+" ")||low.startsWith(b+"…")) return true;
        if(low.matches(".*\\d{1,2}:\\d{2}.*")) return true;
        return false;
    }
    /** Plausible person/group header: group label, or name-like after
     *  stripping a known descriptor suffix (", Thread details" etc.). */
    public static boolean isPlausibleHeader(String v){
        if(v==null||isControlHeaderLabel(v)) return false;
        if(isGroupHeader(v)) return true;
        return isNameLikeHeader(stripDescriptorSuffix(v));
    }
    /** Index of the best header candidate for `contact`, or -1 if no
     *  plausible person header is present. Best = highest tier;
     *  ties keep the earliest candidate. */
    public static int bestHeaderIndex(java.util.List<String> cands,String contact){
        if(cands==null) return -1;
        int best=-1,bestTier=-1;
        for(int i=0;i<cands.size();i++){
            String c=cands.get(i);
            if(!isPlausibleHeader(c)) continue;
            int tier=headerTier(c,contact);
            if(tier>bestTier){ bestTier=tier; best=i; }
        }
        return best;
    }
    public static int bestHeaderTier(java.util.List<String> cands,String contact){
        int i=bestHeaderIndex(cands,contact);
        return i<0?0:headerTier(cands.get(i),contact);
    }
    public static boolean hasPlausibleHeader(java.util.List<String> cands){
        if(cands==null) return false;
        for(String c:cands) if(isPlausibleHeader(c)) return true;
        return false;
    }
    /** Chat state machine (3.6), pure decision from screen signals. */
    public static final int CHAT_CORRECT=1,CHAT_WRONG=2,CHAT_UNKNOWN=3,
        CHAT_SEARCH=4,CHAT_LIST=5,CHAT_OTHER=6;
    public static int chatState(boolean hasComposer,int headerTier,boolean hasHeader,
                                boolean group,boolean searchOpen,boolean searchEntry){
        if(hasComposer){
            if(hasHeader&&!group&&headerTier>=3) return CHAT_CORRECT;
            if(hasHeader&&headerTier==0&&!group) return CHAT_WRONG;
            return CHAT_UNKNOWN; // weak/ambiguous/group/no header: never send
        }
        if(searchOpen) return CHAT_SEARCH;
        if(searchEntry) return CHAT_LIST;
        return CHAT_OTHER;
    }
    public static String chatStateName(int s){
        switch(s){
            case CHAT_CORRECT: return "CONVERSATION_CORRECT";
            case CHAT_WRONG: return "CONVERSATION_WRONG";
            case CHAT_UNKNOWN: return "CONVERSATION_UNKNOWN";
            case CHAT_SEARCH: return "SEARCH";
            case CHAT_LIST: return "LIST";
            default: return "OTHER";
        }
    }
    /** Saved-flow migration (3.6): rebuild a template-like message flow
     *  around the verified open-conversation state machine, or (for
     *  hand-built message flows) insert strict Verify-conversation
     *  steps before the %MSG Type and before Enter/Send. Contact and
     *  message values are preserved exactly; prefix steps (Set %MSG)
     *  and the wait-for-reply suffix are kept as-is. Returns encoded
     *  steps "action\u0001a1\u0001a2\u0001a3\u0001cond\u0001condVal",
     *  or null if nothing to migrate. Action IDs mirror Flow.A_*:
     *  open-app 2, wait-app 16, wait-text 17, tap-text 18, tap-desc 19,
     *  type 22, wait-notif 28, key 35, open-chat 36, verify-chat 37. */
    public static java.util.List<String> planMessageMigration(String flowName,int[] actions,
            String[] a1s,String[] a2s,String[] a3s,int[] conds,String[] condVals){
        if(actions==null||a1s==null||a2s==null) return null;
        int n=actions.length;
        int msgType=-1,openApp=-1,waitNotif=-1,setMsg=-1;
        boolean risky=false;
        for(int i=0;i<n;i++){
            if(actions[i]==36||actions[i]==37) return null; // already 3.6
            if(actions[i]==22&&a1s[i]!=null&&a1s[i].toUpperCase(Locale.US).contains("%MSG")) msgType=i;
            if(actions[i]==2&&a1s[i]!=null&&a1s[i].trim().equals("com.facebook.orca")) openApp=i;
            if(actions[i]==28&&waitNotif<0) waitNotif=i;
            if(actions[i]==9&&a1s[i]!=null&&a1s[i].trim().equalsIgnoreCase("MSG")) setMsg=i;
            if(actions[i]==6||actions[i]==7||actions[i]==10||actions[i]==14) risky=true;
        }
        if(msgType<0) return null;
        boolean named=flowName!=null&&flowName.toLowerCase(Locale.US).contains("message someone");
        if(!named&&waitNotif<0&&openApp<0) return null;
        // Contact: the Type-into-Search value, else most common tap/wait
        // text that isn't a UI label.
        String contact=null;
        for(int i=0;i<n;i++)
            if(actions[i]==22&&a2s[i]!=null&&a2s[i].trim().equalsIgnoreCase("desc:Search")
                    &&a1s[i]!=null&&!a1s[i].trim().isEmpty()&&!a1s[i].startsWith("%"))
                contact=a1s[i].trim();
        if(contact==null){
            java.util.Map<String,Integer> freq=new java.util.HashMap<>();
            for(int i=0;i<n;i++){
                if((actions[i]==18||actions[i]==17)&&a1s[i]!=null){
                    String v=a1s[i].trim();
                    if(!v.isEmpty()&&!isSearchLabel(v)&&!isMessageLabel(v)&&!isSendLabel(v)
                            &&!v.startsWith("%")) freq.merge(v,1,Integer::sum);
                }
            }
            int best=0;
            for(java.util.Map.Entry<String,Integer> e:freq.entrySet())
                if(e.getValue()>best){ best=e.getValue(); contact=e.getKey(); }
        }
        if(contact==null||contact.contains("CONTACT NAME HERE")) return null;
        java.util.function.Function<Integer,String> enc=i->
            actions[i]+"\u0001"+nz(a1s[i])+"\u0001"+nz(a2s[i])+"\u0001"+nz(a3s[i])
            +"\u0001"+conds[i]+"\u0001"+nz(condVals[i]);
        java.util.List<String> out=new java.util.ArrayList<>();
        boolean templateLike=openApp>=0&&waitNotif>msgType&&setMsg>=0&&n>=10&&!risky;
        if(templateLike){
            for(int i=0;i<openApp;i++) out.add(enc.apply(i)); // Set %MSG etc.
            out.add(enc.apply(openApp));
            int waitApp=-1;
            for(int i=openApp+1;i<msgType;i++) if(actions[i]==16){ waitApp=i; break; }
            out.add(waitApp>=0?enc.apply(waitApp)
                :"16\u0001com.facebook.orca\u000115\u0001\u00010\u0001");
            out.add("36\u0001"+contact+"\u0001\u0001\u00010\u0001");       // Open conversation (verified)
            out.add("37\u0001"+contact+"\u0001\u0001\u00010\u0001");       // Verify before typing
            out.add(enc.apply(msgType));                                  // Type %MSG (value kept)
            out.add("37\u0001"+contact+"\u0001%MSG\u0001\u00010\u0001");  // Verify before sending
            out.add("35\u0001enter\u0001\u0001\u00010\u0001");
            int waitSend=-1,tapSend=-1;
            for(int i=msgType+1;i<waitNotif;i++){
                if(actions[i]==17&&a1s[i]!=null&&isSendLabel(a1s[i])) waitSend=i;
                if(actions[i]==19&&a1s[i]!=null&&isSendLabel(a1s[i])) tapSend=i;
            }
            out.add(waitSend>=0?enc.apply(waitSend)
                :"17\u0001Send\u00012\u0001desc?\u00010\u0001");
            out.add(tapSend>=0?enc.apply(tapSend)
                :"19\u0001Send\u0001\u0001\u00016\u0001FOUND=yes");
            for(int i=waitNotif;i<n;i++) out.add(enc.apply(i)); // reply suffix kept
            return out;
        }
        // Hand-built: insert verifies, change nothing else.
        int sendStep=-1;
        for(int i=msgType+1;i<n;i++){
            if(actions[i]==35&&a1s[i]!=null&&a1s[i].trim().equalsIgnoreCase("enter")){ sendStep=i; break; }
            if((actions[i]==19||actions[i]==18)&&a1s[i]!=null&&isSendLabel(a1s[i])){ sendStep=i; break; }
        }
        for(int i=0;i<n;i++){
            if(i==msgType) out.add("37\u0001"+contact+"\u0001\u0001\u00010\u0001");
            if(i==sendStep) out.add("37\u0001"+contact+"\u0001%MSG\u0001\u00010\u0001");
            out.add(enc.apply(i));
        }
        return out;
    }
    static String nz(String s){ return s==null?"":s; }
    /** Parse "50,75" percent coords -> {50,75} clamped 0..100, or null. */
    public static int[] parseXY(String s){
        if(s==null) return null;
        String[] p=s.replace("%","").split(",");
        if(p.length!=2) return null;
        try{ int x=Integer.parseInt(p[0].trim()), y=Integer.parseInt(p[1].trim());
            return new int[]{Math.max(0,Math.min(100,x)),Math.max(0,Math.min(100,y))};
        }catch(Exception e){ return null; }
    }
}
