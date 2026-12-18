package com.oniryuk.automate;
import java.util.*;
/** In-memory recent-notification history for Wait-for-notification steps.
 *  Filled by KarakuriNotificationListener. Nothing leaves the phone. */
public class NotifStore {
    public static class Entry {
        public String pkg="",title="",text=""; public long at=0;
        Entry(String p,String t,String x){ pkg=p; title=t; text=x; at=System.currentTimeMillis(); }
    }
    private static final List<Entry> HISTORY=new ArrayList<>();
    public static synchronized void add(String pkg,String title,String text){
        HISTORY.add(new Entry(pkg,title,text));
        while(HISTORY.size()>100) HISTORY.remove(0);
    }
    /** First entry at/after sinceMs matching the filter, or null. */
    public static synchronized Entry findSince(String filter,long sinceMs){
        for(Entry e:HISTORY)
            if(e.at>=sinceMs&&Match.notifMatches(filter,e.pkg,e.title,e.text)) return e;
        return null;
    }
    public static synchronized int size(){ return HISTORY.size(); }
}
