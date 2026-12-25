package org.example.mongoldictionary;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.util.*;

/** Runtime regression coverage for single morphing filter trigger, context-aware drawer, and localization. */
final class SearchUiChecks {
    interface Work {void run()throws Exception;}
    static void ui(Instrumentation i,Work work)throws Exception{Throwable[] error={null};i.runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);i.waitForIdleSync();}
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static Object field(Object object,String name)throws Exception{return NavigationChecks.field(object,name);}
    static Object call(Object object,String name)throws Exception{Method m=object.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(object);}
    static TextView text(View root,String label){if(root instanceof TextView&&label.contentEquals(((TextView)root).getText()))return (TextView)root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int n=0;n<g.getChildCount();n++){TextView t=text(g.getChildAt(n),label);if(t!=null)return t;}}return null;}
    static TextView shownText(View root,String label){if(root.getVisibility()!=View.VISIBLE)return null;if(root instanceof TextView&&label.contentEquals(((TextView)root).getText()))return (TextView)root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int n=0;n<g.getChildCount();n++){TextView t=shownText(g.getChildAt(n),label);if(t!=null)return t;}}return null;}
    static TextView shownContains(View root,String part){if(root.getVisibility()!=View.VISIBLE)return null;if(root instanceof TextView&&((TextView)root).getText().toString().contains(part))return (TextView)root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int n=0;n<g.getChildCount();n++){TextView t=shownContains(g.getChildAt(n),part);if(t!=null)return t;}}return null;}
    static View desc(View root,String label){if(root.getContentDescription()!=null&&label.contentEquals(root.getContentDescription()))return root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int n=0;n<g.getChildCount();n++){View v=desc(g.getChildAt(n),label);if(v!=null)return v;}}return null;}
    static void click(View root,String label){TextView view=text(root,label);check(view!=null,"Missing control: "+label);check(view.performClick(),"Unclickable: "+label);}
    static void clickDesc(View root,String label){View view=desc(root,label);check(view!=null,"Missing control by desc: "+label);check(view.performClick(),"Unclickable: "+label);}
    static void dragSegment(SearchFilterSheet.SegmentedSliderBar bar,int fromIdx,int toIdx){
        LinearLayout row=(LinearLayout)bar.getChildAt(0);
        View from=row.getChildAt(fromIdx),to=row.getChildAt(toIdx);
        float y=row.getTop()+row.getHeight()*0.5f;
        float x0=row.getLeft()+from.getLeft()+from.getWidth()*0.5f;
        float x1=row.getLeft()+to.getLeft()+to.getWidth()*0.5f;
        long down=android.os.SystemClock.uptimeMillis();
        MotionEvent d=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,x0,y,0);
        bar.dispatchTouchEvent(d);d.recycle();
        for(int s=1;s<=6;s++){
            MotionEvent m=MotionEvent.obtain(down,down+s*16L,MotionEvent.ACTION_MOVE,x0+(x1-x0)*(s/6f),y,0);
            bar.dispatchTouchEvent(m);m.recycle();
        }
        MotionEvent u=MotionEvent.obtain(down,down+112L,MotionEvent.ACTION_UP,x1,y,0);
        bar.dispatchTouchEvent(u);u.recycle();
    }
    static void dragToggle(View toggle,boolean toChecked){
        float y=toggle.getHeight()*0.5f;
        float x0=toChecked?toggle.getWidth()*0.2f:toggle.getWidth()*0.8f;
        float x1=toChecked?toggle.getWidth()*0.85f:toggle.getWidth()*0.15f;
        long down=android.os.SystemClock.uptimeMillis();
        MotionEvent d=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,x0,y,0);
        toggle.dispatchTouchEvent(d);d.recycle();
        for(int s=1;s<=4;s++){
            MotionEvent m=MotionEvent.obtain(down,down+s*16L,MotionEvent.ACTION_MOVE,x0+(x1-x0)*(s/4f),y,0);
            toggle.dispatchTouchEvent(m);m.recycle();
        }
        MotionEvent u=MotionEvent.obtain(down,down+80L,MotionEvent.ACTION_UP,x1,y,0);
        toggle.dispatchTouchEvent(u);u.recycle();
    }
    static void screenshot(Activity a,View view,String name)throws Exception{check(view.getWidth()>0&&view.getHeight()>0,"Unlaid-out screenshot");Bitmap image=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(image));try(java.io.FileOutputStream out=a.openFileOutput(name,0)){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();}
    static void settle(Instrumentation i)throws Exception{android.os.SystemClock.sleep(260);i.waitForIdleSync();}
    static void bounds(View v){if(v.getVisibility()!=View.VISIBLE)return;if(v instanceof TextView && v.isClickable()){TextView t=(TextView)v;check(t.getHeight()>=40*v.getResources().getDisplayMetrics().density,"Small tap target: "+t.getText()+" height="+t.getHeight()+" density="+v.getResources().getDisplayMetrics().density);if(t.getLayout()!=null)check(t.getLayout().getHeight()<=t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom(),"Clipped button: "+t.getText());}if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++)bounds(g.getChildAt(n));}}
    private static void checkPaging(Instrumentation i, MainActivity a) throws Exception {
        ui(i, () -> {
            EditText search = (EditText) field(a.results, "search");
            search.requestFocus();
            search.setText("a");
            check(!a.results.startupMenu.isShown(), "Header still occupies search space");
        });
        NavigationChecks.await(i, () -> ((List<?>) field(a.results, "visible")).size() == 200);
        ui(i, () -> ((ListView) field(a.results, "list")).setSelection(199));
        NavigationChecks.await(i, () -> ((List<?>) field(a.results, "visible")).size() > 200);
        ui(i, () -> {
            ListView list = (ListView) field(a.results, "list");
            check(list.getFirstVisiblePosition() > 150, "Pagination lost scroll position");
            Set<String> ids = new HashSet<>();
            for (Object row : (List<?>) field(a.results, "visible")) {
                check(ids.add(((org.json.JSONObject) row).getString("id")), "Duplicate paged result");
            }
            check(ids.size() == list.getCount(), "Adapter out of sync");
            list.setSelection(list.getCount() - 1);
        });
        ui(i, () -> ((EditText) field(a.results, "search")).setText("苹果"));
        NavigationChecks.await(i, () -> !((List<?>) field(a.results, "visible")).isEmpty());
        ui(i, () -> {
            check((Integer) field(a.results, "searchLimit") == 200, "New query retained page limit");
            check(((ListView) field(a.results, "list")).getFirstVisiblePosition() == 0, "New query retained offset");
            check(((List<?>) field(a.results, "visible")).stream().anyMatch(row ->
                    "entry-2ed02c3e-eafd-5984-9c14-15c81b94d9fd".equals(((org.json.JSONObject) row).optString("id"))),
                    "Stale page replaced the new query");
            clickDesc(a.root, "返回");
            check(!a.results.searching && a.results.currentQuery().isEmpty(), "Search exit left a query");
        });
        NavigationChecks.await(i, () -> a.results.startupMenu.isShown());
    }

    static String run(Instrumentation i)throws Exception{
        SharedPreferences prefs=i.getTargetContext().getSharedPreferences("ui",0);Map<String,?> before=new HashMap<>(prefs.getAll());MainActivity[] host={null};
        try{
            prefs.edit().putString("language","zh").putString(TransliterationDisplay.PREF_KEY,TransliterationDisplay.STYLE_ALTAIC).putInt("scope",4).putInt("match",1).commit();
            host[0]=(MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));MainActivity a=host[0];
            ui(i,()->{View root=(View)field(a,"root");check(text(root,"Monggol Hitad Toli")!=null,"Home must render before dictionary loading");check(text(root,"蒙汉词典")==null,"Old loading title still visible");((EditText)field(a.results,"search")).setText("kereg");});
            NavigationChecks.await(i,()->(Boolean)field(a,"loaded"));
            ui(i,()->{
                check(text(a.root,"Monggol Hitad Toli")!=null,"Title missing");
                check(text(a.root,"蒙汉词典")==null,"Redundant heading");
                check(text(a.root,"输入指南")==null && text(a.root,"输入与转写指南")==null,"Duplicate guide");
                check((Integer)field(a.results,"scope")==0 && (Integer)field(a.results,"matchMode")==3,"Legacy Chinese scope not normalized");
                check(prefs.getInt("scope",-1)==0 && prefs.getInt("match",-1)==3,"Legacy scope persisted");
                check(((View)field(a.results,"filterDrawerHolder")).getVisibility()==View.GONE,"Inline drawer should default closed");
                check(((View)field(a.results,"activeSummaryText")).getVisibility()==View.GONE,"Trigger label should default hidden");
            });
            NavigationChecks.await(i,()->!((List<?>)field(a.results,"visible")).isEmpty());
            ui(i,()->{
                EditText search=(EditText)field(a.results,"search");
                check("kereg".contentEquals(search.getText()),"Startup lost pending query");
                check("搜蒙文、转写或中文".contentEquals(search.getHint()),"Default hint");
                search.setText("苹果");
            });
            NavigationChecks.await(i,()->{
                for(Object row:(List<?>)field(a.results,"visible"))
                    if("entry-2ed02c3e-eafd-5984-9c14-15c81b94d9fd".equals(((org.json.JSONObject)row).optString("id")))return true;
                return false;
            });
            ui(i,()->((EditText)field(a.results,"search")).setText("ХЯТАД"));
            NavigationChecks.await(i,()->!((List<?>)field(a.results,"visible")).isEmpty());
            checkPaging(i, a);
            ui(i,()->{
                ((EditText)field(a.results,"search")).setText("");
                screenshot(a,a.getWindow().getDecorView(),"search-home-zh.png");
                bounds(a.root);
                a.results.startupMenu.performClick();
                check(text(a.root,"输入与转写指南")!=null,"Guide missing in settings");
                check(desc(a.root,"返回") instanceof ImageButton && shownText(a.root,"返回")==null,
                        "Settings back control must be an accessible icon");
                clickDesc(a.root,"返回");
            });
            ui(i,()->{
                EditText search=(EditText)field(a.results,"search");
                search.requestFocus();
                clickDesc(a.root,"搜索筛选");
                check(search.hasFocus(),"Opening inline drawer must not drop keyboard focus");
                View drawer=(View)field(a.results,"filterDrawerHolder");
                check(drawer.getVisibility()==View.VISIBLE,"Inline drawer did not open");
                check(text(drawer,"恢复默认")==null && text(drawer,"重置")==null && text(drawer,"搜索范围")==null && text(drawer,"不分大小写")==null,"Redundant labels inside inline drawer");
                check(text(drawer,"全部")!=null && desc(drawer,"传统蒙古文")!=null && text(drawer,"mong\u0263ol")!=null && text(drawer,"\u043c\u043e\u043d\u0433\u043e\u043b")!=null,"Scope bar incomplete");
                check(shownText(drawer,"整词")==null && shownContains(drawer,"转写模糊")!=null,"All scope should show only fuzzy switch, not match row");
            });
            settle(i);
            ui(i,()->{
                bounds(a.root);
                screenshot(a,a.getWindow().getDecorView(),"search-all-zh.png");
                View drawer=(View)field(a.results,"filterDrawerHolder");
                clickDesc(drawer,"传统蒙古文");
                check(shownText(drawer,"包含")!=null && shownText(drawer,"整词")!=null && shownContains(drawer,"转写模糊")==null,"Traditional scope options mismatch");
                check("搜传统蒙古文".contentEquals(((EditText)field(a.results,"search")).getHint()),"Traditional hint");
            });
            settle(i);
            ui(i,()->{
                TextView triggerText=(TextView)field(a.results,"activeSummaryText");
                check(triggerText.getVisibility()==View.VISIBLE && "\u182e\u1823\u1829\u182d\u1823\u182f".contentEquals(triggerText.getText().toString()),"Morphing button should show horizontal mongol word");
                screenshot(a,a.getWindow().getDecorView(),"search-traditional-zh.png");
                View drawer=(View)field(a.results,"filterDrawerHolder");
                clickDesc(drawer,"转写字母");
                check((Integer)field(a.results,"scope")==2,"Scope not applied immediately");
                check(shownContains(drawer,"转写模糊")!=null && shownText(drawer,"整词")!=null,"Transliteration controls missing");
                check("搜转写字母".contentEquals(((EditText)field(a.results,"search")).getHint()),"Transliteration hint");
                click(drawer,"整词");
                check((Integer)field(a.results,"matchMode")==1 && prefs.getInt("match",-1)==1,"Whole mode not persisted");
            });
            settle(i);
            ui(i,()->{
                bounds(a.root);
                screenshot(a,a.getWindow().getDecorView(),"search-filter-zh.png");
                check("mong\u0263ol · 整词".contentEquals(((TextView)field(a.results,"activeSummaryText")).getText()),"Status row filter chip mismatch");
                View triggerIcon=(View)field(a.results,"filterTriggerIcon");
                check(triggerIcon.getWidth()==UiTheme.dp(a,20) && triggerIcon.getHeight()==UiTheme.dp(a,20),"Filter icon must remain fixed 20dp");
                SearchFilterSheet sheet=(SearchFilterSheet)field(a.results,"filterDrawer");
                SearchFilterSheet.SegmentedSliderBar scopeBar=(SearchFilterSheet.SegmentedSliderBar)field(sheet,"scopeBar");
                SearchFilterSheet.SegmentedSliderBar matchBar=(SearchFilterSheet.SegmentedSliderBar)field(sheet,"matchBar");
                View fuzzyToggle=(View)field(sheet,"fuzzyToggle");
                dragSegment(scopeBar,2,3);
                check((Integer)field(a.results,"scope")==3,"Dragging scope bar failed to switch to Cyrillic");
                dragSegment(matchBar,2,3);
                check((Integer)field(a.results,"matchMode")==2,"Dragging match bar failed to switch to Ends-with");
                dragSegment(scopeBar,3,2);
                check((Integer)field(a.results,"scope")==2,"Dragging scope bar back failed");
                dragToggle(fuzzyToggle,false);
                check(!(Boolean)field(a.results,"fuzzy"),"Dragging fuzzy switch off failed");
                dragToggle(fuzzyToggle,true);
                check((Boolean)field(a.results,"fuzzy"),"Dragging fuzzy switch on failed");
                dragSegment(matchBar,3,2);
                check((Integer)field(a.results,"matchMode")==1,"Dragging match bar back to Whole failed");
                clickDesc(a.root,"搜索筛选");
                check(((View)field(a.results,"filterDrawerHolder")).getVisibility()==View.GONE,"Inline drawer did not close");
                ((EditText)field(a.results,"search")).setText("kereg");
            });
            NavigationChecks.await(i,()->!((List<?>)field(a.results,"visible")).isEmpty());
            ui(i,()->{
                screenshot(a,a.getWindow().getDecorView(),"search-results-zh.png");
                clickDesc(a.root,"搜索筛选");
                check(((View)field(a.results,"filterDrawerHolder")).getVisibility()==View.VISIBLE,"Tapping morphing trigger pill did not reopen drawer");
                View drawer=(View)field(a.results,"filterDrawerHolder");
                click(drawer,"全部");
                check((Integer)field(a.results,"scope")==0 && (Integer)field(a.results,"matchMode")==3,"Returning to All did not reset matchMode to 3");
                check(shownText(drawer,"整词")==null,"All scope should collapse match bar");
                check(((View)field(a.results,"activeSummaryText")).getVisibility()==View.GONE,"Status filter label did not collapse back on defaults");
                clickDesc(drawer,"传统蒙古文");
                check(((View)field(a.results,"filterDot")).getVisibility()==View.VISIBLE,"Filter dot indicator missing");
                clickDesc(a.root,"清除筛选");
                check((Integer)field(a.results,"scope")==0 && (Integer)field(a.results,"matchMode")==3,"Clear chip did not reset scope/matchMode");
                check(((View)field(a.results,"filterDot")).getVisibility()==View.GONE && ((View)field(a.results,"activeFilterChip")).getVisibility()==View.GONE,"Clear chip did not hide indicator/chip");
                clickDesc(a.root,"搜索筛选");
                ((EditText)field(a.results,"search")).setText("kUcUn-dUr");
            });
            NavigationChecks.await(i,()->shownContains(a.root,"长生天气力里")!=null);
            ui(i,()->{
                ListView lv=(ListView)field(a.results,"list");
                lv.performItemClick(lv.getChildAt(0),0,0);
            });
            NavigationChecks.await(i,()->a.details);
            settle(i);
            ui(i,()->{
                VerticalTextView defView=null;
                java.util.ArrayDeque<View> q=new java.util.ArrayDeque<>();
                q.add(a.root);
                while(!q.isEmpty()){
                    View v=q.poll();
                    if(v instanceof VerticalTextView && ((VerticalTextView)v).getHighlightX()>=0f){defView=(VerticalTextView)v;break;}
                    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int c=0;c<g.getChildCount();c++)q.add(g.getChildAt(c));}
                }
                check(defView!=null,"Detail screen must highlight matched example span");
                check(desc(a.root,"返回") instanceof ImageButton && shownText(a.root,"返回")==null,
                        "Detail back control must be an accessible icon");
                clickDesc(a.root,"返回");
            });
            NavigationChecks.await(i,()->!a.details);
            ui(i,()->{
                ((EditText)field(a.results,"search")).setText("");
                prefs.edit().putString("language","en").commit();
                call(a,"home");
                clickDesc(a.root,"Search filters");
            });
            ui(i,()->{
                View drawer=(View)field(a.results,"filterDrawerHolder");
                check(text(drawer,"All")!=null && text(drawer,"Reset")==null && text(drawer,"Search in")==null,"English drawer has redundant text");
                clickDesc(drawer,"Cyrillic Mongolian");
                check(shownText(drawer,"Exact")!=null && shownContains(drawer,"Fuzzy")==null,"Cyrillic English controls mismatch");
                check("Cyrillic Mongolian".contentEquals(((EditText)field(a.results,"search")).getHint()),"English hint");
            });
            settle(i);
            ui(i,()->{
                bounds(a.root);
                screenshot(a,a.getWindow().getDecorView(),"search-filter-en.png");
                clickDesc(a.root,"Search filters");
            });
            ui(i,()->{
                UiTheme.Palette colors=UiTheme.colors(a);
                boolean night=(a.getResources().getConfiguration().uiMode & 48)==32;
                check(colors.BG==(night?Color.BLACK:0xfff6f6f6),"Unexpected canvas color");
                check(text(a.root,"Monggol Hitad Toli").getCurrentTextColor()==colors.INK,"Title contrast");
                check(((ListView)field(a.results,"list")).getOnItemLongClickListener()==null,"Unexpected search result long-click listener");
                org.json.JSONObject entry=a.entries.get(0);
                Dialog[] sheets={a.settings.languagePicker(),
                        a.settings.transliterationPicker(),a.transfers.packages()};
                View transfers = sheets[sheets.length-1].getWindow().getDecorView();
                check(text(transfers, UiText.get(a,"导入词库 ZIP（先预览）"))!=null
                        && text(transfers, UiText.get(a,"导出词库与本地语音 ZIP"))!=null
                        && text(transfers, "从 ZIP 恢复学习进度")==null
                        && text(transfers, "Restore study progress from ZIP")==null, "Unexpected dictionary actions");
                for(Dialog sheet:sheets){
                    check(sheet.isShowing()&&sheet.getWindow().getAttributes().gravity==Gravity.BOTTOM,"Expected bottom sheet");
                    click(sheet.getWindow().getDecorView(),UiText.get(a,"取消"));
                    check(!sheet.isShowing(),"Cancel did not dismiss sheet");
                }
                a.detailScreen.detail(entry);
            });
            ui(i,()->screenshot(a,a.getWindow().getDecorView(),"entry-detail.png"));
            prefs.edit().putString("language","zh").commit();
            OptionalNChecks.run(i,a);
            SearchChecks.run();
            return "PASS: single morphing filter trigger, zero-bloat All scope, context-aware whole-word row, horizontal mongol pill, overlay order parity, keyboard preservation, Chinese/English bounds, and detail rendering.";
        }finally{
            if(host[0]!=null)ui(i,()->host[0].finish());
            SharedPreferences.Editor e=prefs.edit().clear();for(Map.Entry<String,?> item:before.entrySet()){Object value=item.getValue();String key=item.getKey();if(value instanceof String)e.putString(key,(String)value);else if(value instanceof Boolean)e.putBoolean(key,(Boolean)value);else if(value instanceof Integer)e.putInt(key,(Integer)value);else if(value instanceof Long)e.putLong(key,(Long)value);else if(value instanceof Float)e.putFloat(key,(Float)value);else if(value instanceof Set)e.putStringSet(key,(Set<String>)value);}e.commit();
        }
    }
}
