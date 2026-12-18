package com.oniryuk.automate;
import android.content.*;
/** AlarmManager backup for time triggers: fires even if Doze/Samsung
 *  killed the engine's 30s poll loop. */
public class AlarmReceiver extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){
        String id=i.getStringExtra("flowId");
        java.util.List<Flow> flows=Store.flows(c);
        java.util.Calendar cal=java.util.Calendar.getInstance();
        int day=cal.get(java.util.Calendar.DAY_OF_YEAR)*10000+cal.get(java.util.Calendar.YEAR);
        for(Flow f:flows) if(f.id.equals(id)&&f.enabled&&f.trigger==Flow.T_TIME){
            if(f.lastDay==day){ Store.log(c,f.name+": alarm skipped — already fired today"); }
            else { f.lastDay=day; Store.save(c,flows);
                   Actions.fire(c,f,"alarm "+f.triggerVal); }
        }
        EngineService.start(c); // reschedule next occurrence + revive engine
    }
}
