package org.example.mongoldictionary;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.content.ClipboardManager;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.io.FileOutputStream;

import static org.example.mongoldictionary.SearchUiChecks.*;

final class SelectionChecks {
    static void unicode(VerticalTextView view) {
        VerticalTextRange r = new VerticalTextRange(view);
        check(r.select(0,view.source.length()) && r.selected().equals(view.source), "Unicode round trip");
        int i = view.source.indexOf('\u180e');
        check(r.select(i, i+1) && r.selected().equals("ᠷ\u180eᠡ"), "Separated vowel split");
        VerticalTextView mixed = new VerticalTextView(view.getContext(),"〔名〕ᠳ\u180bᠡ\nᠷ\u180eᠡ ᠮᠣᠷᠢ",22,100);
        r = new VerticalTextRange(mixed);
        check(r.select(3,4) && r.selected().startsWith("ᠳ\u180b"), "Detached FVS");
        check(r.select(0, mixed.source.length()) && r.selected().equals(mixed.source), "Lost punctuation, newline or space");
        VerticalTextView.Piece word = mixed.pieces.get(5);
        check(r.word(word.x+word.breadth/2,word.y+word.advance/2) && r.selected().equals("ᠷ\u180eᠡ"), "Wrong hit");
    }

    private static void touch(Instrumentation i,long time,int action,float x,float y) {
        MotionEvent e=MotionEvent.obtain(time,SystemClock.uptimeMillis(),action,x,y,0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { i.sendPointerSync(e); } finally { e.recycle(); }
    }

    private static void press(Instrumentation i,float x,float y,boolean hold) {
        long t=SystemClock.uptimeMillis();
        touch(i,t,MotionEvent.ACTION_DOWN,x,y);
        if(hold)SystemClock.sleep(ViewConfiguration.getLongPressTimeout()+220);
        touch(i,t,MotionEvent.ACTION_UP,x,y);
        i.waitForIdleSync();
    }

    private static void drag(Instrumentation i,float x,float y,float dx,float dy) {
        long t=SystemClock.uptimeMillis();
        touch(i,t,MotionEvent.ACTION_DOWN,x,y);
        for(int n=1;n<=10;n++){
            SystemClock.sleep(20);
            touch(i,t,MotionEvent.ACTION_MOVE,x+dx*n/10,y+dy*n/10);
        }
        touch(i,t,MotionEvent.ACTION_UP,x+dx,y+dy);
        i.waitForIdleSync();
    }

    private static void screen(Instrumentation i, MainActivity a,String name)throws Exception {
        SystemClock.sleep(420);
        Bitmap b=i.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=a.openFileOutput(name+".png",0)){ b.compress(Bitmap.CompressFormat.PNG,100,out); }
        finally { b.recycle(); }
    }

    private static String selected(VerticalTextView v) {
        if (!v.selecting()) return "";
        AccessibilityNodeInfo info=v.createAccessibilityNodeInfo();
        return v.source.substring(info.getTextSelectionStart(),info.getTextSelectionEnd());
    }

    private static String clipboard(MainActivity a) {
        ClipboardManager manager=a.getSystemService(ClipboardManager.class);
        return manager.hasPrimaryClip()?manager.getPrimaryClip().getItemAt(0).coerceToText(a).toString():"";
    }

    private static void toolbarCopy(Instrumentation i,MainActivity a) {
        Rect rect=copyAction(i,a);
        press(i,rect.centerX(),rect.centerY(),false);
    }

