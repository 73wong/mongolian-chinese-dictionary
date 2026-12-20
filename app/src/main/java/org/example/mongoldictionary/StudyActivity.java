package org.example.mongoldictionary;

import android.app.*;
import android.os.Bundle;
import android.graphics.Color;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;

public class StudyActivity extends Activity {
    private StudyStore study;
    private DictionaryStore dictionary;
    private Map<String,JSONObject> entries=new LinkedHashMap<>();
    private LinearLayout root,body;
    private android.media.MediaPlayer player;
    private WordAudioView wordAudio;
    private String current,undoId;
    private String pausedCard;
    private boolean pausedRevealed,pausedHinted;
    private int pausedScroll;
    private ScrollView pageScroll;
    private JSONObject undo;
    private boolean revealed,hinted;
    private boolean calendarOpen;
    private boolean roundOpen;
    private boolean loading;
    private String dataStamp="",displayLanguage="",displayTranslit="",displayDay="";
    private String stamp(){StringBuilder value=new StringBuilder();for(String name:new String[]{"study-v1.json","dictionary-v1.json"}){File file=new File(getFilesDir(),name);value.append(file.lastModified()).append(':').append(file.length()).append(';');}return value.toString();}
    @Override protected void onResume(){super.onResume();if(study!=null&&!loading){
        if(!stamp().equals(dataStamp)){Bundle state=new Bundle();state.putString("card",current);state.putBoolean("revealed",revealed);state.putBoolean("hinted",hinted);undo=null;load(state);}
        else if(!displayLanguage.equals(UiText.language(this))||!displayTranslit.equals(TransliterationDisplay.style(this))||!displayDay.equals(java.time.LocalDate.now().toString())){if(current!=null)card();else dashboard();}
    }}
    private String tr(String s){return UiText.get(this,s);}
    private java.time.YearMonth calendarMonth=java.time.YearMonth.now();
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle saved){super.onCreate(saved);
        if(saved!=null){pausedCard=saved.getString("pausedCard");pausedRevealed=saved.getBoolean("pausedRevealed");pausedHinted=saved.getBoolean("pausedHinted");pausedScroll=saved.getInt("pausedScroll");}
        load(saved);
    }
    private void load(Bundle saved){
        final long loadStart=android.os.SystemClock.elapsedRealtime();
        loading=true;
        shell(tr("学习"));ProgressBar progress=new ProgressBar(this);body.addView(progress);
        new Thread(()->{
            try {
                DictionaryStore loadedDictionary=new DictionaryStore(this);
                StudyStore loadedStudy=new StudyStore(this);
                long stateReady=android.os.SystemClock.elapsedRealtime();
                List<JSONObject> rows=loadedDictionary.load();
                long dictionaryReady=android.os.SystemClock.elapsedRealtime();
                Map<String,JSONObject> loadedEntries;
                if(rows instanceof IndexedDictionary)loadedEntries=((IndexedDictionary)rows).byId();
                else {loadedEntries=new LinkedHashMap<>();for(JSONObject row:rows)loadedEntries.put(row.getString("id"),row);}
                long indexReady=android.os.SystemClock.elapsedRealtime();
                android.util.Log.i("StudyPerf","state_ms="+(stateReady-loadStart)+" dictionary_ms="+(dictionaryReady-stateReady)+" id_index_ms="+(indexReady-dictionaryReady));
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    dictionary=loadedDictionary;study=loadedStudy;entries=loadedEntries;loading=false;dataStamp=stamp();
                    if(saved!=null){current=saved.getString("card");revealed=saved.getBoolean("revealed");hinted=saved.getBoolean("hinted");}
                    if(current!=null&&entries.containsKey(current)&&study.contains(current)&&!study.paused(current)&&study.round(entries.keySet(),System.currentTimeMillis())!=null)card();else dashboard();
                    android.util.Log.i("StudyPerf","ready_ms="+(android.os.SystemClock.elapsedRealtime()-loadStart));
                });
            }catch(Exception e){runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                new AlertDialog.Builder(this).setTitle(tr("学习记录未能加载")).setMessage(tr("请保留应用数据。")+e.getMessage()).setPositiveButton(tr("返回"),(d,w)->finish()).setCancelable(false).show();
            });}
        },"study-loader").start();
    }

    private void shell(String title){stop();displayLanguage=UiText.language(this);displayTranslit=TransliterationDisplay.style(this);displayDay=java.time.LocalDate.now().toString();root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(16),dp(12),dp(16),dp(8));root.setBackgroundColor(UiTheme.colors(this).BG);setContentView(root);
        LinearLayout top=new LinearLayout(this);top.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(top);TextView heading=new TextView(this);heading.setText(title);heading.setTextSize(25);heading.setTextColor(UiTheme.colors(this).INK);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));if(title.equals(tr("学习")))AppNavigation.settings(this,top,()->AppNavigation.open(this,MainActivity.class,"settings"));
        ScrollView scroll=new ScrollView(this);pageScroll=scroll;body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    private TextView text(String value,int size){TextView t=new TextView(this);t.setText(DictionaryFont.apply(this,value));t.setTextIsSelectable(true);t.setTextSize(size);t.setTextColor(UiTheme.colors(this).INK);t.setPadding(0,dp(8),0,dp(8));body.addView(t);return t;}
    private Button button(String title,Runnable action){return control(body,title,action,false);}
    private Button control(LinearLayout parent,String title,Runnable action,boolean primary){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(16);b.setTextColor(primary?UiTheme.colors(this).SURFACE:UiTheme.colors(this).INK);android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(primary?UiTheme.colors(this).INK:UiTheme.colors(this).SURFACE_SUBTLE);bg.setCornerRadius(dp(14));b.setBackground(bg);b.setMinHeight(dp(50));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));parent.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
    private LinearLayout panel(){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(12),dp(18),dp(12));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(UiTheme.colors(this).SURFACE);bg.setCornerRadius(dp(20));box.setBackground(bg);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(12),0,dp(16));body.addView(box,lp);return box;}
    interface Change{void run()throws Exception;}
    private boolean change(Change operation){try{operation.run();return true;}catch(Exception e){new AlertDialog.Builder(this).setTitle(UiText.get(StudyActivity.this,"未完成")).setMessage(e.getMessage()).setPositiveButton(UiText.get(StudyActivity.this,"知道了"),null).show();return false;}}
    private void vertical(String value,int size,int height,JSONObject row){HorizontalScrollView s=new HorizontalScrollView(this);s.addView(new VerticalTextView(this,value,size,height).annotate(row));body.addView(s);}
    private Button link(LinearLayout parent,String title,Runnable action){Button b=control(parent,title,action,false);b.setBackgroundColor(Color.TRANSPARENT);b.setElevation(0);return b;}
    private void studyNavigation(){AppNavigation.bar(this,root,1);}
    private void dashboard(){calendarOpen=false;roundOpen=false;current=null;revealed=false;hinted=false;shell(tr("学习"));long now=System.currentTimeMillis();int[] counts=study.counts(entries.keySet(),now);
        int fresh=study.pauseNew()?0:Math.min(counts[2],Math.max(0,study.limit()-study.introducedToday(now)));
        LinearLayout original=body;body=panel();
        text(tr("待复习 ")+counts[1]+"   ·   "+tr("新词 ")+fresh,24);
        JSONObject r=study.round(entries.keySet(),now);boolean pending=r!=null&&r.optInt("index")<r.optJSONArray("ids").length();
        String title=pending?tr("继续学习"):counts[1]>0?tr("开始复习")+" · "+counts[1]+tr("词"):fresh>0?tr("开始学习")+" · "+fresh+tr("词"):tr("暂无待学任务");
        control(body,title,()->{if(!pending&&!change(()->study.startRound(entries.keySet(),System.currentTimeMillis())))return;next();},true).setEnabled(pending||counts[1]+fresh>0);
        body=original;if(counts[0]==0)text(tr("先在我的词表中加入想学的词"),16);
        LinearLayout heading=new LinearLayout(this);heading.setGravity(android.view.Gravity.CENTER_VERTICAL);body.addView(heading);TextView caption=new TextView(this);caption.setText(tr("学习记录"));caption.setTextSize(19);caption.setTextColor(UiTheme.colors(this).INK);heading.addView(caption,new LinearLayout.LayoutParams(0,-2,1));Button all=link(heading,tr("查看全部")+" ›",()->calendar());all.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        Map<String,StudyStore.DayStats> stats=study.calendar();java.time.LocalDate today=java.time.LocalDate.now();
        java.time.format.DateTimeFormatter format=java.time.format.DateTimeFormatter.ofPattern(UiText.language(this).equals("en")?"MMM d":"M月d日",UiText.language(this).equals("en")?java.util.Locale.ENGLISH:java.util.Locale.CHINESE);
        java.time.LocalDate weekStart=today.minusDays(today.getDayOfWeek().getValue()%7);
        text(weekStart.format(format)+" — "+weekStart.plusDays(6).format(format),13);
        LinearLayout week=new LinearLayout(this);body.addView(week);String[] weekdays={"日","月","火","水","木","金","土"};
        for(int i=0;i<7;i++){java.time.LocalDate date=weekStart.plusDays(i);StudyStore.DayStats value=stats.get(date.toString());int n=value==null?0:value.words.size();TextView tile=new TextView(this);tile.setGravity(17);tile.setTextSize(12);tile.setText(tile.getContext().getString(R.string.week_tile, weekdays[date.getDayOfWeek().getValue()%7], date.getDayOfMonth(), n==0?"—":n));tile.setContentDescription(date+" · "+n);tile.setTextColor(n>0?UiTheme.colors(this).SURFACE:UiTheme.colors(this).INK);android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(n>0?UiTheme.colors(this).INK:UiTheme.colors(this).SURFACE_SUBTLE);bg.setCornerRadius(dp(8));if(date.equals(today))bg.setStroke(dp(2),UiTheme.colors(this).INK);tile.setBackground(bg);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(74),1);lp.setMargins(dp(2),dp(4),dp(2),dp(4));week.addView(tile,lp);tile.setEnabled(!date.isAfter(today));tile.setAlpha(date.isAfter(today)?.3f:1f);tile.setOnClickListener(v->dayDetails(date.toString(),value));}
        text(tr("每日完成词数 · 描边为今天"),13);
        StudyRecordsView.preview(this,body,stats);Button words=link(body,tr("我的词表")+"  ›",()->wordList());words.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
        if(undo!=null)link(body,tr("撤销上一次评分"),()->undo());studyNavigation();
    }
    private void wordList(){calendarOpen=true;current=null;shell(tr("我的词表"));button(tr("随机选词 · 连同相关短语"),()->randomOptions());button(tr("手动选择词条（连同相关短语）"),()->choose());button(tr("学习词表 · 暂停 / 恢复"),()->manage());button(tr("学习设置"),()->settings());}
    private boolean selectionBusy;
    private <T> void selectionWork(java.util.concurrent.Callable<T> work,java.util.function.Consumer<T> result){
        if(selectionBusy)return;selectionBusy=true;LinearLayout screen=root;
        ProgressBar progress=new ProgressBar(this);body.addView(progress);
        new Thread(()->{try{T value=work.call();runOnUiThread(()->{selectionBusy=false;if(progress.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)progress.getParent()).removeView(progress);if(!isFinishing()&&!isDestroyed()&&root==screen)result.accept(value);});}
            catch(Exception e){runOnUiThread(()->{selectionBusy=false;if(progress.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)progress.getParent()).removeView(progress);if(!isFinishing())Toast.makeText(this,tr("词库未能加载。请保留应用数据，检查存储空间后重试。"),Toast.LENGTH_LONG).show();});}},"study-selection").start();
    }
    private Set<String> enrolledIds(){Set<String> ids=new HashSet<>();for(String id:entries.keySet())if(study.contains(id))ids.add(id);return ids;}
    private void choose(){
        Set<String> enrolled=enrolledIds();Map<String,JSONObject> snapshot=entries;
        selectionWork(()->{List<String> ids=new ArrayList<>(),labels=new ArrayList<>();for(JSONObject row:snapshot.values())if(!enrolled.contains(row.optString("id"))){ids.add(row.optString("id"));labels.add(TransliterationDisplay.format(StudyActivity.this,row.optString("transliteration"))+" · "+summary(row));}return Arrays.asList(ids,labels);},prepared->{
            List<String> ids=prepared.get(0),labels=prepared.get(1);
            if(ids.isEmpty()){text(tr("所有词条都已加入学习。"),16);return;}boolean[] selected=new boolean[ids.size()];
            new AlertDialog.Builder(this).setTitle(tr("选择要学习的词")).setMultiChoiceItems(labels.toArray(new String[0]),selected,(d,w,b)->selected[w]=b)
                .setNegativeButton(tr("取消"),null).setPositiveButton(tr("加入"),(d,w)->{List<String> chosen=new ArrayList<>();for(int i=0;i<ids.size();i++)if(selected[i])chosen.add(ids.get(i));selectionWork(()->WordFamilies.expand(chosen,snapshot.values()),expanded->confirmGroup(expanded,false,0));}).show();
        });
    }
    private void randomOptions(){
        new AlertDialog.Builder(this).setTitle(UiText.get(StudyActivity.this,"随机抽取多少组？"))
            .setItems(new String[]{UiText.get(StudyActivity.this,"1 组"),UiText.get(StudyActivity.this,"3 组"),UiText.get(StudyActivity.this,"5 组")},(d,w)->randomGroup(new int[]{1,3,5}[w])).setNegativeButton(UiText.get(StudyActivity.this,"取消"),null).show();
    }
    private void randomGroup(int count){Set<String> enrolled=enrolledIds();Map<String,JSONObject> snapshot=entries;
        selectionWork(()->WordFamilies.random(snapshot.values(),enrolled,count,new Random()),selected->{
            if(selected.isEmpty()){new AlertDialog.Builder(this).setMessage(tr("所有词组都已加入学习。已暂停的词可在学习词表恢复。")).setPositiveButton(tr("知道了"),null).show();return;}
            confirmGroup(selected,true,count);
        });
    }
    private void confirmGroup(List<String> ids,boolean random,int requested){
        if(ids.isEmpty())return;int added=0;StringBuilder preview=new StringBuilder();Set<String> families=new HashSet<>();
        for(String id:ids){JSONObject row=entries.get(id);families.add(WordFamilies.family(row));if(!study.contains(id)){added++;preview.append("\n").append(TransliterationDisplay.format(StudyActivity.this,row.optString("transliteration")));}}
        if(added==0){Toast.makeText(this,UiText.get(StudyActivity.this,"所选词组已全部加入"),Toast.LENGTH_SHORT).show();return;}
        String message=UiText.get(StudyActivity.this,"本次 ")+families.size()+UiText.get(StudyActivity.this," 组，共 ")+ids.size()+UiText.get(StudyActivity.this," 条；新增 ")+added+" 条。\n相关短语一起加入，已有进度不变。每天仍按新词上限学习。\n\n将新增："+preview;
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(UiText.get(StudyActivity.this,"确认整组加入")).setMessage(message)
            .setNegativeButton(UiText.get(StudyActivity.this,"取消"),null).setPositiveButton(UiText.get(StudyActivity.this,"加入整组"),(d,w)->{if(change(()->study.add(ids))){undo=null;dashboard();}});
        if(random)dialog.setNeutralButton(UiText.get(StudyActivity.this,"换一批"),(d,w)->randomGroup(requested));dialog.show();
    }
    private void calendar(){calendarOpen=true;current=null;shell(tr("学习记录"));
        new StudyRecordsView(this,body,study.calendar(),entries,calendarMonth,m->calendarMonth=m);
    }
    private void dayDetails(String day,StudyStore.DayStats stats){
        calendarMonth=java.time.YearMonth.from(java.time.LocalDate.parse(day));
        calendarOpen=true;current=null;shell(tr("学习记录"));
        StudyRecordsView records=new StudyRecordsView(this,body,study.calendar(),entries,calendarMonth,m->calendarMonth=m);
        records.select(java.time.LocalDate.parse(day));
    }
    private void manage(){List<String> ids=new ArrayList<>(),labels=new ArrayList<>();for(String id:entries.keySet())if(study.contains(id)){JSONObject row=entries.get(id);ids.add(id);labels.add((study.paused(id)?UiText.get(StudyActivity.this,"已暂停 · "):UiText.get(StudyActivity.this,"学习中 · "))+TransliterationDisplay.format(StudyActivity.this,row.optString("transliteration")));}
        new AlertDialog.Builder(this).setTitle(UiText.get(StudyActivity.this,"点击暂停或恢复（保留进度）")).setItems(labels.toArray(new String[0]),(d,w)->{String id=ids.get(w);if(change(()->study.pause(id,!study.paused(id)))){undo=null;dashboard();}}).setNegativeButton(UiText.get(StudyActivity.this,"返回"),null).show();
    }
    private void settings(){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),0,dp(20),0);EditText number=new EditText(this);number.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);number.setText(String.valueOf(study.limit()));number.setHint(UiText.get(StudyActivity.this,"每日新词 1—50"));box.addView(number);CheckBox paused=new CheckBox(this);paused.setText(UiText.get(StudyActivity.this,"暂停学习新词"));paused.setChecked(study.pauseNew());box.addView(paused);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(UiText.get(StudyActivity.this,"每日新词 1—50")).setView(box).setNegativeButton(UiText.get(StudyActivity.this,"取消"),null).setPositiveButton(UiText.get(StudyActivity.this,"保存"),null).create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{if(change(()->study.settings(Integer.parseInt(number.getText().toString()),paused.isChecked()))){undo=null;dialog.dismiss();dashboard();}}));dialog.show();
    }
    private void next(){JSONObject r=study.round(entries.keySet(),System.currentTimeMillis());if(r==null){dashboard();return;}JSONArray ids=r.optJSONArray("ids");int index=r.optInt("index");if(index>=ids.length()){finished();return;}current=ids.optString(index);if(study.paused(current)){if(change(()->study.defer(current,System.currentTimeMillis())))next();return;}revealed=current.equals(pausedCard)&&pausedRevealed;hinted=current.equals(pausedCard)&&pausedHinted;roundOpen=true;card();if(current.equals(pausedCard)){int y=pausedScroll;pageScroll.post(()->pageScroll.scrollTo(0,y));}pausedCard=null;}
    private static String summary(JSONObject row){String s=ReferenceDefinitions.text(row);int end=s.length();for(String mark:new String[]{"：",":","②","；"}){int i=s.indexOf(mark);if(i>0)end=Math.min(end,i);}return s.substring(0,end);}
    private void finished(){current=null;roundOpen=true;shell(tr("这一轮完成了"));JSONObject r=study.round(entries.keySet(),System.currentTimeMillis());JSONArray results=r==null?new JSONArray():r.optJSONArray("results");int fresh=0,review=0,hard=0,skipped=0;
        for(int i=0;i<results.length();i++){JSONObject item=results.optJSONObject(i);int rating=item.optInt("rating");if(rating<0){skipped++;continue;}if(item.optBoolean("fresh"))fresh++;else review++;if(rating<2&&!item.optBoolean("fresh"))hard++;}
        text((fresh+review)+tr(" 个词"),36);text(tr("新学 ")+fresh+" · "+tr("复习 ")+review,20);text(tr("需要巩固：")+hard,18);text(tr("稍后再学：")+skipped,18);text(tr("完成一轮不代表永久掌握，后续按计划复习。"),14);
        if(undo!=null)button(tr("撤销上一次评分"),()->undo());control(root,tr("再学一轮"),()->{if(change(()->study.startRound(entries.keySet(),System.currentTimeMillis())))next();},false).setEnabled(!study.queue(entries.keySet(),System.currentTimeMillis()).isEmpty());
    }
    private void card(){JSONObject row=entries.get(current);if(row==null){dashboard();return;}roundOpen=true;boolean fresh=study.fresh(current);shell(tr(fresh?"认识新词":"回忆含义"));JSONObject r=study.round(entries.keySet(),System.currentTimeMillis());
        if(r!=null){text((r.optInt("index")+1)+" / "+r.optJSONArray("ids").length(),14);ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(r.optJSONArray("ids").length());progress.setProgress(r.optInt("index"));body.addView(progress);}
        boolean answer=revealed||fresh;text(tr(fresh?"先认识词形与含义，再开始练习":answer?"核对含义后，按实际回忆情况评分":"先回忆含义，再显示答案"),14);wordAudio=new WordAudioView(this,row.optString("mongolian"),38,220,dictionary.audio(row),()->{if(!answer)hinted=true;});wordAudio.centerHeadword();body.addView(wordAudio,new LinearLayout.LayoutParams(-1,-2));
        wordAudio.setUndoSwipe(()->{if(undo!=null){undo();Toast.makeText(this,UiText.language(this).equals("en")?"Last rating undone":"已撤销上一次评分",Toast.LENGTH_SHORT).show();}});
        android.content.SharedPreferences gesturePrefs=getSharedPreferences("study-gestures",MODE_PRIVATE);
        if(!gesturePrefs.getBoolean("word-swipe-shown",false)){
            text(UiText.language(this).equals("en")?"Swipe right on the Mongolian headword to undo the last rating.":"在上方蒙古文词头区域右滑，撤销上一次评分。",13);
            gesturePrefs.edit().putBoolean("word-swipe-shown",true).apply();
        }
        if(answer){text(TransliterationDisplay.format(this,row.optString("transliteration")),23).setGravity(android.view.Gravity.CENTER);
            if(!row.optString("pronunciation").isEmpty())text(PronunciationDisplay.format(row.optString("pronunciation")),23).setGravity(android.view.Gravity.CENTER);if(!row.optString("pronunciation_extra").isEmpty())text(row.optString("pronunciation_extra").replace("\n",", "),23).setGravity(android.view.Gravity.CENTER);
            if(hinted)text(tr("已用提示：请选择忘记或费力想起"),13);
            vertical(ReferenceDefinitions.text(row),22,300,row);
        }else{if(hinted)text(TransliterationDisplay.format(this,row.optString("transliteration")),22);else button(tr("查看转写提示"),()->{hinted=true;card();});}

        if(!answer){control(root,tr("显示答案"),()->{revealed=true;card();},true);return;}
        if(fresh){control(root,tr("已认识，稍后练习"),()->complete(0),true);return;}
        String[] names={"忘记了","费力想起","记得","很轻松"};for(int line=0;line<2;line++){LinearLayout pair=new LinearLayout(this);root.addView(pair);for(int j=0;j<2;j++){final int rating=line*2+j;String delay=rating==0?tr("1 分钟后"):study.interval(current,rating)+tr(" 天后");Button b=control(pair,tr(names[rating])+" · "+delay,()->complete(rating),rating==2);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));b.setLayoutParams(lp);b.setTextSize(14);b.setEnabled(!hinted||rating<2);}}
    }
    private void complete(int rating){String id=current;try{JSONObject before=study.snapshot();if(rating<0)study.defer(id,System.currentTimeMillis());else study.rate(id,rating,System.currentTimeMillis(),hinted);undo=before;undoId=id;next();}catch(Exception e){new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton(tr("知道了"),null).show();}}
    private void undo(){if(undo==null)return;if(change(()->study.restore(undo,entries.keySet()))){current=undoId;undo=null;revealed=false;hinted=false;roundOpen=true;if(current!=null)card();else dashboard();}}
    private void play(File file){stop();player=new android.media.MediaPlayer();player.setOnPreparedListener(p->p.start());player.setOnCompletionListener(p->stop());player.setOnErrorListener((p,w,e)->{stop();Toast.makeText(this,UiText.get(StudyActivity.this,"语音无法播放"),Toast.LENGTH_LONG).show();return true;});try{player.setDataSource(file.getAbsolutePath());player.prepareAsync();}catch(Exception e){stop();Toast.makeText(this,UiText.get(StudyActivity.this,"语音无法读取"),Toast.LENGTH_LONG).show();}}
    private void stop(){if(wordAudio!=null)wordAudio.stop();if(player!=null){player.release();player=null;}}
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        VerticalSelection.observeTouch(this, event);
        return super.dispatchTouchEvent(event);
    }

    @Override public void onBackPressed() {
        if (VerticalSelection.dismiss(this)) return;
        if(current!=null||calendarOpen||roundOpen){if(current!=null){pausedCard=current;pausedRevealed=revealed;pausedHinted=hinted;pausedScroll=pageScroll.getScrollY();}dashboard();}else AppNavigation.open(this,MainActivity.class,"dictionary");}
    @Override protected void onStop(){stop();if(!loading)dataStamp=stamp();super.onStop();}
    @Override protected void onSaveInstanceState(Bundle out){out.putString("pausedCard",pausedCard);out.putBoolean("pausedRevealed",pausedRevealed);out.putBoolean("pausedHinted",pausedHinted);out.putInt("pausedScroll",pausedScroll);out.putString("card",current);out.putBoolean("revealed",revealed);out.putBoolean("hinted",hinted);super.onSaveInstanceState(out);}
}
