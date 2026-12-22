package org.example.mongoldictionary;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.util.*;

/** Runtime regression coverage for search controls and localized layout. */
final class SearchUiChecks {
    interface Work {void run()throws Exception;}
    static void ui(Instrumentation i,Work work)throws Exception{Throwable[] error={null};i.runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);i.waitForIdleSync();}
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static Object field(Object object,String name)throws Exception{return NavigationChecks.field(object,name);}
    static Object call(Object object,String name)throws Exception{Method m=object.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(object);}
    static void put(Object object,String name,Object value)throws Exception{Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);f.set(object,value);}
    static TextView text(View root,String label){if(root instanceof TextView&&label.contentEquals(((TextView)root).getText()))return (TextView)root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int n=0;n<g.getChildCount();n++){TextView t=text(g.getChildAt(n),label);if(t!=null)return t;}}return null;}
    static void click(View root,String label){TextView view=text(root,label);check(view!=null,"Missing control: "+label);check(view.performClick(),"Unclickable: "+label);}
    static void screenshot(Activity a,View view,String name)throws Exception{check(view.getWidth()>0&&view.getHeight()>0,"Unlaid-out screenshot");Bitmap image=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(image));try(java.io.FileOutputStream out=a.openFileOutput(name,0)){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();}
    static void bounds(View v){if(v.getVisibility()!=View.VISIBLE)return;if(v instanceof TextView && v.isClickable()){TextView t=(TextView)v;check(t.getHeight()>=40*v.getResources().getDisplayMetrics().density,"Small tap target: "+t.getText()+" height="+t.getHeight()+" density="+v.getResources().getDisplayMetrics().density);if(t.getLayout()!=null)check(t.getLayout().getHeight()<=t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom(),"Clipped button: "+t.getText());}if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++)bounds(g.getChildAt(n));}}
    static String run(Instrumentation i)throws Exception{
        SharedPreferences prefs=i.getTargetContext().getSharedPreferences("ui",0);Map<String,?> before=new HashMap<>(prefs.getAll());MainActivity[] host={null};Dialog[] dialog={null};
        try{
            prefs.edit().putString("language","zh").putInt("scope",4).putInt("match",1).commit();
            host[0]=(MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));MainActivity a=host[0];
            ui(i,()->{View root=(View)field(a,"root");check(text(root,"Monggol Hitad Toli")!=null,"Home must render before dictionary loading");check(text(root,"蒙汉词典")==null,"Old loading title still visible");((EditText)field(a.results,"search")).setText("kereg");});
            NavigationChecks.await(i,()->(Boolean)field(a,"loaded"));
            ui(i,()->{
                check(text(a.root,"Monggol Hitad Toli")!=null,"Title missing");
                check(text(a.root,"蒙汉词典")==null,"Redundant heading");
                check(text(a.root,"输入指南")==null && text(a.root,"输入与转写指南")==null,"Duplicate guide");
                check((Integer)field(a.results,"scope")==0 && (Integer)field(a.results,"matchMode")==3,"Legacy Chinese scope not normalized");
                check(prefs.getInt("scope",-1)==0 && prefs.getInt("match",-1)==3,"Legacy scope persisted");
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
            ui(i,()->((EditText)field(a.results,"search")).setText(""));
            ui(i,()->{
                screenshot(a,a.getWindow().getDecorView(),"search-home-zh.png");
                a.results.startupMenu.performClick();
                check(text(a.root,"输入与转写指南")!=null,"Guide missing in settings");
                a.closeSettings();
            });
            ui(i,()->dialog[0]=(Dialog)call(a.results,"filters"));
            ui(i,()->{
                View root=dialog[0].getWindow().getDecorView();
                check(text(root,"中文释义")==null && text(root,"匹配方式")==null && text(root,"精确")==null,"Unexpected all-field controls");
                check(text(root,"不分大小写")!=null && text(root,"转写模糊查询")!=null,"All-field options");
                ViewGroup bottom=(ViewGroup)text(root,"全部字段").getParent();
                check(bottom.getChildCount()==2 && bottom.getChildAt(0)==text(root,"西里尔蒙古文") && bottom.getChildAt(1)==text(root,"全部字段"),"Scope order");
                bounds(root);
                screenshot(a,root,"search-all-zh.png");
                click(root,"传统蒙古文");
                check(text(root,"匹配方式")!=null && text(root,"搜索选项")==null && text(root,"不分大小写")==null && text(root,"转写模糊查询")==null,"Traditional scope options");
                check("搜传统蒙古文".contentEquals(((EditText)field(a.results,"search")).getHint()),"Traditional hint");
            });
            ui(i,()->{
                View root=dialog[0].getWindow().getDecorView();
                screenshot(a,root,"search-traditional-zh.png");
                click(root,"转写字母");
                check((Integer)field(a.results,"scope")==2,"Scope not applied immediately");
                check(text(root,"精确").isEnabled() && text(root,"转写模糊查询")!=null && text(root,"不分大小写")!=null,"Transliteration controls");
                check("搜转写字母".contentEquals(((EditText)field(a.results,"search")).getHint()),"Transliteration hint");
            });
            ui(i,()->{View root=dialog[0].getWindow().getDecorView();click(root,"精确");check((Integer)field(a.results,"matchMode")==1,"Exact mode not applied");check(prefs.getInt("match",-1)==1,"Mode not persisted");});
            ui(i,()->{View root=dialog[0].getWindow().getDecorView();screenshot(a,root,"search-filter-zh.png");bounds(root);dialog[0].dismiss();});
            ui(i,()->{TextView tag=(TextView)field(a.results,"filterTag");check(tag.getTextSize()/a.getResources().getDisplayMetrics().scaledDensity<=12.1,"Tag text too large");((View)tag.getParent()).performClick();check((Integer)field(a.results,"scope")==0&&(Integer)field(a.results,"matchMode")==3,"Tag did not restore full text");check(((View)tag.getParent()).getVisibility()==View.GONE,"Tag not hidden");((EditText)field(a.results,"search")).requestFocus();((EditText)field(a.results,"search")).setText("kereg");});
            NavigationChecks.await(i,()->!((List<?>)field(a.results,"visible")).isEmpty());
            ui(i,()->{check((Boolean)field(a.results,"searching"),"Focus did not enter search");screenshot(a,a.getWindow().getDecorView(),"search-results-zh.png");dialog[0]=(Dialog)call(a.results,"filters");});
            ui(i,()->{
                View root=dialog[0].getWindow().getDecorView();
                click(root,"西里尔蒙古文");
                check(text(root,"匹配方式")!=null && text(root,"转写模糊查询")==null && text(root,"不分大小写")!=null,"Cyrillic controls");
                check("搜西里尔蒙古文".contentEquals(((EditText)field(a.results,"search")).getHint()),"Cyrillic hint");
                click(root,"恢复默认");
                check((Integer)field(a.results,"scope")==0 && (Integer)field(a.results,"matchMode")==3,"Reset lost full-text binding");
                check("搜蒙文、转写或中文".contentEquals(((EditText)field(a.results,"search")).getHint()),"Reset hint");
                dialog[0].dismiss();
                prefs.edit().putString("language","en").commit();
                dialog[0]=(Dialog)call(a.results,"filters");
            });
            ui(i,()->{
                View root=dialog[0].getWindow().getDecorView();
                check(text(root,"Search filters")!=null && text(root,"Chinese definition")==null && text(root,"Match type")==null,"English all-field controls");
                click(root,"Cyrillic Mongolian");
                check(text(root,"Ignore case")!=null,"Missing inline options");
                check("Cyrillic Mongolian".contentEquals(((EditText)field(a.results,"search")).getHint()),"English hint");
            });
            ui(i,()->{View root=dialog[0].getWindow().getDecorView();bounds(root);screenshot(a,root,"search-filter-en.png");click(root,"Done");check(!dialog[0].isShowing(),"Done did not close sheet");});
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
            return "PASS: real activity startup, legacy scope migration, Chinese search, settings guide, scope hints, immediate scope/mode persistence, full-text binding, compact tag clearing, real kereg results, conditional fuzzy controls, reset, Chinese/English button bounds, existing search rules; three bottom sheets, detail rendering and optional-n search, alignment, vertical and horizontal selection handles, system toolbar, cross-column Unicode copy and scrolling.";
        }finally{
            if(host[0]!=null)ui(i,()->{if(dialog[0]!=null)dialog[0].dismiss();host[0].finish();});
            SharedPreferences.Editor e=prefs.edit().clear();for(Map.Entry<String,?> item:before.entrySet()){Object value=item.getValue();String key=item.getKey();if(value instanceof String)e.putString(key,(String)value);else if(value instanceof Boolean)e.putBoolean(key,(Boolean)value);else if(value instanceof Integer)e.putInt(key,(Integer)value);else if(value instanceof Long)e.putLong(key,(Long)value);else if(value instanceof Float)e.putFloat(key,(Float)value);else if(value instanceof Set)e.putStringSet(key,(Set<String>)value);}e.commit();
        }
    }
}