    private static Rect copyAction(Instrumentation i,MainActivity a) {
        UiAutomation auto=i.getUiAutomation();
        AccessibilityServiceInfo info=auto.getServiceInfo();
        int flags=info.flags;
        try {
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            auto.setServiceInfo(info);
            String label=a.getString(android.R.string.copy);
            long end=SystemClock.uptimeMillis()+6000;
            do {
                for(AccessibilityWindowInfo w:auto.getWindows()){
                    AccessibilityNodeInfo root=w.getRoot();
                    if(root==null)continue;
                    for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(label)){
                        if(!label.contentEquals(n.getText()==null?"":n.getText())||!n.isVisibleToUser())continue;
                        Rect rect=new Rect();
                        n.getBoundsInScreen(rect);
                        return rect;
                    }
                }
                SystemClock.sleep(80);
            }while(SystemClock.uptimeMillis()<end);
            throw new AssertionError("Missing system copy action: "+label);
        } finally {
            info.flags=flags;
            auto.setServiceInfo(info);
        }
    }

    static void gestures(Instrumentation i,MainActivity a)throws Exception {
        VerticalTextView[] head={null};
        int[] pos=new int[2];
        float[] p=new float[3];
        String[] original={null};
        ui(i,()->{
            unicode(new VerticalTextView(a,"〔名〕①ᠬᠡᠷᠡᠭ\u202fᠢᠶᠡᠨ ᠷ\u180eᠡ",22,200));
            TextView label=text(a.root,"带 n");
            VerticalTextView v=(VerticalTextView)((ViewGroup)label.getParent()).getChildAt(0);
            head[0]=v;
            v.getLocationOnScreen(pos);
            VerticalTextView.Piece piece=v.pieces.get(0);
            p[0]=pos[0]+v.offsetX()+piece.x+piece.breadth/2;
            p[1]=pos[1]+v.offsetY()+piece.y;
            p[2]=piece.advance;
            original[0]=clipboard(a);
        });
        float x=p[0], y=p[1], h=p[2], d=UiTheme.dp(a,9);
        press(i,x,y+h/2,false);
        ui(i,()->check(a.hasWindowFocus() && head[0].isShown() && !head[0].selecting(),
                "Tapping a headword must leave the detail page unchanged"));
        press(i,x,y+h/2,true);
        screen(i,a,"selection-word");
        ui(i,()->{
            check(selected(head[0]).equals("ᠮᠣᠷᠢᠨ"),"Long press failed: "+selected(head[0]));
            check(original[0].equals(clipboard(a)),"Long press copied before confirmation");
        });
        drag(i,x+2*d,y+h+d,0,-h*.35f);
        screen(i,a,"selection-end");
        String[] shorter={null};
        ui(i,()->{
            shorter[0]=selected(head[0]);
            check(shorter[0].length()>1 && shorter[0].length()<5,"End handle: "+shorter[0]);
        });
        drag(i,x-2*d,y-d,0,h*.32f);
        screen(i,a,"selection-both");
        ui(i,()->{
            String part=selected(head[0]);
            check(!part.isEmpty() && part.length()<shorter[0].length() && shorter[0].endsWith(part),"Start handle: "+part);
            shorter[0]=part;
        });
        toolbarCopy(i,a);
        ui(i,()->check(clipboard(a).equals(shorter[0]) && !head[0].selecting(),"Toolbar copied wrong range"));
        press(i,x,y+h/2,true);
        press(i,x,y+h/2,false);
        ui(i,()->check(!head[0].selecting() && a.hasWindowFocus(),"Dismiss opened a new sheet"));
        horizontal(i,a);
        phrase(i,a);
        studyCard(i,a);
    }

    private static void horizontal(Instrumentation i,MainActivity a)throws Exception {
        TextView[] labels=new TextView[3];
        int[] pos=new int[2];
        ui(i,()->{
            TextView cyr=text(a.root,"морь(морин)");
            ViewGroup group=(ViewGroup)cyr.getParent();
            for(int j=0;j<3;j++)labels[j]=(TextView)group.getChildAt(j);
        });
        String[] names={"selection-tr","selection-horizontal","selection-ipa"};
        for(int j : new int[]{1,0,2}){
            TextView v=labels[j];
            ui(i,()->v.getLocationOnScreen(pos));
            press(i,pos[0]+UiTheme.dp(a,14),pos[1]+v.getHeight()/2f,true);
            // TextView may finish word classification after drawing the highlight.
            try { copyAction(i,a); }
            finally { screen(i,a,names[j]); }
            ui(i,()->check(v.hasSelection(),"Missing selection in "+v.getText()));
            if(j==1){
                float[] corners=new float[2];
                ui(i,()->{
                    corners[0]=v.getLayout().getPrimaryHorizontal(v.getSelectionStart());
                    corners[1]=v.getLayout().getPrimaryHorizontal(v.getSelectionEnd());
                });
                drag(i,pos[0]+corners[0],pos[1],UiTheme.dp(a,15),0);
                ui(i,()->check(v.getLayout().getPrimaryHorizontal(v.getSelectionStart())>corners[0],"Horizontal start handle"));
                drag(i,pos[0]+corners[1],pos[1]+v.getHeight(),-UiTheme.dp(a,12),0);
                ui(i,()->check(v.getLayout().getPrimaryHorizontal(v.getSelectionEnd())<corners[1],"Horizontal end handle"));
            }
            String[] part={null};
            ui(i,()->part[0]=v.getText().subSequence(v.getSelectionStart(),v.getSelectionEnd()).toString());
            toolbarCopy(i,a);
            ui(i,()->check(!part[0].isEmpty() && clipboard(a).equals(part[0]),"Horizontal copy mismatch"));
        }
    }

    private static void phrase(Instrumentation i,MainActivity a)throws Exception {
        final String one="ᠳ\u180bᠡ", two="ᠷ\u180eᠡ", three="ᠬᠡᠷᠡᠭ\u202fᠦᠨ";
        final String target=one+" "+two+"\n"+three;
        VerticalTextView[] sample={null};
        float[] at=new float[5];
        int[] pos=new int[2];
        ui(i,()->{
            org.json.JSONObject demo=new org.json.JSONObject();
            demo.put("id",a.detailId);

            demo.put("mongolian","ᠮᠣᠷᠢ");
            StringBuilder text=new StringBuilder("〔名〕"+target+"。");
            for(int n=0;n<18;n++)text.append("\nᠮᠣᠷᠢ ᠮᠣᠷᠢᠨ");
            demo.put("definition",text.toString());
            demo.put("transliteration","mori");
            a.detailScreen.detail(demo);
        });
        ui(i,()->{
            VerticalTextView v=findDefinition(a.root);
            sample[0]=v;
            v.getLocationOnScreen(pos);
            VerticalTextView.Piece first=v.pieces.get(3),last=v.pieces.get(7);
            at[0]=pos[0]+first.x+first.breadth/2;
            at[1]=pos[1]+first.y;
            at[2]=first.advance;
            at[3]=pos[0]+last.x+last.breadth/2;
            at[4]=pos[1]+last.y+last.advance;
        });
        press(i,at[0],at[1]+at[2]/2,true);
        copyAction(i,a);
        ui(i,()->check(selected(sample[0]).equals(one),"Select word inside example: "+selected(sample[0])));
        float d=UiTheme.dp(a,8);
        drag(i,at[0]+2*d,at[1]+at[2]+d,at[3]-at[0],at[4]-at[1]-at[2]);
        screen(i,a,"selection-phrase");
        ui(i,()->{
            check(selected(sample[0]).equals(target),"Cross-column selection: "+selected(sample[0]));
            check(sample[0].performAccessibilityAction(AccessibilityNodeInfo.ACTION_COPY,null),"Accessible copy");
            check(clipboard(a).equals(target),"Cross-column copy lost Unicode");
        });
        press(i,at[0],at[1]+at[2]/2,true);
        copyAction(i,a);
        Rect rect=new Rect();
        ui(i,()->sample[0].getGlobalVisibleRect(rect));
        HorizontalScrollView panel=(HorizontalScrollView)sample[0].getParent();
        if(sample[0].getWidth()>panel.getWidth()){
            drag(i,at[0]+2*d,at[1]+at[2]+d,rect.right-at[0]+d,0);
            ui(i,()->{
                check(panel.getScrollX()>0,"Edge did not scroll");
                check(selected(sample[0]).startsWith(target),"Scroll lost selection anchor");
            });
        }
        ui(i,()->{
            a.onBackPressed();
            check(!sample[0].selecting() && sample[0].isAttachedToWindow(),"Back left the page");
        });
    }

    private static void studyCard(Instrumentation i,MainActivity a)throws Exception {
        WordAudioView[] card={null};
        VerticalTextView[] head={null};
        int[] pos=new int[2],undos={0};
        ui(i,()->{
            card[0]=new WordAudioView(a,"ᠮᠣᠷᠢ",38,180,null,null);
            card[0].centerHeadword();
            card[0].setUndoSwipe(()->undos[0]++);
            a.addContentView(card[0],new android.widget.FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
            head[0]=(VerticalTextView)((LinearLayout)card[0].getChildAt(0)).getChildAt(1);
        });
        try {
            ui(i,()->head[0].getLocationOnScreen(pos));
            float x=pos[0]+head[0].getWidth()/2f,y=pos[1]+UiTheme.dp(a,25);
            press(i,x,y,true);
            ui(i,()->check(head[0].selecting(),"Study card did not select"));
            drag(i,x,y,UiTheme.dp(a,80),0);
            ui(i,()->{
                check(undos[0]==0,"Selection triggered study undo");
                VerticalSelection.dismiss(a);
            });
            drag(i,x,y,UiTheme.dp(a,80),0);
            ui(i,()->check(undos[0]==1,"Ordinary undo swipe broken"));
        } finally {
            ui(i,()->((ViewGroup)card[0].getParent()).removeView(card[0]));
        }
    }

    private static VerticalTextView findDefinition(View v) {
        if(v instanceof VerticalTextView && ((VerticalTextView)v).source.startsWith("〔名〕"))return (VerticalTextView)v;
        if(v instanceof ViewGroup)for(int j=0;j<((ViewGroup)v).getChildCount();j++){
            VerticalTextView found=findDefinition(((ViewGroup)v).getChildAt(j));
            if(found!=null)return found;
        }
        return null;
    }
}
