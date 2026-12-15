package org.example.mongoldictionary;

import android.app.*;
import android.os.*;
import android.view.View;
import android.widget.EditText;
import java.lang.reflect.*;

final class NavigationChecks {
    static Object field(Object target,String name)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    static void call(Object target,String name)throws Exception{Method m=target.getClass().getDeclaredMethod(name);m.setAccessible(true);m.invoke(target);}
    interface Check {boolean ready()throws Exception;}
    static void await(Instrumentation i,Check check)throws Exception{long end=SystemClock.uptimeMillis()+30000;while(SystemClock.uptimeMillis()<end){boolean[] ready={false};Throwable[] error={null};i.runOnMainSync(()->{try{ready[0]=check.ready();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);if(ready[0])return;SystemClock.sleep(25);}throw new AssertionError("Navigation timed out");}
    static String run(Instrumentation i)throws Exception{
        Application app=(Application)i.getTargetContext().getApplicationContext();
        Activity[] resumed={null};int[] studyCreated={0};
        Application.ActivityLifecycleCallbacks callbacks=new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){if(a instanceof StudyActivity)studyCreated[0]++;}
            public void onActivityResumed(Activity a){resumed[0]=a;}
            public void onActivityStarted(Activity a){}public void onActivityPaused(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}public void onActivityDestroyed(Activity a){}
        };
        app.registerActivityLifecycleCallbacks(callbacks);
        try{
            MainActivity main=(MainActivity)i.startActivitySync(new android.content.Intent(i.getTargetContext(),MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            await(i,()->(Boolean)field(main,"loaded"));
            // A search result tree and its query must survive tab navigation intact.
            i.runOnMainSync(()->{try{main.results.searching=true;call(main,"home");((EditText)field(main.results,"search")).setText("kereg");}catch(Exception e){throw new RuntimeException(e);}});
            await(i,()->!((java.util.List<?>)field(main.results,"visible")).isEmpty());
            Object mainRoot=field(main,"root");
            long firstStart=SystemClock.uptimeMillis();
            i.runOnMainSync(()->AppNavigation.open(main,StudyActivity.class,null));
            await(i,()->resumed[0] instanceof StudyActivity&&field(resumed[0],"study")!=null&&!(Boolean)field(resumed[0],"loading"));
            long firstLatency=SystemClock.uptimeMillis()-firstStart;
            if(field(IndexedDictionary.open(i.getTargetContext()),"orderedKeys")!=null)throw new AssertionError("Study startup enumerated the entire dictionary");
            StudyActivity study=(StudyActivity)resumed[0];Object studyRoot=field(study,"root");
            long total=0;
            for(int n=0;n<5;n++){
                long start=SystemClock.uptimeMillis();i.runOnMainSync(()->AppNavigation.open(study,MainActivity.class,"dictionary"));await(i,()->resumed[0]==main);total+=SystemClock.uptimeMillis()-start;
                if(field(main,"root")!=mainRoot||!"kereg".equals(field(main.results,"query")))throw new AssertionError("Dictionary state lost");
                start=SystemClock.uptimeMillis();i.runOnMainSync(()->AppNavigation.open(main,StudyActivity.class,null));await(i,()->resumed[0]==study);total+=SystemClock.uptimeMillis()-start;
                if(field(study,"root")!=studyRoot)throw new AssertionError("Study tree rebuilt on unchanged tab switch");
            }
            i.runOnMainSync(()->AppNavigation.open(study,MainActivity.class,"settings"));await(i,()->resumed[0]==main&&(Boolean)field(main,"settingsOpen"));
            i.runOnMainSync(main::onBackPressed);await(i,()->resumed[0]==study);
            if(field(study,"root")!=studyRoot)throw new AssertionError("Settings lost study state");
            i.runOnMainSync(()->AppNavigation.open(study,MainActivity.class,"dictionary"));await(i,()->resumed[0]==main);
            if(field(main,"root")!=mainRoot)throw new AssertionError("Settings lost dictionary state");
            // Detail -> results must restore the query and list position.
            i.runOnMainSync(()->{try{android.widget.ListView list=(android.widget.ListView)field(main.results,"list");list.setSelectionFromTop(2,-8);}catch(Exception e){throw new RuntimeException(e);}});
            i.waitForIdleSync();
            int[] position={0},top={0};
            i.runOnMainSync(()->{try{android.widget.ListView list=(android.widget.ListView)field(main.results,"list");position[0]=list.getFirstVisiblePosition();top[0]=list.getChildAt(0).getTop();list.performItemClick(list.getChildAt(0),position[0],position[0]);}catch(Exception e){throw new RuntimeException(e);}});
            i.runOnMainSync(main::onBackPressed);
            await(i,()->!main.details&&((android.widget.ListView)field(main.results,"list")).getChildCount()>0&&((android.widget.ListView)field(main.results,"list")).getFirstVisiblePosition()==position[0]);
            if(!"kereg".equals(field(main.results,"query")))throw new AssertionError("Back lost query");
            i.runOnMainSync(()->{try{android.widget.ListView list=(android.widget.ListView)field(main.results,"list");if(Math.abs(list.getChildAt(0).getTop()-top[0])>2)throw new AssertionError("Back lost list offset");}catch(Exception e){throw new RuntimeException(e);}});
            // Exercise system-back pause/resume with isolated study state only.
            java.io.File testDir=new java.io.File(i.getTargetContext().getCacheDir(),"back-state-"+java.util.UUID.randomUUID());testDir.mkdirs();
            android.content.Context isolated=new android.content.ContextWrapper(i.getTargetContext()){@Override public java.io.File getFilesDir(){return testDir;}};
            StudyStore original=(StudyStore)field(study,"study");
            try{
                StudyStore testStudy=new StudyStore(isolated);String id=IndexedDictionary.open(i.getTargetContext()).get(0).getString("id");java.util.Set<String> ids=java.util.Collections.singleton(id);testStudy.add(ids);testStudy.rate(id,2,System.currentTimeMillis()-2*StudyStore.DAY,false);testStudy.startRound(ids,System.currentTimeMillis());
                i.runOnMainSync(()->{try{Field f=StudyActivity.class.getDeclaredField("study");f.setAccessible(true);f.set(study,testStudy);call(study,"next");for(String name:new String[]{"hinted","revealed"}){Field flag=StudyActivity.class.getDeclaredField(name);flag.setAccessible(true);flag.setBoolean(study,true);}call(study,"card");study.onBackPressed();call(study,"next");if(!id.equals(field(study,"current"))||!(Boolean)field(study,"hinted")||!(Boolean)field(study,"revealed"))throw new AssertionError("Back lost active learning card state");}catch(Exception e){throw new RuntimeException(e);}});
            }finally{
                i.runOnMainSync(()->{try{Field f=StudyActivity.class.getDeclaredField("study");f.setAccessible(true);f.set(study,original);call(study,"dashboard");}catch(Exception e){throw new RuntimeException(e);}});ImportChecks.delete(testDir);
            }
            if(studyCreated[0]!=1)throw new AssertionError("Repeated study activity creation: "+studyCreated[0]);
            return "First study ready="+firstLatency+" ms; PASS: 10 warm switches, same activity/view instances, preserved search, settings return; average resume latency="+(total/10)+" ms";
        }finally{app.unregisterActivityLifecycleCallbacks(callbacks);}
    }
}
