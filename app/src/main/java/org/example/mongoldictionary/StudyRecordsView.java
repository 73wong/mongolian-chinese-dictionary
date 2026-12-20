package org.example.mongoldictionary;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Read-only calendar and statistics derived from the existing review history. */
final class StudyRecordsView {
    private final Context context;
    private final LinearLayout host,grid,details,trends;
    private final Map<String,StudyStore.DayStats> stats;
    private final Map<String,JSONObject> entries;
    private final Consumer<YearMonth> changed;
    private YearMonth month;
    private LocalDate selected=LocalDate.now();
    private int range=30;
    private final int INK;
    private final int[] COLORS;
    StudyRecordsView(Context c,LinearLayout parent,Map<String,StudyStore.DayStats> values,Map<String,JSONObject> rows,YearMonth m,Consumer<YearMonth> listener){
        UiTheme.Palette colors=UiTheme.colors(c);
        INK=colors.INK;
        COLORS=new int[]{colors.SURFACE_SUBTLE,colors.BORDER,colors.INK_FAINT,colors.INK_SECONDARY,colors.INK};
        context=c;host=parent;stats=values;entries=rows;month=m;changed=listener;
        if(!YearMonth.from(selected).equals(m))selected=m.atDay(1);
        grid=box(parent);details=box(parent);trends=box(parent);renderMonth();renderDetails();renderTrends();
    }
    private int dp(int n){return Math.round(n*context.getResources().getDisplayMetrics().density);}
    private String label(String zh,String en){return UiText.language(context).equals("en")?en:zh;}
    private LinearLayout box(LinearLayout parent){LinearLayout v=new LinearLayout(context);v.setOrientation(LinearLayout.VERTICAL);v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setBackground(background(UiTheme.colors(context).SURFACE,16));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(8),0,dp(8));parent.addView(v,lp);return v;}
    private GradientDrawable background(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(LinearLayout parent,String value,int size){TextView t=new TextView(context);t.setText(value);t.setTextColor(INK);t.setTextSize(size);t.setPadding(0,dp(6),0,dp(6));parent.addView(t);return t;}
    private LinearLayout row(LinearLayout parent){LinearLayout r=new LinearLayout(context);r.setGravity(Gravity.CENTER_VERTICAL);parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private TextView action(LinearLayout parent,String title,Runnable run){TextView t=text(parent,title,16);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));t.setOnClickListener(v->run.run());t.setFocusable(true);t.setContentDescription(title);return t;}
    void select(LocalDate date){selected=date;month=YearMonth.from(date);changed.accept(month);renderMonth();renderDetails();}
    private void move(int amount){month=month.plusMonths(amount);selected=month.equals(YearMonth.now())?LocalDate.now():month.atDay(1);changed.accept(month);renderMonth();renderDetails();}
    private void renderMonth(){
        grid.removeAllViews();LinearLayout nav=row(grid);
        action(nav,"‹",()->move(-1)).setContentDescription(label("上个月","Previous month"));
        action(nav,month.toString(),()->select(LocalDate.now())).setContentDescription(label("返回今天","Go to today"));
        TextView next=action(nav,"›",()->move(1));next.setContentDescription(label("下个月","Next month"));next.setEnabled(month.isBefore(YearMonth.now()));next.setAlpha(next.isEnabled()?1f:.25f);
        Set<String> fresh=new HashSet<>();int days=0;
        for(Map.Entry<String,StudyStore.DayStats> e:stats.entrySet())if(e.getKey().startsWith(month.toString())){days++;fresh.addAll(e.getValue().newWords);}
        text(grid,label("学习 ","Active days: ")+days+label(" 天   ·   新学 ","   ·   New words: ")+fresh.size()+label(" 词",""),16);
        LinearLayout header=row(grid);for(String name:new String[]{"日","月","火","水","木","金","土"}){TextView t=text(header,name,14);t.setGravity(Gravity.CENTER);t.setLayoutParams(new LinearLayout.LayoutParams(0,dp(32),1));}
        int offset=month.atDay(1).getDayOfWeek().getValue()%7,slots=((offset+month.lengthOfMonth()+6)/7)*7;
        LinearLayout week=null;
        for(int i=0;i<slots;i++){
            if(i%7==0)week=row(grid);
            TextView tile=new TextView(context);tile.setGravity(Gravity.CENTER);tile.setTextSize(14);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(52),1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));week.addView(tile,lp);
            int day=i-offset+1;if(day<1||day>month.lengthOfMonth())continue;
            LocalDate date=month.atDay(day);StudyStore.DayStats value=stats.get(date.toString());int count=value==null?0:value.words.size();boolean future=date.isAfter(LocalDate.now()),chosen=date.equals(selected);
            int level=count==0?0:count<5?1:count<10?2:count<20?3:4;
            GradientDrawable bg=background(chosen?INK:COLORS[level],10);if(date.equals(LocalDate.now())&&!chosen)bg.setStroke(dp(2),INK);
            tile.setBackground(bg);tile.setTextColor(chosen||level>=3?UiTheme.colors(context).SURFACE:INK);tile.setText(tile.getContext().getString(R.string.day_tile, day, future?"":count==0?"—":String.valueOf(count)));tile.setAlpha(future?.3f:1f);
            tile.setContentDescription(date+label("，学习词数 ",", words studied: ")+count);tile.setEnabled(!future);if(!future)tile.setOnClickListener(v->select(date));
        }
        LinearLayout legend=row(grid);text(legend,label("少  ","Less  "),12);for(int color:COLORS){TextView swatch=new TextView(context);swatch.setBackground(background(color,3));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(12),dp(12));lp.setMargins(dp(2),0,dp(2),0);legend.addView(swatch,lp);}text(legend,label("  多 · 描边为今天","  More · Outline: today"),12);
    }
    private void renderDetails(){details.removeAllViews();text(details,selected.toString(),18);StudyStore.DayStats day=stats.get(selected.toString());
        if(day==null){text(details,label("当天还没有学习记录","No study records for this day"),15);return;}
        text(details,label("新学 ","New: ")+day.newWords.size()+label(" · 复习 "," · Reviewed: ")+day.reviewWords.size(),17);
        text(details,label("不同词条 ","Distinct words: ")+day.words.size()+label(" · 练习次数 "," · Attempts: ")+day.repetitions,14);
        text(details,label("新学后当天再复习，会同时计入两类。","Same-day repeats can count in both categories."),12);
        ArrayList<String> words=new ArrayList<>();for(String id:day.words){JSONObject word=entries.get(id);if(word!=null)words.add(TransliterationDisplay.format(context,word.optString("transliteration")));}Collections.sort(words);
        // Bound initial UI work for large imported histories; reveal on demand.
        int limit=Math.min(20,words.size());for(int i=0;i<limit;i++)text(details,words.get(i),17).setTextIsSelectable(true);
        if(words.size()>limit){TextView more=text(details,label("查看其余 ","Show remaining ")+(words.size()-limit),15);more.setMinHeight(dp(48));more.setOnClickListener(v->{details.removeView(more);for(int i=limit;i<words.size();i++)text(details,words.get(i),17).setTextIsSelectable(true);});}
    }
    private void renderTrends(){trends.removeAllViews();text(trends,label("学习趋势","Study trends"),20);LinearLayout periods=row(trends);
        for(int n:new int[]{7,30,90}){TextView t=action(periods,n+label(" 天"," days"),()->{range=n;renderTrends();});if(n==range)t.setBackground(background(UiTheme.colors(context).SURFACE_SUBTLE,10));}
        LocalDate end=LocalDate.now(),start=end.minusDays(range-1);float[] daily=new float[range],cumulative=new float[range],recall=new float[range];Arrays.fill(recall,Float.NaN);
        Set<String> learned=new HashSet<>();for(Map.Entry<String,StudyStore.DayStats> e:stats.entrySet())if(e.getKey().compareTo(start.toString())<0)learned.addAll(e.getValue().words);
        int attempts=0,success=0;
        for(int i=0;i<range;i++){StudyStore.DayStats d=stats.get(start.plusDays(i).toString());if(d!=null){daily[i]=d.words.size();learned.addAll(d.words);if(d.recallAttempts>0)recall[i]=100f*d.recallSuccesses/d.recallAttempts;attempts+=d.recallAttempts;success+=d.recallSuccesses;}cumulative[i]=learned.size();}
        chart(label("每日学习词数","Words studied per day"),daily,start,end,false);
        chart(label("累计学过的词条","Cumulative distinct words"),cumulative,start,end,false);
        chart(label("无提示回忆比例","Unaided recall rate"),recall,start,end,true);
        text(trends,attempts==0?label("暂无跨日复习记录","No later-day reviews yet"):label("期间回忆比例 ","Period recall: ")+Math.round(100f*success/attempts)+"% · "+attempts+label(" 次"," attempts"),14);
        text(trends,label("回忆比例按跨日复习中每词每天首次评分计算：未用提示且未选“忘记了”。空缺表示无记录，并非 0%。这是自评分记录，不是记忆保持概率。","Recall uses the first review per word per day, after its first learning day: no hint and a rating other than Forgotten. Gaps mean no data, not 0%. This is self-reported recall, not predicted retention."),12);
    }
    private void chart(String title,float[] values,LocalDate start,LocalDate end,boolean percent){text(trends,title,16);trends.addView(new Curve(context,values,percent),new LinearLayout.LayoutParams(-1,dp(128)));text(trends,start+" — "+end,12);}
    static void preview(Context c,LinearLayout parent,Map<String,StudyStore.DayStats> stats){float[] values=new float[7];for(int i=0;i<7;i++){StudyStore.DayStats d=stats.get(LocalDate.now().minusDays(6-i).toString());values[i]=d==null?0:d.words.size();}TextView title=new TextView(c);title.setText(UiText.language(c).equals("en")?"Last 7 days · words studied":"近 7 天 · 学习词数");title.setTextColor(UiTheme.colors(c).INK);title.setTextSize(14);parent.addView(title);parent.addView(new Curve(c,values,false),new LinearLayout.LayoutParams(-1,Math.round(90*c.getResources().getDisplayMetrics().density)));}
    private static final class Curve extends View {
        private final float[] values;private final boolean percent;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Curve(Context c,float[] v,boolean pct){super(c);values=v;percent=pct;StringBuilder description=new StringBuilder();for(float n:v)description.append(Float.isNaN(n)?"—":Math.round(n)).append("; ");setContentDescription(description);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float density=getResources().getDisplayMetrics().density,left=36*density,top=16*density,bottom=getHeight()-16*density,right=getWidth()-8*density;float max=percent?100:1;for(float v:values)if(!Float.isNaN(v))max=Math.max(max,v);
            p.setStrokeWidth(density);p.setTextSize(11*getResources().getDisplayMetrics().scaledDensity);for(int i=0;i<3;i++){float y=top+(bottom-top)*i/2;p.setColor(UiTheme.colors(getContext()).BORDER);canvas.drawLine(left,y,right,y,p);p.setColor(UiTheme.colors(getContext()).INK_SECONDARY);canvas.drawText(String.valueOf(Math.round(max*(2-i)/2))+(percent?"%":""),0,y+3*density,p);}
            p.setColor(UiTheme.colors(getContext()).INK);p.setStrokeWidth(2*density);float previousX=0,previousY=0;boolean previous=false;
            for(int i=0;i<values.length;i++){if(Float.isNaN(values[i])){previous=false;continue;}float x=left+(right-left)*i/Math.max(1,values.length-1),y=bottom-(bottom-top)*values[i]/max;if(previous)canvas.drawLine(previousX,previousY,x,y,p);canvas.drawCircle(x,y,2*density,p);previousX=x;previousY=y;previous=true;}
        }
    }
}
