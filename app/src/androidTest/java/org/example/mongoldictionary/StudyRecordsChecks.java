package org.example.mongoldictionary;
import android.content.Context;
import android.widget.*;
import android.view.View;
import android.graphics.*;
import java.time.*;
import java.util.*;
import java.io.*;
import org.json.*;

final class StudyRecordsChecks {
    static void run(Context context)throws Exception {
        Map<String,StudyStore.DayStats> stats=new TreeMap<>();
        for(int i=0;i<15;i++){StudyStore.DayStats d=new StudyStore.DayStats();for(int n=0;n<i%6+1;n++){d.words.add("w"+n);d.reviewWords.add("w"+n);}d.repetitions=d.words.size()+1;d.recallAttempts=5;d.recallSuccesses=i%6;stats.put(LocalDate.now().minusDays(i).toString(),d);}
        LinearLayout layout=new LinearLayout(context);layout.setOrientation(1);layout.setPadding(20,20,20,20);layout.setBackgroundColor(0xfff8f7f2);
        StudyRecordsView records=new StudyRecordsView(context,layout,stats,Collections.emptyMap(),YearMonth.now(),m->{});
        records.select(LocalDate.now());
        layout.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));layout.layout(0,0,1080,layout.getMeasuredHeight());
        Bitmap bitmap=Bitmap.createBitmap(1080,layout.getHeight(),Bitmap.Config.ARGB_8888);layout.draw(new Canvas(bitmap));
        try(FileOutputStream out=new FileOutputStream(new File(context.getCacheDir(),"study-records-preview.png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
        records.select(LocalDate.of(2026,2,1)); // Non-leap February, Sunday start.
        records.select(LocalDate.of(2024,2,29)); // Leap day, empty history.
    }
}
